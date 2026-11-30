package bg.vhodhub.notification;

import java.util.Map;

public interface PushSender {
    enum Result { OK, INVALID_TOKEN, RETRY }
    Result send(String deviceToken, String title, String body, Map<String, String> data);
}
