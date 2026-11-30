package bg.vhodhub.frontdesk;

import bg.vhodhub.common.*;
import bg.vhodhub.security.*;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.*;

@Service
public class ParcelService {
    public record LogParcel(UUID apartmentId, String carrier, String trackingRef, String description) {}
    public record ParcelView(UUID id, UUID apartmentId, String carrier, String trackingRef, String description,
                             String status, Instant receivedAt, Instant collectedAt, String collectedByName) {}

    private final ParcelRepository parcels;
    private final UnitAccessGuard.ApartmentLookup apartments;
    private final ApplicationEventPublisher events;
    private final AuditLog audit;

    public ParcelService(ParcelRepository parcels, UnitAccessGuard.ApartmentLookup apartments, ApplicationEventPublisher events, AuditLog audit) {
        this.parcels = parcels; this.apartments = apartments; this.events = events; this.audit = audit;
    }

    @Transactional
    public ParcelView log(ActiveContext ctx, LogParcel r) {
        // Porter addresses units by id from the restricted directory; we only verify the unit is in THIS building.
        if (!apartments.existsInBuilding(r.apartmentId(), ctx.buildingId())) throw new AccessDeniedException("Apartment not in building");
        Parcel p = new Parcel();
        p.setBuildingId(ctx.buildingId()); p.setApartmentId(r.apartmentId());
        p.setCarrier(r.carrier()); p.setTrackingRef(r.trackingRef()); p.setDescription(r.description());
        p.setLoggedByUserId(ctx.userId());
        parcels.saveAndFlush(p);
        events.publishEvent(new ParcelReceived(p.getId(), p.getBuildingId(), p.getApartmentId(), p.getCarrier()));
        audit.record(ctx, "PARCEL_LOGGED", "parcel", p.getId(), Map.of("apartmentId", r.apartmentId().toString()));
        return view(p);
    }

    @Transactional
    public ParcelView collect(ActiveContext ctx, UUID parcelId, String collectedByName) {
        Parcel p = parcels.findByIdAndBuildingId(parcelId, ctx.buildingId()).orElseThrow(() -> BusinessException.notFound("PARCEL_NOT_FOUND"));
        if ("COLLECTED".equals(p.getStatus())) throw BusinessException.conflict("ALREADY_COLLECTED", "Parcel already handed over");
        p.setStatus("COLLECTED"); p.setCollectedAt(Instant.now()); p.setCollectedByName(collectedByName); p.setClosedByUserId(ctx.userId());
        audit.record(ctx, "PARCEL_COLLECTED", "parcel", p.getId(), Map.of());
        return view(p);
    }

    @Transactional(readOnly = true)
    public List<ParcelView> list(ActiveContext ctx, String status) {
        List<Parcel> rows = ctx.role().isApartmentScoped()
                ? parcels.findTop50ByBuildingIdAndApartmentIdOrderByReceivedAtDesc(ctx.buildingId(), ctx.apartmentId())   // row scope: own unit only
                : parcels.findTop200ByBuildingIdAndStatusOrderByReceivedAtDesc(ctx.buildingId(), status == null ? "AWAITING_PICKUP" : status);
        return rows.stream().map(ParcelService::view).toList();
    }

    private static ParcelView view(Parcel p) {
        return new ParcelView(p.getId(), p.getApartmentId(), p.getCarrier(), p.getTrackingRef(), p.getDescription(),
                p.getStatus(), p.getReceivedAt(), p.getCollectedAt(), p.getCollectedByName());
    }
}
