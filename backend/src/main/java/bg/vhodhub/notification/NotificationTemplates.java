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
            default -> new Text("VhodHub", "");
        };
    }
}
