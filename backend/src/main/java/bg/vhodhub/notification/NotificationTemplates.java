package bg.vhodhub.notification;

import java.util.Map;

/** Minimal i18n for push text (bg default, en fallback). Replace with MessageSource when the catalogue grows. */
final class NotificationTemplates {
    record Text(String title, String body) {}
    private NotificationTemplates() {}

    static Text render(String type, String locale, Map<String, String> p) {
        boolean en = "en".equalsIgnoreCase(locale);
        String carrier = p.getOrDefault("carrier", "");
        return switch (type) {
            case "PARCEL_RECEIVED" -> en
                    ? new Text("You have a parcel", carrier.isBlank() ? "A parcel is waiting for you at the lobby." : "A parcel from " + carrier + " is waiting at the lobby.")
                    : new Text("Имате пратка", carrier.isBlank() ? "Пратка ви очаква на рецепцията." : "Пратка от " + carrier + " ви очаква на рецепцията.");
            case "WEATHER_ALERT" -> weatherAlert(en, p);
            default -> new Text("VhodHub", "");
        };
    }

    private static Text weatherAlert(boolean en, Map<String, String> p) {
        String hazard = p.getOrDefault("hazard", "");
        String value = p.getOrDefault("value", "") + " " + p.getOrDefault("unit", "");
        String date = p.getOrDefault("date", "");
        String enHazard = switch (hazard) {
            case "HIGH_WIND" -> "High winds";
            case "HEAVY_SNOW" -> "Heavy snow";
            case "HEAVY_RAIN" -> "Heavy rain";
            default -> "Severe weather";
        };
        String bgHazard = switch (hazard) {
            case "HIGH_WIND" -> "Силен вятър";
            case "HEAVY_SNOW" -> "Обилен снеговалеж";
            case "HEAVY_RAIN" -> "Обилен дъжд";
            default -> "Опасно време";
        };
        return en
                ? new Text("Severe weather forecast", enHazard + " expected on " + date + " (" + value + ").")
                : new Text("Прогноза за опасно време", bgHazard + " се очаква на " + date + " (" + value + ").");
    }
}
