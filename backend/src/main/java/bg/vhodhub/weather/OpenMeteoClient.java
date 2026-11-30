package bg.vhodhub.weather;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.stereotype.Component;

import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.time.LocalDate;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.List;

@Component
public class OpenMeteoClient {
    public record DayForecast(LocalDate date, int weatherCode, double minTemperatureC, double maxTemperatureC,
                              int precipitationProbability, double rainMm, double snowfallCm, double windGustKmh) {}

    private static final String API_URL = "https://api.open-meteo.com/v1/forecast";

    private final HttpClient http = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(5)).build();
    private final ObjectMapper json;

    public OpenMeteoClient(ObjectMapper json) {
        this.json = json;
    }

    public List<DayForecast> forecast(double latitude, double longitude) {
        URI uri = URI.create(API_URL + "?latitude=" + latitude + "&longitude=" + longitude
                + "&daily=weather_code,temperature_2m_min,temperature_2m_max,precipitation_probability_max,rain_sum,snowfall_sum,wind_gusts_10m_max"
                + "&forecast_days=7&timezone=auto&temperature_unit=celsius&wind_speed_unit=kmh&precipitation_unit=mm");
        HttpRequest request = HttpRequest.newBuilder(uri).timeout(Duration.ofSeconds(15))
                .header("Accept", "application/json").GET().build();

        final HttpResponse<String> response;
        try {
            response = http.send(request, HttpResponse.BodyHandlers.ofString());
        } catch (IOException e) {
            throw new WeatherProviderException("Weather provider request failed", e);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new WeatherProviderException("Weather provider request was interrupted", e);
        }
        if (response.statusCode() < 200 || response.statusCode() >= 300) {
            throw new WeatherProviderException("Weather provider returned HTTP " + response.statusCode());
        }

        try {
            return parse(response.body());
        } catch (IOException | DateTimeParseException e) {
            throw new WeatherProviderException("Weather provider returned an invalid forecast", e);
        }
    }

    private List<DayForecast> parse(String response) throws IOException {
        JsonNode daily = json.readTree(response).path("daily");
        JsonNode dates = daily.path("time");
        if (!dates.isArray() || dates.isEmpty()) {
            throw new WeatherProviderException("Weather provider returned no forecast days");
        }

        List<DayForecast> result = new ArrayList<>(dates.size());
        for (int i = 0; i < dates.size(); i++) {
            result.add(new DayForecast(
                    LocalDate.parse(requiredText(dates, i, "time")),
                    requiredInt(daily, "weather_code", i),
                    requiredDouble(daily, "temperature_2m_min", i),
                    requiredDouble(daily, "temperature_2m_max", i),
                    requiredInt(daily, "precipitation_probability_max", i),
                    requiredDouble(daily, "rain_sum", i),
                    requiredDouble(daily, "snowfall_sum", i),
                    requiredDouble(daily, "wind_gusts_10m_max", i)));
        }
        return List.copyOf(result);
    }

    private static String requiredText(JsonNode array, int index, String field) {
        JsonNode value = array.get(index);
        if (value == null || !value.isTextual()) throw invalidField(field);
        return value.textValue();
    }

    private static int requiredInt(JsonNode object, String field, int index) {
        JsonNode array = object.path(field);
        JsonNode value = array.isArray() ? array.get(index) : null;
        if (value == null || !value.isIntegralNumber()) throw invalidField(field);
        return value.intValue();
    }

    private static double requiredDouble(JsonNode object, String field, int index) {
        JsonNode array = object.path(field);
        JsonNode value = array.isArray() ? array.get(index) : null;
        if (value == null || !value.isNumber() || !Double.isFinite(value.doubleValue())) throw invalidField(field);
        return value.doubleValue();
    }

    private static WeatherProviderException invalidField(String field) {
        return new WeatherProviderException("Weather provider omitted or invalidated " + field);
    }
}
