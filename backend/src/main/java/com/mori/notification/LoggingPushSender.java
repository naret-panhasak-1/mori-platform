package com.mori.notification;

import java.util.List;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

/** Used when FCM is not enabled (local development): records that a push would be sent, delivers nothing. */
@Component
@ConditionalOnProperty(name = "mori.push.fcm.enabled", havingValue = "false", matchIfMissing = true)
public class LoggingPushSender implements PushSender {

    private static final Logger log = LoggerFactory.getLogger(LoggingPushSender.class);

    @Override
    public void send(List<DeviceToken> devices, String title, String body, String deepLink) {
        log.info("[PUSH not delivered: no FCM configured] devices={} title={}", devices.size(), title);
    }
}
