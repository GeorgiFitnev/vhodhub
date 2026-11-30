package bg.vhodhub.security;

import java.util.UUID;

/** Resolved server-side from X-Membership-Id. The client never supplies building/apartment/role directly. */
public record ActiveContext(UUID userId, UUID membershipId, UUID buildingId, UUID apartmentId, Role role) {
    public static final String ATTR = ActiveContext.class.getName();

    public boolean is(Role r) { return role == r; }
}
