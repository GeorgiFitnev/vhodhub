package bg.vhodhub.identity;

import bg.vhodhub.security.Role;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.stereotype.Component;

import java.sql.Timestamp;
import java.time.Instant;
import java.util.*;

/** Read-side queries for identity (joins that don't deserve entities). */
@Component
public class IdentityQueries {
    public record MemberDto(UUID membershipId, UUID userId, String fullName, String email, Role role, UUID apartmentId, String apartmentNumber) {}
    public record OpenInviteDto(UUID id, Role role, UUID apartmentId, String apartmentNumber, String invitedEmail, Instant expiresAt) {}

    private static final String CTX_SQL = """
            SELECT m.id, m.building_id, b.name, b.entrance, m.role, m.apartment_id, a.number
            FROM memberships m JOIN buildings b ON b.id = m.building_id
            LEFT JOIN apartments a ON a.id = m.apartment_id
            WHERE m.status = 'ACTIVE' AND """;
    private static final RowMapper<ContextDto> CTX = (rs, i) -> new ContextDto(
            rs.getObject(1, UUID.class), rs.getObject(2, UUID.class), rs.getString(3), rs.getString(4),
            Role.valueOf(rs.getString(5)), rs.getObject(6, UUID.class), rs.getString(7));

    private final JdbcTemplate jdbc;
    public IdentityQueries(JdbcTemplate jdbc) { this.jdbc = jdbc; }

    public List<ContextDto> contextsOf(UUID userId) {
        return jdbc.query(CTX_SQL + "m.user_id = ? ORDER BY b.name, m.role", CTX, userId);
    }

    public Optional<ContextDto> context(UUID membershipId) {
        return jdbc.query(CTX_SQL + "m.id = ?", CTX, membershipId).stream().findFirst();
    }

    /** MANAGER: whole building. OWNER: only tenants of own apartment (pass apartmentId + tenantsOnly). */
    public List<MemberDto> members(UUID buildingId, UUID apartmentIdOrNull) {
        String sql = """
                SELECT m.id, u.id, u.full_name, u.email, m.role, m.apartment_id, a.number
                FROM memberships m JOIN users u ON u.id = m.user_id LEFT JOIN apartments a ON a.id = m.apartment_id
                WHERE m.building_id = ? AND m.status = 'ACTIVE'""" + (apartmentIdOrNull == null ? "" : " AND m.apartment_id = ? AND m.role = 'TENANT'") + " ORDER BY a.number, m.role, u.full_name";
        RowMapper<MemberDto> rm = (rs, i) -> new MemberDto(rs.getObject(1, UUID.class), rs.getObject(2, UUID.class), rs.getString(3),
                rs.getString(4), Role.valueOf(rs.getString(5)), rs.getObject(6, UUID.class), rs.getString(7));
        return apartmentIdOrNull == null ? jdbc.query(sql, rm, buildingId) : jdbc.query(sql, rm, buildingId, apartmentIdOrNull);
    }

    public List<OpenInviteDto> openInvites(UUID buildingId, UUID apartmentIdOrNull) {
        String sql = """
                SELECT i.id, i.role, i.apartment_id, a.number, i.invited_email, i.expires_at
                FROM invites i LEFT JOIN apartments a ON a.id = i.apartment_id
                WHERE i.building_id = ? AND i.redeemed_at IS NULL AND i.revoked_at IS NULL AND i.expires_at > now()"""
                + (apartmentIdOrNull == null ? "" : " AND i.apartment_id = ? AND i.role = 'TENANT'") + " ORDER BY i.created_at DESC";
        RowMapper<OpenInviteDto> rm = (rs, i) -> new OpenInviteDto(rs.getObject(1, UUID.class), Role.valueOf(rs.getString(2)),
                rs.getObject(3, UUID.class), rs.getString(4), rs.getString(5), rs.getObject(6, java.time.OffsetDateTime.class).toInstant());
        return apartmentIdOrNull == null ? jdbc.query(sql, rm, buildingId) : jdbc.query(sql, rm, buildingId, apartmentIdOrNull);
    }
}
