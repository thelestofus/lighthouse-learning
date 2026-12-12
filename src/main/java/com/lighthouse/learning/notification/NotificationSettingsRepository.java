package com.lighthouse.learning.notification;

import jakarta.persistence.LockModeType;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;

interface NotificationSettingsRepository extends JpaRepository<NotificationSettings, Short> {

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select s from NotificationSettings s where s.id = :id")
    Optional<NotificationSettings> lockById(short id);
}
