package com.mori.notification;

import com.google.auth.oauth2.GoogleCredentials;
import com.google.firebase.FirebaseApp;
import com.google.firebase.FirebaseOptions;
import com.google.firebase.messaging.AndroidConfig;
import com.google.firebase.messaging.ApnsConfig;
import com.google.firebase.messaging.Aps;
import com.google.firebase.messaging.BatchResponse;
import com.google.firebase.messaging.FirebaseMessaging;
import com.google.firebase.messaging.FirebaseMessagingException;
import com.google.firebase.messaging.Message;
import com.google.firebase.messaging.MessagingErrorCode;
import com.google.firebase.messaging.SendResponse;
import java.io.ByteArrayInputStream;
import java.io.FileInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Base64;
import java.util.List;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

/**
 * Delivers push notifications through Firebase Cloud Messaging.
 *
 * <p>Enabled with {@code FCM_ENABLED=true} plus a service-account key given either as a file
 * ({@code FCM_CREDENTIALS_FILE}) or as base64 text ({@code FCM_CREDENTIALS_BASE64}). Device tokens that FCM
 * reports as no longer registered are deleted so they are not retried forever.
 */
@Component
@ConditionalOnProperty(name = "mori.push.fcm.enabled", havingValue = "true")
public class FcmPushSender implements PushSender {

    private static final Logger log = LoggerFactory.getLogger(FcmPushSender.class);
    private static final int MAX_BATCH = 500;

    private final FirebaseMessaging messaging;
    private final DeviceTokenRepository deviceTokens;

    public FcmPushSender(@Value("${mori.push.fcm.credentials-file:}") String credentialsFile,
                         @Value("${mori.push.fcm.credentials-base64:}") String credentialsBase64,
                         DeviceTokenRepository deviceTokens) throws IOException {
        this.deviceTokens = deviceTokens;
        this.messaging = FirebaseMessaging.getInstance(firebaseApp(credentialsFile, credentialsBase64));
    }

    private static FirebaseApp firebaseApp(String credentialsFile, String credentialsBase64) throws IOException {
        if (!FirebaseApp.getApps().isEmpty()) {
            return FirebaseApp.getInstance();
        }
        try (InputStream key = openKey(credentialsFile, credentialsBase64)) {
            FirebaseOptions options = FirebaseOptions.builder()
                    .setCredentials(GoogleCredentials.fromStream(key))
                    .setConnectTimeout(5_000)
                    .setReadTimeout(10_000)
                    .build();
            return FirebaseApp.initializeApp(options);
        }
    }

    private static InputStream openKey(String credentialsFile, String credentialsBase64) throws IOException {
        if (credentialsFile != null && !credentialsFile.isBlank()) {
            return new FileInputStream(credentialsFile);
        }
        if (credentialsBase64 != null && !credentialsBase64.isBlank()) {
            return new ByteArrayInputStream(Base64.getDecoder()
                    .decode(credentialsBase64.trim().getBytes(StandardCharsets.UTF_8)));
        }
        throw new IllegalStateException(
                "FCM_ENABLED is true but neither FCM_CREDENTIALS_FILE nor FCM_CREDENTIALS_BASE64 is set");
    }

    @Override
    public void send(List<DeviceToken> devices, String title, String body, String deepLink) {
        for (int from = 0; from < devices.size(); from += MAX_BATCH) {
            sendBatch(devices.subList(from, Math.min(devices.size(), from + MAX_BATCH)), title, body, deepLink);
        }
    }

    private void sendBatch(List<DeviceToken> batch, String title, String body, String deepLink) {
        List<Message> messages = new ArrayList<>(batch.size());
        for (DeviceToken device : batch) {
            messages.add(message(device.getFcmToken(), title, body, deepLink));
        }
        BatchResponse response;
        try {
            response = messaging.sendEach(messages);
        } catch (FirebaseMessagingException e) {
            log.warn("FCM send failed: {} ({})", e.getMessage(), e.getMessagingErrorCode());
            return;
        }
        List<String> stale = new ArrayList<>();
        List<SendResponse> results = response.getResponses();
        for (int i = 0; i < results.size(); i++) {
            SendResponse result = results.get(i);
            if (result.isSuccessful()) {
                continue;
            }
            FirebaseMessagingException error = result.getException();
            if (error != null && error.getMessagingErrorCode() == MessagingErrorCode.UNREGISTERED) {
                stale.add(batch.get(i).getFcmToken());
            } else {
                log.warn("FCM rejected one message: {}", error == null ? "unknown error" : error.getMessage());
            }
        }
        if (!stale.isEmpty()) {
            deviceTokens.deleteByFcmTokenIn(stale);
            log.info("Removed {} unregistered device token(s)", stale.size());
        }
    }

    private static Message message(String token, String title, String body, String deepLink) {
        Message.Builder builder = Message.builder()
                .setToken(token)
                .setNotification(com.google.firebase.messaging.Notification.builder()
                        .setTitle(title).setBody(body).build())
                .setAndroidConfig(AndroidConfig.builder().setPriority(AndroidConfig.Priority.HIGH).build())
                .setApnsConfig(ApnsConfig.builder().setAps(Aps.builder().setSound("default").build()).build());
        if (deepLink != null && !deepLink.isBlank()) {
            builder.putData("deepLink", deepLink);
        }
        return builder.build();
    }
}
