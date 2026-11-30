package bg.vhodhub.weather;

import bg.vhodhub.common.BusinessException;
import bg.vhodhub.security.ActiveContext;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.UUID;

@Component
public class WeatherForecastUpdater {
    private static final Logger log = LoggerFactory.getLogger(WeatherForecastUpdater.class);

    private record BuildingLocation(UUID buildingId, double latitude, double longitude) {}

    private final JdbcTemplate jdbc;
    private final OpenMeteoClient client;
    private final WeatherForecastService forecasts;

    public WeatherForecastUpdater(JdbcTemplate jdbc, OpenMeteoClient client, WeatherForecastService forecasts) {
        this.jdbc = jdbc;
        this.client = client;
        this.forecasts = forecasts;
    }

    @Scheduled(fixedDelayString = "${vhodhub.weather.poll-ms:21600000}",
            initialDelayString = "${vhodhub.weather.initial-delay-ms:1000}")
    public void refreshConfiguredBuildings() {
        List<BuildingLocation> locations = jdbc.query("""
                SELECT id, latitude, longitude FROM buildings
                WHERE latitude IS NOT NULL AND longitude IS NOT NULL
                """, (rs, row) -> new BuildingLocation(rs.getObject("id", UUID.class),
                rs.getDouble("latitude"), rs.getDouble("longitude")));
        for (BuildingLocation location : locations) {
            try {
                refresh(location);
            } catch (WeatherProviderException e) {
                log.warn("Weather forecast refresh failed for building {}", location.buildingId(), e);
            }
        }
    }

    public WeatherForecastService.Forecast refresh(ActiveContext ctx) {
        WeatherForecastService.Location location = forecasts.location(ctx.buildingId());
        if (location == null) {
            throw BusinessException.conflict("WEATHER_LOCATION_NOT_CONFIGURED",
                    "A manager must configure weather coordinates for this building");
        }
        refresh(new BuildingLocation(ctx.buildingId(), location.latitude(), location.longitude()));
        return forecasts.forecast(ctx);
    }

    private void refresh(BuildingLocation location) {
        forecasts.storeForecast(location.buildingId(),
                client.forecast(location.latitude(), location.longitude()));
    }
}
