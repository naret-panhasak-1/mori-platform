package com.mori.reward;

import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.math.BigDecimal;
import java.util.UUID;
import lombok.Getter;
import lombok.Setter;

@Entity
@Table(name = "rewards")
@Getter
@Setter
public class Reward {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    private String name;
    private String description;
    private int costBubbles;
    private boolean active = true;

    @Enumerated(EnumType.STRING)
    private RewardType type = RewardType.FIXED_DISCOUNT;

    private BigDecimal value = BigDecimal.ZERO;
    private int validityDays = 30;
}
