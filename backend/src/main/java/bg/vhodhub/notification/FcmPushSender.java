package bg.vhodhub.notification;

import com.google.auth.oauth2.GoogleCredentials;
import com.google.firebase.FirebaseApp;
import com.google.firebase.FirebaseOptions;
import com.google.firebase.messaging.*;
import jakarta.annotation.PostConstruct;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

import java.io.FileInputStream;
import java.io.IOException;
import java.util.Map;

@Component
@ConditionalOnProperty(name = "vhodhub.fcm.enabled", havingValue = "true")
class FcmPushSender implements PushSender {
    private final String credentialsPath;
    FcmPushSender(@Value("${vhodhub.fcm.credentials-path}") String credentialsPath) { this.credentialsPath = credentialsPath; }

    @PostConstruct
    void init() throws IOException {
        if (FirebaseApp.getApps().isEmpty())
            try (var in = new FileInputStream(credentialsPath)) {
                FirebaseApp.initializeApp(FirebaseOptions.builder().setCredentials(GoogleCredentials.fromStream(in)).build());
            }
    }

    @Override
    public Result send(String token, String title, String body, Map<String, String> data) {
        Message m = Message.builder().setToken(token)
                .setNotification(Notification.builder().setTitle(title).setBody(body).build())
                .putAllData(data)
                .setAndroidConfig(AndroidConfig.builder().setPriority(AndroidConfig.Priority.HIGH).build())
                .setApnsConfig(ApnsConfig.builder().setAps(Aps.builder().setSound("default").build()).build())
                .build();
        try {
            FirebaseMessaging.getInstance().send(m);
            return Result.OK;
        } catch (FirebaseMessagingException e) {
            MessagingErrorCode c = e.getMessagingErrorCode();
            return (c == MessagingErrorCode.UNREGISTERED || c == MessagingErrorCode.SENDER_ID_MISMATCH) ? Result.INVALID_TOKEN : Result.RETRY;
        }
    }
}
