package bg.vhodhub.frontdesk;

import bg.vhodhub.security.*;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.UUID;

import static bg.vhodhub.security.Role.*;

/** Restricted porter directory: number, floor, resident names. Deliberately NO shares, balances, phones or emails. */
@RestController
@RequestMapping("/api/v1/frontdesk/directory")
@RequiresRole({PORTER, MANAGER})
class DirectoryController {
    record Entry(UUID apartmentId, String number, Integer floor, String residents) {}

    private final JdbcTemplate jdbc;
    DirectoryController(JdbcTemplate jdbc) { this.jdbc = jdbc; }

    @GetMapping
    List<Entry> directory(ActiveContext ctx) {
        return jdbc.query("""
                SELECT a.id, a.number, a.floor, COALESCE(string_agg(DISTINCT u.full_name, ', '), '')
                FROM apartments a
                LEFT JOIN memberships m ON m.apartment_id = a.id AND m.status = 'ACTIVE' AND m.role IN ('OWNER','TENANT')
                LEFT JOIN users u ON u.id = m.user_id
                WHERE a.building_id = ? GROUP BY a.id, a.number, a.floor ORDER BY a.number""",
                (rs, i) -> new Entry(rs.getObject(1, UUID.class), rs.getString(2), (Integer) rs.getObject(3), rs.getString(4)),
                ctx.buildingId());
    }
}
