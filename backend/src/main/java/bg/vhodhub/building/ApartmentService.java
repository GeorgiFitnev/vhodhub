package bg.vhodhub.building;

import bg.vhodhub.common.*;
import bg.vhodhub.security.*;
import com.fasterxml.jackson.annotation.JsonInclude;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.*;

@Service
public class ApartmentService {
    public record ApartmentData(String number, Integer floor, int residentCount, BigDecimal ownershipShare) {}

    /** Tenants never see ownership share (ownership is not their business). */
    @JsonInclude(JsonInclude.Include.NON_NULL)
    public record ApartmentView(UUID id, String number, Integer floor, int residentCount, BigDecimal ownershipShare, boolean tenantCanViewFees) {}

    private final ApartmentRepository repo;
    private final UnitAccessGuard guard;
    private final JdbcTemplate jdbc;
    private final AuditLog audit;

    public ApartmentService(ApartmentRepository repo, UnitAccessGuard guard, JdbcTemplate jdbc, AuditLog audit) {
        this.repo = repo; this.guard = guard; this.jdbc = jdbc; this.audit = audit;
    }

    @Transactional
    public ApartmentView create(ActiveContext ctx, ApartmentData d) {
        Apartment a = new Apartment();
        a.setBuildingId(ctx.buildingId());
        apply(a, d);
        repo.saveAndFlush(a);
        checkShares();
        audit.record(ctx, "APARTMENT_CREATED", "apartment", a.getId(), Map.of("number", a.getNumber()));
        return view(ctx.role(), a);
    }

    @Transactional
    public ApartmentView update(ActiveContext ctx, UUID id, ApartmentData d) {
        Apartment a = repo.findByIdAndBuildingId(id, ctx.buildingId()).orElseThrow(() -> BusinessException.notFound("APARTMENT_NOT_FOUND"));
        apply(a, d);
        a.setUpdatedAt(Instant.now());
        repo.saveAndFlush(a);
        checkShares();
        audit.record(ctx, "APARTMENT_UPDATED", "apartment", a.getId(), Map.of());
        return view(ctx.role(), a);
    }

    @Transactional(readOnly = true)
    public List<ApartmentView> list(ActiveContext ctx) {
        return repo.findByBuildingIdOrderByNumber(ctx.buildingId()).stream().map(a -> view(ctx.role(), a)).toList();
    }

    @Transactional(readOnly = true)
    public ApartmentView get(ActiveContext ctx, UUID id) {
        guard.require(ctx, id);
        return view(ctx.role(), repo.findById(id).orElseThrow());
    }

    /** Owner (own apartment) or manager decides whether tenants see operational fees. */
    @Transactional
    public ApartmentView setTenantFeeVisibility(ActiveContext ctx, UUID id, boolean visible) {
        if (ctx.role() == Role.TENANT) throw new org.springframework.security.access.AccessDeniedException("Tenants cannot change visibility");
        guard.require(ctx, id);
        Apartment a = repo.findById(id).orElseThrow();
        a.setTenantCanViewFees(visible);
        audit.record(ctx, "TENANT_FEE_VISIBILITY", "apartment", id, Map.of("visible", visible));
        return view(ctx.role(), a);
    }

    private void checkShares() { jdbc.execute("SET CONSTRAINTS trg_ownership_total IMMEDIATE"); }   // surface the 100% rule now, not at commit

    private static void apply(Apartment a, ApartmentData d) {
        a.setNumber(d.number().trim()); a.setFloor(d.floor()); a.setResidentCount(d.residentCount());
        a.setOwnershipShare(d.ownershipShare() == null ? BigDecimal.ZERO : d.ownershipShare());
    }

    private static ApartmentView view(Role role, Apartment a) {
        return new ApartmentView(a.getId(), a.getNumber(), a.getFloor(), a.getResidentCount(),
                role == Role.TENANT ? null : a.getOwnershipShare(), a.isTenantCanViewFees());
    }
}
