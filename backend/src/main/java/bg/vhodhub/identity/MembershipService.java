package bg.vhodhub.identity;

import bg.vhodhub.common.AuditLog;
import bg.vhodhub.common.BusinessException;
import bg.vhodhub.security.*;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.Map;
import java.util.UUID;

@Service
public class MembershipService {
    private final MembershipRepository repo;
    private final AuditLog audit;

    public MembershipService(MembershipRepository repo, AuditLog audit) { this.repo = repo; this.audit = audit; }

    @Transactional
    public Membership grant(UUID userId, UUID buildingId, UUID apartmentId, Role role, UUID inviteId) {
        Membership m = new Membership();
        m.setUserId(userId); m.setBuildingId(buildingId); m.setApartmentId(apartmentId); m.setRole(role); m.setInviteId(inviteId);
        return repo.saveAndFlush(m);                          // partial unique index => ALREADY_MEMBER on duplicates
    }

    @Transactional
    public void revoke(ActiveContext ctx, UUID membershipId) {
        Membership m = repo.findByIdAndBuildingId(membershipId, ctx.buildingId())
                .filter(x -> "ACTIVE".equals(x.getStatus()))
                .orElseThrow(() -> BusinessException.notFound("MEMBERSHIP_NOT_FOUND"));
        switch (ctx.role()) {
            case OWNER -> {
                if (m.getRole() != Role.TENANT || !ctx.apartmentId().equals(m.getApartmentId()))
                    throw new AccessDeniedException("Owners may only revoke tenants of their own apartment");
            }
            case MANAGER -> {
                if (m.getRole() == Role.MANAGER && repo.countByBuildingIdAndRoleAndStatus(ctx.buildingId(), Role.MANAGER, "ACTIVE") <= 1)
                    throw BusinessException.unprocessable("LAST_MANAGER", "A building must keep at least one manager");
            }
            default -> throw new AccessDeniedException("Role cannot revoke memberships");
        }
        m.setStatus("REVOKED");
        m.setRevokedAt(Instant.now());
        audit.record(ctx, "MEMBERSHIP_REVOKED", "membership", m.getId(), Map.of("role", m.getRole().name()));
    }
}
