package bg.vhodhub.security;

import java.util.EnumSet;
import java.util.Set;

/** Single source of truth for announcements / documents / polls visibility. PORTER sees nothing here. */
public final class AudiencePolicy {
    public enum Audience { ALL_RESIDENTS, OWNERS_ONLY }

    private AudiencePolicy() {}

    public static Set<Audience> visibleTo(Role role) {
        return switch (role) {
            case MANAGER, OWNER -> EnumSet.allOf(Audience.class);
            case TENANT         -> EnumSet.of(Audience.ALL_RESIDENTS);
            case PORTER         -> EnumSet.noneOf(Audience.class);
        };
    }
}
