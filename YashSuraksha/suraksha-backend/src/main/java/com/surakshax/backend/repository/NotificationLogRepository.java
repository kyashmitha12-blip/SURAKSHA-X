package com.surakshax.backend.repository;

import com.surakshax.backend.model.entity.NotificationLogEntity;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.List;
import java.util.Optional;

public interface NotificationLogRepository extends JpaRepository<NotificationLogEntity, Long> {
    List<NotificationLogEntity> findByAlertIdOrderByCreatedAtDesc(Long alertId);

    Optional<NotificationLogEntity> findTopByOrderByCreatedAtDesc();
}
