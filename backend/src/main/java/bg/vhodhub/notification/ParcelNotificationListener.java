package bg.vhodhub.notification;

import bg.vhodhub.frontdesk.ParcelReceived;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;

import java.util.Map;

@Component
class ParcelNotificationListener {
    private final Notifier notifier;
    ParcelNotificationListener(Notifier notifier) { this.notifier = notifier; }

    /** BEFORE_COMMIT: DB writes join the publisher's transaction => parcel row and outbox rows commit (or roll back) together. */
    @TransactionalEventListener(phase = TransactionPhase.BEFORE_COMMIT)
    void on(ParcelReceived e) {
        notifier.notifyApartmentResidents(e.buildingId(), e.apartmentId(), "PARCEL_RECEIVED", Map.of(
                "parcelId", e.parcelId().toString(), "apartmentId", e.apartmentId().toString(), "carrier", e.carrier() == null ? "" : e.carrier()));
    }
}
