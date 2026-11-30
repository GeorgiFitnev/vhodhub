package bg.vhodhub.frontdesk;

import java.util.UUID;

/** Domain event, published inside the logging transaction; the notification module reacts BEFORE_COMMIT (atomic outbox write). */
public record ParcelReceived(UUID parcelId, UUID buildingId, UUID apartmentId, String carrier) {}
