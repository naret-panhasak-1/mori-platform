package com.mori.reward;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

public final class RewardDtos {

    private RewardDtos() {
    }

    public record RewardDto(UUID id, String name, String description, int costBubbles, String type,
                            BigDecimal value) {

        public static RewardDto from(Reward r) {
            return new RewardDto(r.getId(), r.getName(), r.getDescription(), r.getCostBubbles(),
                    r.getType().name(), r.getValue());
        }
    }

    public record UserRewardDto(UUID id, UUID rewardId, String name, String description, String type,
                                BigDecimal value, String status, Instant expiresAt, Instant redeemedAt) {
    }

    public record AppliedReward(UUID userRewardId, String title, BigDecimal discount) {
    }
}
