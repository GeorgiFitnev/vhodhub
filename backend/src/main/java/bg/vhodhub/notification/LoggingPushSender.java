package bg.vhodhub.notification;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

import java.util.Map;

/** Default in dev/test (vhodhub.fcm.enabled=false). */
@Component
@ConditionalOnProperty(name = "vhodhub.fcm.enabled", havingValue = "false", matchIfMissing = true)
class LoggingPushSender implements PushSender {
    private static final Logger log = LoggerFactory.getLogger(LoggingPushSender.class);

    @Override public Result send(String token, String title, String body, Map<String, String> data) {
        log.info("[push:dry-run] token={}… title='{}' body='{}' data={}", token.substring(0, Math.min(8, token.length())), title, body, data);
        return Result.OK;
    }
}
