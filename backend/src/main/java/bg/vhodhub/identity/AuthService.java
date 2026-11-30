package bg.vhodhub.identity;

import bg.vhodhub.common.BusinessException;
import bg.vhodhub.common.TokenCodec;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.*;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.sql.Timestamp;
import java.time.Duration;
import java.time.Instant;
import java.util.Locale;
import java.util.UUID;

@Service
public class AuthService {

    public record TokenPair(String accessToken, String refreshToken, long expiresInSeconds) {}
    private record RefreshRow(UUID id, UUID userId, boolean revoked) {}

    private final UserRepository users;
    private final PasswordEncoder encoder;
    private final JwtEncoder jwt;
    private final JdbcTemplate jdbc;
    private final Duration accessTtl, refreshTtl;

    public AuthService(UserRepository users, PasswordEncoder encoder, JwtEncoder jwt, JdbcTemplate jdbc,
                       @Value("${vhodhub.jwt.access-ttl}") Duration accessTtl,
                       @Value("${vhodhub.jwt.refresh-ttl}") Duration refreshTtl) {
        this.users = users; this.encoder = encoder; this.jwt = jwt; this.jdbc = jdbc;
        this.accessTtl = accessTtl; this.refreshTtl = refreshTtl;
    }

    /** citext's '=' degrades to case-sensitive when JDBC binds a varchar, so we normalise in the app as well. */
    static String normalize(String email) { return email.trim().toLowerCase(Locale.ROOT); }

    @Transactional
    public TokenPair register(String email, String password, String fullName, String phone) {
        String e = normalize(email);
        if (users.findByEmail(e).isPresent()) throw BusinessException.conflict("EMAIL_TAKEN", "Email already registered");
        User u = new User();
        u.setEmail(e); u.setPasswordHash(encoder.encode(password)); u.setFullName(fullName.trim()); u.setPhone(phone);
        users.saveAndFlush(u);
        return issue(u);
    }

    @Transactional
    public TokenPair login(String email, String password) {
        User u = users.findByEmail(normalize(email)).orElse(null);
        if (u == null || !"ACTIVE".equals(u.getStatus()) || !encoder.matches(password, u.getPasswordHash()))
            throw BusinessException.unauthorized("INVALID_CREDENTIALS");
        return issue(u);
    }

    /** Rotating refresh tokens. Re-presenting an already-rotated token revokes ALL of the user's sessions (theft signal). */
    @Transactional
    public TokenPair refresh(String raw) {
        RefreshRow row = jdbc.query(
                "SELECT id, user_id, revoked_at IS NOT NULL FROM refresh_tokens WHERE token_hash=? AND expires_at>now() FOR UPDATE",
                rs -> rs.next() ? new RefreshRow(rs.getObject(1, UUID.class), rs.getObject(2, UUID.class), rs.getBoolean(3)) : null,
                TokenCodec.sha256(raw));
        if (row == null) throw BusinessException.unauthorized("INVALID_REFRESH_TOKEN");
        if (row.revoked()) {
            jdbc.update("UPDATE refresh_tokens SET revoked_at=now() WHERE user_id=? AND revoked_at IS NULL", row.userId());
            throw BusinessException.unauthorized("REFRESH_TOKEN_REUSED");
        }
        jdbc.update("UPDATE refresh_tokens SET revoked_at=now() WHERE id=?", row.id());
        User u = users.findById(row.userId()).filter(x -> "ACTIVE".equals(x.getStatus()))
                .orElseThrow(() -> BusinessException.unauthorized("INVALID_REFRESH_TOKEN"));
        return issue(u);
    }

    private TokenPair issue(User u) {
        Instant now = Instant.now();
        JwtClaimsSet claims = JwtClaimsSet.builder()
                .subject(u.getId().toString()).issuedAt(now).expiresAt(now.plus(accessTtl)).build();   // NO roles in token: revocation is instant
        String access = jwt.encode(JwtEncoderParameters.from(JwsHeader.with(MacAlgorithm.HS256).build(), claims)).getTokenValue();
        String refresh = TokenCodec.opaqueToken();
        jdbc.update("INSERT INTO refresh_tokens (user_id, token_hash, expires_at) VALUES (?,?,?)",
                u.getId(), TokenCodec.sha256(refresh), Timestamp.from(now.plus(refreshTtl)));
        return new TokenPair(access, refresh, accessTtl.toSeconds());
    }
}
