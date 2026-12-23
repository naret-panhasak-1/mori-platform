package com.mori.promotion;

import jakarta.persistence.LockModeType;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface PromotionRepository extends JpaRepository<Promotion, UUID> {

    @Query("select p from Promotion p where p.active = true and p.startsAt <= :now and p.endsAt >= :now "
            + "order by p.startsAt desc")
    List<Promotion> findActiveAt(@Param("now") Instant now);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select p from Promotion p where p.id = :id")
    Optional<Promotion> findByIdForUpdate(@Param("id") UUID id);

    @Query(value = "select product_id from promotion_products where promotion_id = :id", nativeQuery = true)
    List<UUID> findProductIds(@Param("id") UUID id);

    @Query(value = "select outlet_id from promotion_outlets where promotion_id = :id", nativeQuery = true)
    List<UUID> findOutletIds(@Param("id") UUID id);

    @Query(value = "select count(*) from promotion_usages where promotion_id = :id", nativeQuery = true)
    long countUsages(@Param("id") UUID id);

    @Query(value = "select count(*) from membership_cards where user_id = :userId and status = 'ACTIVE'",
            nativeQuery = true)
    long countActiveCards(@Param("userId") UUID userId);
}
