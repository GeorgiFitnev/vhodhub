package bg.vhodhub.common;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import bg.vhodhub.security.ActiveContext;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

import java.util.Map;
import java.util.UUID;

@Component
public class AuditLog {
    private final JdbcTemplate jdbc;
    private final ObjectMapper json;

    public AuditLog(JdbcTemplate jdbc, ObjectMapper json) { this.jdbc = jdbc; this.json = json; }

    public void record(ActiveContext ctx, String action, String entityType, UUID entityId, Map<String, ?> details) {
        record(ctx.buildingId(), ctx.userId(), ctx.role().name(), action, entityType, entityId, details);
    }

    public void record(UUID buildingId, UUID actor, String role, String action, String entityType, UUID entityId, Map<String, ?> details) {
        try {
            jdbc.update("INSERT INTO audit_log (building_id, actor_user_id, actor_role, action, entity_type, entity_id, details) VALUES (?,?,?,?,?,?,?::jsonb)",
                    buildingId, actor, role, action, entityType, entityId, json.writeValueAsString(details == null ? Map.of() : details));
        } catch (JsonProcessingException e) { throw new IllegalStateException(e); }
    }
}
