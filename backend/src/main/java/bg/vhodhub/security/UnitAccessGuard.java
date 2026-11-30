package bg.vhodhub.security;

import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Component;

import java.util.UUID;

/**
 * Row-level guard for apartment-addressed resources.
 * Rule 1: apartment must belong to ctx.buildingId (prevents cross-building IDOR for MANAGER).
 * Rule 2: OWNER/TENANT may only address ctx.apartmentId.
 * Rule 3: PORTER never uses this guard; front-desk services use their own restricted queries.
 */
@Component
public class UnitAccessGuard {

    public interface ApartmentLookup { boolean existsInBuilding(UUID apartmentId, UUID buildingId); }
    private final ApartmentLookup apartments;

    public UnitAccessGuard(ApartmentLookup apartments) { this.apartments = apartments; }

    public void require(ActiveContext ctx, UUID apartmentId) {
        switch (ctx.role()) {
            case MANAGER -> { /* any unit in own building, verified below */ }
            case OWNER, TENANT -> {
                if (!ctx.apartmentId().equals(apartmentId)) throw new AccessDeniedException("Not your apartment");
            }
            case PORTER -> throw new AccessDeniedException("Porter has no unit-level data access");
        }
        if (!apartments.existsInBuilding(apartmentId, ctx.buildingId()))
            throw new AccessDeniedException("Apartment not in active building");   // 403, never 404: no existence leak
    }

    /** Tenants see only OPERATIONAL charges, and only if the apartment toggle is on. */
    public boolean mayViewCharge(ActiveContext ctx, String category, boolean tenantCanViewFees) {
        return switch (ctx.role()) {
            case MANAGER, OWNER -> true;
            case TENANT         -> tenantCanViewFees && "OPERATIONAL".equals(category);
            case PORTER         -> false;
        };
    }
}
