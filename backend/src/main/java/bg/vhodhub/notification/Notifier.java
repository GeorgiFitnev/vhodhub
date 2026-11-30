package bg.vhodhub.notification;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

import java.util.*;

/** Writes inbox + outbox rows in the CALLER'S transaction. Never calls FCM itself. */
@Component
public class Notifier {
    private record Recipient(UUID userId, String locale) {}

    private final JdbcTemplate jdbc;
    private final ObjectMapper json;
    public Notifier(JdbcTemplate jdbc, ObjectMapper json) { this.jdbc = jdbc; this.json = json; }

    /** All ACTIVE owners + tenants of the apartment (tenants get parcel alerts regardless of fee visibility). */
    public int notifyApartmentResidents(UUID buildingId, UUID apartmentId, String type, Map<String, String> params) {
        List<Recipient> recipients = jdbc.query("""
                SELECT DISTINCT u.id, u.locale FROM memberships m JOIN users u ON u.id = m.user_id
                WHERE m.building_id = ? AND m.apartment_id = ? AND m.status = 'ACTIVE' AND m.role IN ('OWNER','TENANT') AND u.status = 'ACTIVE'""",
                (rs1, i) -> new Recipient(rs1.getObject(1, UUID.class), rs1.getString(2)), buildingId, apartmentId);
        return notify(buildingId, type, params, recipients);
    }

    /** Weather alerts go to every ACTIVE manager and resident in the building, but never to PORTER. */
    public int notifyBuildingResidents(UUID buildingId, String type, Map<String, String> params) {
        List<Recipient> recipients = jdbc.query("""
                SELECT DISTINCT u.id, u.locale FROM memberships m JOIN users u ON u.id = m.user_id
                WHERE m.building_id = ? AND m.status = 'ACTIVE'
                  AND m.role IN ('MANAGER','OWNER','TENANT') AND u.status = 'ACTIVE'""",
                (rs1, i) -> new Recipient(rs1.getObject(1, UUID.class), rs1.getString(2)), buildingId);
        return notify(buildingId, type, params, recipients);
    }

    private int notify(UUID buildingId, String type, Map<String, String> params, List<Recipient> recipients) {
        Map<String, String> data = new HashMap<>(params);
        data.put("type", type);
        String dataJson;
        try { dataJson = json.writeValueAsString(data); } catch (JsonProcessingException e) { throw new IllegalStateException(e); }

        jdbc.batchUpdate("INSERT INTO notifications (user_id, building_id, type, title, body, data) VALUES (?,?,?,?,?,?::jsonb)", recipients, 100, (ps, r) -> {
            var text = NotificationTemplates.render(type, r.locale(), params);
            ps.setObject(1, r.userId()); ps.setObject(2, buildingId); ps.setString(3, type);
            ps.setString(4, text.title()); ps.setString(5, text.body()); ps.setString(6, dataJson);
        });
        return recipients.size();
    }
}
