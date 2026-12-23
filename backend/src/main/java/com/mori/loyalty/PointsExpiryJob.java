package com.mori.loyalty;

import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/** Removes expired points once a day (Cambodia time). Safe to run on several instances: each user is locked. */
@Component
public class PointsExpiryJob {

    private static final Logger log = LoggerFactory.getLogger(PointsExpiryJob.class);

    private final JdbcTemplate jdbc;
    private final LoyaltyService loyalty;

    public PointsExpiryJob(JdbcTemplate jdbc, LoyaltyService loyalty) {
        this.jdbc = jdbc;
        this.loyalty = loyalty;
    }

    @Scheduled(cron = "0 15 2 * * *", zone = "Asia/Phnom_Penh")
    public void expirePoints() {
        List<UUID> users = jdbc.queryForList(
                "select distinct user_id from loyalty_ledger where balance_type = 'POINTS' and amount > 0 "
                        + "and expires_at is not null and expires_at <= now()", UUID.class);
        int expiredUsers = 0;
        for (UUID userId : users) {
            try {
                if (loyalty.expirePointsFor(userId, Instant.now()) > 0) {
                    expiredUsers++;
                }
            } catch (RuntimeException e) {
                log.warn("Could not expire points for user {}: {}", userId, e.getMessage());
            }
        }
        log.info("Points expiry finished: {} candidate users, {} had points expired", users.size(), expiredUsers);
    }
}
