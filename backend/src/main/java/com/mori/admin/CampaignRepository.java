package com.mori.admin;

import jakarta.persistence.LockModeType;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface CampaignRepository extends JpaRepository<NotificationCampaign, UUID> {

    Page<NotificationCampaign> findAllByOrderByCreatedAtDesc(Pageable pageable);

    List<NotificationCampaign> findByStatusAndScheduledAtLessThanEqual(CampaignStatus status, Instant now);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select c from NotificationCampaign c where c.id = :id")
    Optional<NotificationCampaign> findByIdForUpdate(@Param("id") UUID id);
}
