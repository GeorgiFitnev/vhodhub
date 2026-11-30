package bg.vhodhub.identity;

import bg.vhodhub.security.EndpointScopes.NoContext;
import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.UUID;

/** Calls that don't need (or can't have) an active context yet. */
@RestController
@RequestMapping("/api/v1/me")
@NoContext
class MeController {
    record RedeemRequest(@NotBlank String code) {}
    record DeviceTokenRequest(@NotBlank String fcmToken, @NotNull @Pattern(regexp = "ANDROID|IOS") String platform) {}

    private final IdentityQueries queries;
    private final InviteService invites;
    private final JdbcTemplate jdbc;

    MeController(IdentityQueries queries, InviteService invites, JdbcTemplate jdbc) { this.queries = queries; this.invites = invites; this.jdbc = jdbc; }

    private static UUID uid(Jwt jwt) { return UUID.fromString(jwt.getSubject()); }

    @GetMapping("/contexts")
    List<ContextDto> contexts(@AuthenticationPrincipal Jwt jwt) { return queries.contextsOf(uid(jwt)); }

    @PostMapping("/invites/redeem") @ResponseStatus(HttpStatus.CREATED)
    ContextDto redeem(@AuthenticationPrincipal Jwt jwt, @Valid @RequestBody RedeemRequest r) { return invites.redeem(uid(jwt), r.code()); }

    @PutMapping("/device-tokens") @ResponseStatus(HttpStatus.NO_CONTENT)
    void registerDevice(@AuthenticationPrincipal Jwt jwt, @Valid @RequestBody DeviceTokenRequest r) {
        jdbc.update("""
                INSERT INTO device_tokens (user_id, fcm_token, platform) VALUES (?,?,?)
                ON CONFLICT (fcm_token) DO UPDATE SET user_id = EXCLUDED.user_id, platform = EXCLUDED.platform, last_seen_at = now()""",
                uid(jwt), r.fcmToken(), r.platform());   // a token that moves to another account on the same phone is re-bound
    }

    /** Called on sign-out so a shared/handed-over phone stops receiving the previous user's pushes. */
    @DeleteMapping("/device-tokens") @ResponseStatus(HttpStatus.NO_CONTENT)
    void unregisterDevice(@AuthenticationPrincipal Jwt jwt, @RequestParam("token") String token) {
        jdbc.update("DELETE FROM device_tokens WHERE user_id = ? AND fcm_token = ?", uid(jwt), token);
    }
}
