package com.mori.membership;

import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

public interface CardTransactionRepository extends JpaRepository<CardTransaction, UUID> {

    List<CardTransaction> findByCardIdOrderByCreatedAtDesc(UUID cardId, Pageable pageable);

    Optional<CardTransaction> findByOrderIdAndType(UUID orderId, CardTxType type);

    boolean existsByOrderIdAndType(UUID orderId, CardTxType type);
}
