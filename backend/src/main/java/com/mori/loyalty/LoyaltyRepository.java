package com.mori.loyalty;

import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

public interface LoyaltyRepository extends JpaRepository<LoyaltyEntry, UUID> {

    Optional<LoyaltyEntry> findFirstByUserIdAndBalanceTypeOrderBySeqDesc(UUID userId, BalanceType balanceType);

    List<LoyaltyEntry> findByUserIdAndBalanceTypeOrderBySeqDesc(UUID userId, BalanceType balanceType,
                                                                Pageable pageable);

    List<LoyaltyEntry> findByUserIdAndBalanceTypeOrderBySeqAsc(UUID userId, BalanceType balanceType);

    boolean existsByRefTypeAndRefIdAndType(String refType, UUID refId, LedgerType type);

    List<LoyaltyEntry> findByRefTypeAndRefId(String refType, UUID refId);
}
