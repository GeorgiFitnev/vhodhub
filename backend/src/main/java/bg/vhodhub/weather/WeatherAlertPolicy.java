package bg.vhodhub.weather;

import java.util.ArrayList;
import java.util.List;

final class WeatherAlertPolicy {
    record Alert(WeatherHazard hazard, double value, double threshold, String unit) {}

    private WeatherAlertPolicy() {}

    static List<Alert> evaluate(OpenMeteoClient.DayForecast forecast) {
        List<Alert> alerts = new ArrayList<>(3);
        if (forecast.windGustKmh() >= 70) alerts.add(new Alert(WeatherHazard.HIGH_WIND, forecast.windGustKmh(), 70, "km/h"));
        if (forecast.snowfallCm() >= 10) alerts.add(new Alert(WeatherHazard.HEAVY_SNOW, forecast.snowfallCm(), 10, "cm"));
        if (forecast.rainMm() >= 30) alerts.add(new Alert(WeatherHazard.HEAVY_RAIN, forecast.rainMm(), 30, "mm"));
        return List.copyOf(alerts);
    }
}
