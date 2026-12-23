package com.mori.membership;

import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.PrePersist;
import jakarta.persistence.Table;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;
import lombok.Getter;
import lombok.Setter;
import org.hibernate.annotations.Immutable;

/** Append-only card ledger row. PAYMENT amounts are negative, REFUND/TOPUP positive. */
@Entity
@Immutable
@Table(name = "card_transactions")
@Getter
@Setter
public class CardTransaction {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    private UUID cardId;

    @Enumerated(EnumType.STRING)
    private CardTxType type;

    private BigDecimal amount;
    private BigDecimal balanceAfter;
    private UUID orderId;
    private String note;
    private UUID createdBy;
    private Instant createdAt;

    @PrePersist
    void onCreate() {
        createdAt = Instant.now();
    }
}
