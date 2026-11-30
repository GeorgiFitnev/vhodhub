package bg.vhodhub.security;

import java.util.Optional;
import java.util.UUID;

/** Implemented in identity module: SELECT ... FROM memberships m JOIN users u WHERE m.id=:id AND m.user_id=:userId AND both ACTIVE. */
public interface MembershipLookup {
    Optional<ActiveContext> findActive(UUID membershipId, UUID userId);
}
