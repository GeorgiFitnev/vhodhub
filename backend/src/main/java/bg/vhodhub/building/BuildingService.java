package bg.vhodhub.building;

import bg.vhodhub.common.AuditLog;
import bg.vhodhub.identity.*;
import bg.vhodhub.security.*;
import com.fasterxml.jackson.annotation.JsonInclude;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.Map;
import java.util.UUID;

@Service
public class BuildingService {
    public record BuildingData(String name, String addressLine, String city, String postalCode, String entrance,
                               String iban, String bankName, Integer feeDueDay) {}

    /** Role-shaped view: porters never receive banking data. */
    @JsonInclude(JsonInclude.Include.NON_NULL)
    public record BuildingView(UUID id, String name, String addressLine, String city, String postalCode, String entrance,
                               String iban, String bankName, String currency, Integer feeDueDay) {}

    private final BuildingRepository buildings;
    private final MembershipService memberships;
    private final IdentityQueries queries;
    private final AuditLog audit;

    public BuildingService(BuildingRepository buildings, MembershipService memberships, IdentityQueries queries, AuditLog audit) {
        this.buildings = buildings; this.memberships = memberships; this.queries = queries; this.audit = audit;
    }

    /** Self-service bootstrap: creator becomes the building's first MANAGER. */
    @Transactional
    public ContextDto createForUser(UUID userId, BuildingData d) {
        Building b = new Building();
        apply(b, d);
        buildings.saveAndFlush(b);
        Membership m = memberships.grant(userId, b.getId(), null, Role.MANAGER, null);
        audit.record(b.getId(), userId, "MANAGER", "BUILDING_CREATED", "building", b.getId(), Map.of());
        return queries.context(m.getId()).orElseThrow();
    }

    @Transactional
    public BuildingView update(ActiveContext ctx, BuildingData d) {
        Building b = buildings.findById(ctx.buildingId()).orElseThrow();
        apply(b, d);
        b.setUpdatedAt(Instant.now());
        audit.record(ctx, "BUILDING_UPDATED", "building", b.getId(), Map.of());
        return view(ctx.role(), b);
    }

    @Transactional(readOnly = true)
    public BuildingView current(ActiveContext ctx) { return view(ctx.role(), buildings.findById(ctx.buildingId()).orElseThrow()); }

    private static void apply(Building b, BuildingData d) {
        b.setName(d.name()); b.setAddressLine(d.addressLine()); b.setCity(d.city()); b.setPostalCode(d.postalCode());
        b.setEntrance(d.entrance());
        b.setIban(d.iban() == null ? null : d.iban().replace(" ", "").toUpperCase());
        b.setBankName(d.bankName());
        if (d.feeDueDay() != null) b.setFeeDueDay(d.feeDueDay());
    }

    private static BuildingView view(Role role, Building b) {
        if (role == Role.PORTER)
            return new BuildingView(b.getId(), b.getName(), b.getAddressLine(), b.getCity(), null, b.getEntrance(), null, null, null, null);
        return new BuildingView(b.getId(), b.getName(), b.getAddressLine(), b.getCity(), b.getPostalCode(), b.getEntrance(),
                b.getIban(), b.getBankName(), b.getCurrency(), b.getFeeDueDay());
    }
}
