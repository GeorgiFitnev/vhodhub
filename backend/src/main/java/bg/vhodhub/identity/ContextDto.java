package bg.vhodhub.identity;

import bg.vhodhub.security.Role;

import java.util.UUID;

/** One selectable "active context" in the app's context switcher. */
public record ContextDto(UUID membershipId, UUID buildingId, String buildingName, String entrance,
                         Role role, UUID apartmentId, String apartmentNumber) {}
