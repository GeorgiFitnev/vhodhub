package bg.vhodhub.identity;

import bg.vhodhub.security.*;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

import java.util.Optional;
import java.util.UUID;

/** Hit on every authenticated request. Intentionally uncached: revoking a membership must bite immediately. Add a ≤5s cache only if profiling demands. */
@Component
class MembershipLookupImpl implements MembershipLookup {
    private final JdbcTemplate jdbc;
    MembershipLookupImpl(JdbcTemplate jdbc) { this.jdbc = jdbc; }

    @Override
    public Optional<ActiveContext> findActive(UUID membershipId, UUID userId) {
        return jdbc.query("""
                SELECT m.id, m.user_id, m.building_id, m.apartment_id, m.role
                FROM memberships m JOIN users u ON u.id = m.user_id
                WHERE m.id = ? AND m.user_id = ? AND m.status = 'ACTIVE' AND u.status = 'ACTIVE'""",
                (rs, i) -> new ActiveContext(rs.getObject(2, UUID.class), rs.getObject(1, UUID.class),
                        rs.getObject(3, UUID.class), rs.getObject(4, UUID.class), Role.valueOf(rs.getString(5))),
                membershipId, userId).stream().findFirst();
    }
}
