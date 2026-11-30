package bg.vhodhub.weather;

import bg.vhodhub.common.AuditLog;
import bg.vhodhub.common.BusinessException;
import bg.vhodhub.notification.Notifier;
import bg.vhodhub.security.ActiveContext;
import org.springframework.dao.EmptyResultDataAccessException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.time.LocalDate;
import java.sql.Timestamp;
import java.util.List;
import java.util.Map;
import java.util.UUID;

@Service
public class WeatherForecastService {
    public record Location(double latitude, double longitude) {}
    public record Day(LocalDate date, int weatherCode, double minTemperatureC, double maxTemperatureC,
                      int precipitationProbability, double rainMm, double snowfallCm, double windGustKmh,
                      List<WeatherHazard> severeHazards) {}
    public record Forecast(Instant fetchedAt, List<Day> days) {}

    private final JdbcTemplate jdbc;
    private final Notifier notifier;
    private final AuditLog audit;

    public WeatherForecastService(JdbcTemplate jdbc, Notifier notifier, AuditLog audit) {
        this.jdbc = jdbc;
        this.notifier = notifier;
        this.audit = audit;
    }

    @Transactional
    public Location setLocation(ActiveContext ctx, double latitude, double longitude) {
        if (!Double.isFinite(latitude) || latitude < -90 || latitude > 90
                || !Double.isFinite(longitude) || longitude < -180 || longitude > 180) {
            throw BusinessException.unprocessable("INVALID_WEATHER_LOCATION", "Latitude or longitude is out of range");
        }
        int updated = jdbc.update("""
                UPDATE buildings SET latitude = ?, longitude = ?, updated_at = now() WHERE id = ?
                """, latitude, longitude, ctx.buildingId());
        if (updated == 0) throw BusinessException.notFound("BUILDING_NOT_FOUND");
        audit.record(ctx, "WEATHER_LOCATION_UPDATED", "building", ctx.buildingId(),
                Map.of("latitude", latitude, "longitude", longitude));
        return new Location(latitude, longitude);
    }

    public Location location(UUID buildingId) {
        try {
            return jdbc.queryForObject("""
                    SELECT latitude, longitude FROM buildings WHERE id = ?
                    """, (rs, row) -> {
                double latitude = rs.getDouble("latitude");
                if (rs.wasNull()) return null;
                double longitude = rs.getDouble("longitude");
                if (rs.wasNull()) return null;
                return new Location(latitude, longitude);
            }, buildingId);
        } catch (EmptyResultDataAccessException e) {
            throw BusinessException.notFound("BUILDING_NOT_FOUND");
        }
    }

    public Forecast forecast(ActiveContext ctx) {
        if (location(ctx.buildingId()) == null) {
            throw BusinessException.conflict("WEATHER_LOCATION_NOT_CONFIGURED",
                    "A manager must configure weather coordinates for this building");
        }
        List<Day> days = jdbc.query("""
                SELECT forecast_date, weather_code, min_temperature_c, max_temperature_c,
                       precipitation_probability, rain_mm, snowfall_cm, wind_gust_kmh
                FROM weather_forecasts WHERE building_id = ? ORDER BY forecast_date
                """, (rs, row) -> {
            OpenMeteoClient.DayForecast values = new OpenMeteoClient.DayForecast(
                    rs.getObject("forecast_date", LocalDate.class), rs.getInt("weather_code"),
                    rs.getDouble("min_temperature_c"), rs.getDouble("max_temperature_c"),
                    rs.getInt("precipitation_probability"), rs.getDouble("rain_mm"),
                    rs.getDouble("snowfall_cm"), rs.getDouble("wind_gust_kmh"));
            List<WeatherHazard> hazards = WeatherAlertPolicy.evaluate(values).stream()
                    .map(WeatherAlertPolicy.Alert::hazard).toList();
            return new Day(values.date(), values.weatherCode(), values.minTemperatureC(), values.maxTemperatureC(),
                    values.precipitationProbability(), values.rainMm(), values.snowfallCm(),
                    values.windGustKmh(), hazards);
        }, ctx.buildingId());
        if (days.isEmpty()) {
            throw BusinessException.conflict("WEATHER_FORECAST_NOT_READY", "No forecast is cached yet; refresh the forecast");
        }
        Timestamp fetchedAt = jdbc.queryForObject(
                "SELECT max(fetched_at) FROM weather_forecasts WHERE building_id = ?", Timestamp.class, ctx.buildingId());
        return new Forecast(fetchedAt.toInstant(), days);
    }

    @Transactional
    public void storeForecast(UUID buildingId, List<OpenMeteoClient.DayForecast> days) {
        if (days.isEmpty()) throw new WeatherProviderException("Weather provider returned no forecast days");
        Instant fetchedAt = Instant.now();
        LocalDate firstDate = days.get(0).date();
        LocalDate lastDate = days.get(days.size() - 1).date();
        jdbc.update("""
                DELETE FROM weather_forecasts
                WHERE building_id = ? AND (forecast_date < ? OR forecast_date > ?)
                """, buildingId, firstDate, lastDate);
        for (OpenMeteoClient.DayForecast day : days) {
            jdbc.update("""
                    INSERT INTO weather_forecasts
                        (building_id, forecast_date, weather_code, min_temperature_c, max_temperature_c,
                         precipitation_probability, rain_mm, snowfall_cm, wind_gust_kmh, fetched_at)
                    VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
                    ON CONFLICT (building_id, forecast_date) DO UPDATE SET
                        weather_code = EXCLUDED.weather_code,
                        min_temperature_c = EXCLUDED.min_temperature_c,
                        max_temperature_c = EXCLUDED.max_temperature_c,
                        precipitation_probability = EXCLUDED.precipitation_probability,
                        rain_mm = EXCLUDED.rain_mm,
                        snowfall_cm = EXCLUDED.snowfall_cm,
                        wind_gust_kmh = EXCLUDED.wind_gust_kmh,
                        fetched_at = EXCLUDED.fetched_at
                    """, buildingId, day.date(), day.weatherCode(), day.minTemperatureC(),
                    day.maxTemperatureC(), day.precipitationProbability(), day.rainMm(),
                    day.snowfallCm(), day.windGustKmh(), fetchedAt);
            for (WeatherAlertPolicy.Alert alert : WeatherAlertPolicy.evaluate(day)) {
                int inserted = jdbc.update("""
                        INSERT INTO weather_alerts
                            (building_id, forecast_date, hazard, observed_value, threshold_value, unit)
                        VALUES (?, ?, ?, ?, ?, ?)
                        ON CONFLICT (building_id, forecast_date, hazard) DO NOTHING
                        """, buildingId, day.date(), alert.hazard().name(), alert.value(), alert.threshold(), alert.unit());
                if (inserted == 1) {
                    notifier.notifyBuildingResidents(buildingId, "WEATHER_ALERT", Map.of(
                            "buildingId", buildingId.toString(),
                            "hazard", alert.hazard().name(),
                            "date", day.date().toString(),
                            "value", Double.toString(alert.value()),
                            "unit", alert.unit()));
                }
            }
        }
    }
}
