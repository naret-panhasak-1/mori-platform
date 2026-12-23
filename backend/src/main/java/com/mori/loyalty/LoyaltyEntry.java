package com.mori.loyalty;

import jakarta.persistence.Column;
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
import org.hibernate.annotations.Immutable;

/** One immutable ledger row. The database also rejects UPDATE and DELETE on this table. */
@Entity
@Immutable
@Table(name = "loyalty_ledger")
@Getter
@Setter
public class LoyaltyEntry {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    private UUID userId;

    @Enumerated(EnumType.STRING)
    private BalanceType balanceType;

    @Enumerated(EnumType.STRING)
    private LedgerType type;

    private int amount;
    private int balanceAfter;
    private String refType;
    private UUID refId;
    private String note;
    private Instant expiresAt;
    private UUID createdBy;
    private Instant createdAt;

    @Column(insertable = false, updatable = false)
    private Long seq;

    @PrePersist
    void onCreate() {
        createdAt = Instant.now();
    }
}
