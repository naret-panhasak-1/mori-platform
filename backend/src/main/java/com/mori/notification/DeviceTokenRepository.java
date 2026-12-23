package com.mori.notification;

import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.transaction.annotation.Transactional;

public interface DeviceTokenRepository extends JpaRepository<DeviceToken, UUID> {

    Optional<DeviceToken> findByUserIdAndDeviceId(UUID userId, String deviceId);

    List<DeviceToken> findByUserId(UUID userId);

    @Transactional
    void deleteByFcmTokenIn(Collection<String> fcmTokens);

    @Transactional
    void deleteByUserId(UUID userId);

    @Transactional
    void deleteByUserIdAndDeviceId(UUID userId, String deviceId);

    /** A phone handed to another customer must stop receiving the previous customer's notifications. */
    @Transactional
    void deleteByFcmTokenAndUserIdNot(String fcmToken, UUID userId);
}
