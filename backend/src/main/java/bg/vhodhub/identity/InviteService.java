package bg.vhodhub.identity;

import bg.vhodhub.common.*;
import bg.vhodhub.security.*;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Duration;
import java.time.Instant;
import java.util.Map;
import java.util.UUID;

@Service
public class InviteService {
    public record CreateInvite(Role role, UUID apartmentId, String email, Integer ttlDays) {}
    public record InviteCreated(UUID inviteId, String code, Role role, UUID apartmentId, Instant expiresAt) {}

    private final InviteRepository invites;
    private final UserRepository users;
    private final MembershipService memberships;
    private final IdentityQueries queries;
    private final UnitAccessGuard.ApartmentLookup apartments;
    private final AuditLog audit;

    public InviteService(InviteRepository invites, UserRepository users, MembershipService memberships, IdentityQueries queries,
                         UnitAccessGuard.ApartmentLookup apartments, AuditLog audit) {
        this.invites = invites; this.users = users; this.memberships = memberships; this.queries = queries;
        this.apartments = apartments; this.audit = audit;
    }

    @Transactional
    public InviteCreated create(ActiveContext ctx, CreateInvite req) {
        Role role = req.role();
        UUID apartmentId = req.apartmentId();
        switch (ctx.role()) {
            case MANAGER -> {}
            case OWNER -> {                                   // owners can only invite tenants into their own apartment
                if (role != Role.TENANT) throw new AccessDeniedException("Owners may only invite tenants");
                apartmentId = ctx.apartmentId();
            }
            default -> throw new AccessDeniedException("Role cannot create invites");
        }
        if (role.isApartmentScoped()) {
            if (apartmentId == null) throw BusinessException.unprocessable("APARTMENT_REQUIRED", "OWNER/TENANT invites need an apartment");
            if (!apartments.existsInBuilding(apartmentId, ctx.buildingId())) throw new AccessDeniedException("Apartment not in building");
        } else if (apartmentId != null) {
            throw BusinessException.unprocessable("APARTMENT_NOT_ALLOWED", "MANAGER/PORTER invites are building-scoped");
        }

        String code = TokenCodec.newInviteCode();
        Invite inv = new Invite();
        inv.setBuildingId(ctx.buildingId()); inv.setApartmentId(apartmentId); inv.setRole(role);
        inv.setInvitedEmail(req.email() == null ? null : AuthService.normalize(req.email()));
        inv.setTokenHash(TokenCodec.inviteHash(code));
        inv.setCreatedByUserId(ctx.userId());
        inv.setExpiresAt(Instant.now().plus(Duration.ofDays(req.ttlDays() == null ? 7 : Math.min(Math.max(req.ttlDays(), 1), 30))));
        invites.save(inv);
        audit.record(ctx, "INVITE_CREATED", "invite", inv.getId(), Map.of("role", role.name()));
        return new InviteCreated(inv.getId(), code, role, apartmentId, inv.getExpiresAt());   // raw code is shown exactly once
    }

    @Transactional
    public void revoke(ActiveContext ctx, UUID inviteId) {
        Invite inv = invites.findByIdAndBuildingId(inviteId, ctx.buildingId()).orElseThrow(() -> BusinessException.notFound("INVITE_NOT_FOUND"));
        if (ctx.role() == Role.OWNER) {
            if (inv.getRole() != Role.TENANT || !ctx.apartmentId().equals(inv.getApartmentId())) throw new AccessDeniedException("Not your invite");
        } else if (ctx.role() != Role.MANAGER) throw new AccessDeniedException("Role cannot revoke invites");
        if (inv.getRedeemedAt() != null) throw BusinessException.conflict("ALREADY_REDEEMED", "Revoke the membership instead");
        if (inv.getRevokedAt() == null) inv.setRevokedAt(Instant.now());
        audit.record(ctx, "INVITE_REVOKED", "invite", inv.getId(), Map.of());
    }

    @Transactional
    public ContextDto redeem(UUID userId, String codeAsTyped) {
        Invite inv = invites.findByTokenHash(TokenCodec.inviteHash(codeAsTyped))
                .orElseThrow(() -> BusinessException.notFound("INVITE_NOT_FOUND"));      // same answer for typos and wrong codes
        if (!inv.usable(Instant.now()))
            throw new BusinessException(HttpStatus.GONE, "INVITE_UNUSABLE", "Invite expired, revoked or already used");

        User user = users.findById(userId).orElseThrow();
        if (inv.getInvitedEmail() != null && !inv.getInvitedEmail().equalsIgnoreCase(user.getEmail()))
            throw new AccessDeniedException("Invite is addressed to another email");

        Membership m = memberships.grant(userId, inv.getBuildingId(), inv.getApartmentId(), inv.getRole(), inv.getId());
        inv.setRedeemedAt(Instant.now());
        inv.setRedeemedByUserId(userId);
        audit.record(inv.getBuildingId(), userId, inv.getRole().name(), "INVITE_REDEEMED", "membership", m.getId(), Map.of("inviteId", inv.getId().toString()));
        return queries.context(m.getId()).orElseThrow();
    }

    public java.util.List<IdentityQueries.OpenInviteDto> open(ActiveContext ctx) {
        return queries.openInvites(ctx.buildingId(), ctx.role() == Role.OWNER ? ctx.apartmentId() : null);
    }
}
