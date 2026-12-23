package com.mori.auth;

import com.mori.config.AppProperties;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

/**
 * Default SmsSender: does not contact any provider. In dev mode it logs the message so the OTP flow
 * can be exercised locally; otherwise it logs only that a message was requested (never the code).
 */
@Component
public class LoggingSmsSender implements SmsSender {

    private static final Logger log = LoggerFactory.getLogger(LoggingSmsSender.class);

    private final boolean devMode;

    public LoggingSmsSender(AppProperties props) {
        this.devMode = props.otp().devMode();
    }

    @Override
    public void send(String phoneE164, String message) {
        if (devMode) {
            log.info("[DEV SMS] to={} message={}", phoneE164, message);
        } else {
            log.warn("No SMS provider configured; message to {} was not delivered", phoneE164);
        }
    }
}
