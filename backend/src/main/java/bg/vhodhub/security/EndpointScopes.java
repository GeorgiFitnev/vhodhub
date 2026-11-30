package bg.vhodhub.security;

import java.lang.annotation.*;

public final class EndpointScopes {
    private EndpointScopes() {}

    /** No authentication at all (login, register, invite preview). */
    @Target({ElementType.METHOD, ElementType.TYPE}) @Retention(RetentionPolicy.RUNTIME)
    public @interface PublicEndpoint {}

    /** Authenticated user, but no building context needed (list my contexts, register FCM token, redeem invite). */
    @Target({ElementType.METHOD, ElementType.TYPE}) @Retention(RetentionPolicy.RUNTIME)
    public @interface NoContext {}

    /** The ONLY URL prefixes a PORTER may ever reach. Enforced by interceptor AND by PolicyInvariantTest. */
    public static final java.util.List<String> PORTER_ALLOWED_PREFIXES = java.util.List.of(
            "/api/v1/frontdesk/",   // parcels, visitors, directory, shift notes
            "/api/v1/issues",       // lobby issues only (service enforces scope=LOBBY)
            "/api/v1/me/"           // contexts, device tokens, profile
    );
}
