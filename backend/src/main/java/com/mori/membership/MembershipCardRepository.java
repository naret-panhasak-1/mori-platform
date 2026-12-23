package com.mori.membership;

import jakarta.persistence.LockModeType;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface MembershipCardRepository extends JpaRepository<MembershipCard, UUID>, JpaSpecificationExecutor<MembershipCard> {

    Optional<MembershipCard> findByCardHash(String cardHash);

    List<MembershipCard> findByUserIdOrderByDefaultCardDescLinkedAtAsc(UUID userId);

    Optional<MembershipCard> findByUserIdAndDefaultCardTrue(UUID userId);

    Optional<MembershipCard> findByIdAndUserId(UUID id, UUID userId);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select c from MembershipCard c where c.id = :id")
    Optional<MembershipCard> findByIdForUpdate(@Param("id") UUID id);
}
