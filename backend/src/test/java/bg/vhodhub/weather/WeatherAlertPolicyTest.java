package bg.vhodhub.weather;

import org.junit.jupiter.api.Test;

import java.time.LocalDate;

import static org.assertj.core.api.Assertions.assertThat;

class WeatherAlertPolicyTest {
    @Test
    void alertsAtEachConfiguredSevereWeatherThreshold() {
        var forecast = new OpenMeteoClient.DayForecast(
                LocalDate.parse("2026-12-01"), 95, 1, 5, 90, 30, 10, 70);

        assertThat(WeatherAlertPolicy.evaluate(forecast))
                .extracting(WeatherAlertPolicy.Alert::hazard)
                .containsExactly(WeatherHazard.HIGH_WIND, WeatherHazard.HEAVY_SNOW, WeatherHazard.HEAVY_RAIN);
    }

    @Test
    void doesNotAlertBelowThresholds() {
        var forecast = new OpenMeteoClient.DayForecast(
                LocalDate.parse("2026-12-01"), 3, 1, 5, 20, 29.9, 9.9, 69.9);

        assertThat(WeatherAlertPolicy.evaluate(forecast)).isEmpty();
    }
}
