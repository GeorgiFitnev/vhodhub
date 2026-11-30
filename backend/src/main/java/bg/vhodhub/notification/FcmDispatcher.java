package bg.vhodhub.notification;

import bg.vhodhub.notification.PushSender.Result;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.sql.Timestamp;
import java.time.Instant;
import java.util.*;

/**
 * Outbox relay. FOR UPDATE SKIP LOCKED lets several app instances run it concurrently without double-sending.
 * MVP trade-off: row locks are held while calling FCM (batch of 50). If FCM latency becomes an issue,
 * switch to claim-then-send (UPDATE ... SET push_status='SENDING', claimed_at=now()) in two short transactions.
 */
@Component
class FcmDispatcher {
    private record Row(UUID id, UUID userId, String title, String body, String data, int attempts) {}

    private final JdbcTemplate jdbc;
    private final PushSender sender;
    private final ObjectMapper json;
    private final int maxAttempts;

    FcmDispatcher(JdbcTemplate jdbc, PushSender sender, ObjectMapper json, @Value("${vhodhub.push.max-attempts}") int maxAttempts) {
        this.jdbc = jdbc; this.sender = sender; this.json = json; this.maxAttempts = maxAttempts;
    }

    @Scheduled(fixedDelayString = "${vhodhub.push.poll-ms}")
    @Transactional
    public void dispatch() {
        List<Row> batch = jdbc.query("""
                SELECT id, user_id, title, body, data::text, push_attempts FROM notifications
                WHERE push_status = 'PENDING' AND next_attempt_at <= now()
                ORDER BY next_attempt_at LIMIT 50 FOR UPDATE SKIP LOCKED""",
                (rs, i) -> new Row(rs.getObject(1, UUID.class), rs.getObject(2, UUID.class), rs.getString(3), rs.getString(4), rs.getString(5), rs.getInt(6)));

        for (Row n : batch) {
            List<String> tokens = jdbc.queryForList("SELECT fcm_token FROM device_tokens WHERE user_id = ?", String.class, n.userId());
            if (tokens.isEmpty()) { jdbc.update("UPDATE notifications SET push_status='SKIPPED' WHERE id=?", n.id()); continue; }   // inbox row remains

            Map<String, String> data = parse(n.data());
            boolean ok = false, transientFailure = false;
            for (String t : tokens) {
                Result r = sender.send(t, n.title(), n.body(), data);
                switch (r) {
                    case OK            -> ok = true;
                    case INVALID_TOKEN -> jdbc.update("DELETE FROM device_tokens WHERE fcm_token = ?", t);   // prune dead tokens
                    case RETRY         -> transientFailure = true;
                }
            }
            if (ok) jdbc.update("UPDATE notifications SET push_status='SENT', sent_at=now(), push_attempts=push_attempts+1 WHERE id=?", n.id());
            else if (transientFailure && n.attempts() + 1 < maxAttempts) {
                long backoffSeconds = (long) Math.pow(2, n.attempts() + 1) * 15;                              // 30s, 60s, 120s, 240s
                jdbc.update("UPDATE notifications SET push_attempts=push_attempts+1, next_attempt_at=? WHERE id=?",
                        Timestamp.from(Instant.now().plusSeconds(backoffSeconds)), n.id());
            } else jdbc.update("UPDATE notifications SET push_status = ?, push_attempts=push_attempts+1 WHERE id=?", transientFailure ? "FAILED" : "SKIPPED", n.id());
        }
    }

    private Map<String, String> parse(String j) {
        try { return json.readValue(j, new TypeReference<Map<String, String>>() {}); } catch (Exception e) { return Map.of(); }
    }
}
