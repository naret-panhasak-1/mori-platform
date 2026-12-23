package com.mori.reward;

import jakarta.persistence.LockModeType;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface UserRewardRepository extends JpaRepository<UserReward, UUID> {

    List<UserReward> findByUserIdOrderByRedeemedAtDesc(UUID userId, Pageable pageable);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select u from UserReward u where u.id = :id")
    Optional<UserReward> findByIdForUpdate(@Param("id") UUID id);
}
