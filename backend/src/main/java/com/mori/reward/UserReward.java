package com.mori.reward;

import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.PrePersist;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.UUID;
import lombok.Getter;
import lombok.Setter;

@Entity
@Table(name = "user_rewards")
@Getter
@Setter
public class UserReward {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    private UUID userId;
    private UUID rewardId;

    @Enumerated(EnumType.STRING)
    private UserRewardStatus status = UserRewardStatus.AVAILABLE;

    private Instant expiresAt;
    private UUID usedOrderId;
    private Instant redeemedAt;
    private Instant usedAt;

    @PrePersist
    void onCreate() {
        redeemedAt = Instant.now();
    }
}
