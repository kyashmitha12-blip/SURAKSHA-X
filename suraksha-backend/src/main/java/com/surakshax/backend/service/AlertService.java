package com.surakshax.backend.service;

import com.surakshax.backend.model.entity.AlertEntity;
import com.surakshax.backend.model.entity.RiskThresholdEntity;
import com.surakshax.backend.model.entity.SensorReadingEntity;
import com.surakshax.backend.model.enums.*;
import com.surakshax.backend.repository.AlertRepository;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Optional;

@Service
public class AlertService {

    private final AlertRepository alertRepository;
    private final CaregiverNotificationService notificationService;

    public AlertService(AlertRepository alertRepository, CaregiverNotificationService notificationService) {
        this.alertRepository = alertRepository;
        this.notificationService = notificationService;
    }

    @Transactional
    public Optional<AlertEntity> recordAlertIfNotInCooldown(
            String deviceId,
            AlertCategory category,
            RiskLevel riskLevel,
            String description,
            SensorReadingEntity reading,
            MovementState movementState,
            String alertSource,
            DataSourceType dataSource,
            RiskThresholdEntity thresholds) {

        Instant now = Instant.now();
        Optional<AlertEntity> lastAlert = alertRepository
                .findTopByDeviceIdAndAlertCategoryAndDataSourceOrderByCreatedAtDesc(deviceId, category, dataSource);

        if (lastAlert.isPresent()) {
            long elapsedSeconds = Duration.between(lastAlert.get().getCreatedAt(), now).getSeconds();
            if (elapsedSeconds < thresholds.getAlertCooldownSeconds()) {
                return Optional.empty();
            }
        }

        AlertEntity alert = new AlertEntity();
        alert.setDeviceId(deviceId);
        alert.setAlertCategory(category);
        alert.setRiskLevel(riskLevel);
        alert.setEventDescription(description);
        if (reading != null) {
            alert.setTemperatureAtDetection(reading.getTemperature());
            alert.setHumidityAtDetection(reading.getHumidity());
            alert.setAccelerationMagnitude(reading.getAccelerationMagnitude());
        }
        alert.setMovementState(movementState);
        alert.setAlertSource(alertSource);
        alert.setDataSource(dataSource);
        alert.setCreatedAt(now);

        AlertEntity saved = alertRepository.save(alert);
        saved = applyNotification(saved);
        return Optional.of(saved);
    }

    /**
     * Records a confirmed fall exactly once per firmware incident id.
     * A latched incident that is reported on every telemetry packet never re-notifies.
     */
    @Transactional
    public Optional<AlertEntity> recordFallIncidentIfNew(
            String deviceId,
            String incidentId,
            String description,
            SensorReadingEntity reading,
            DataSourceType dataSource,
            RiskThresholdEntity thresholds) {

        if (incidentId == null || incidentId.isBlank()) {
            return recordAlertIfNotInCooldown(
                    deviceId, AlertCategory.CONFIRMED_FALL, RiskLevel.CRITICAL, description,
                    reading, MovementState.CONFIRMED_FALL, "MOVEMENT_ENGINE", dataSource, thresholds);
        }
        if (alertRepository.existsByDeviceIdAndIncidentId(deviceId, incidentId)) {
            return Optional.empty();
        }

        AlertEntity alert = new AlertEntity();
        alert.setDeviceId(deviceId);
        alert.setAlertCategory(AlertCategory.CONFIRMED_FALL);
        alert.setRiskLevel(RiskLevel.CRITICAL);
        alert.setEventDescription(description);
        alert.setIncidentId(incidentId);
        if (reading != null) {
            alert.setTemperatureAtDetection(reading.getTemperature());
            alert.setHumidityAtDetection(reading.getHumidity());
            alert.setAccelerationMagnitude(reading.getAccelerationMagnitude());
        }
        alert.setMovementState(MovementState.CONFIRMED_FALL);
        alert.setAlertSource("MOVEMENT_ENGINE");
        alert.setDataSource(dataSource);
        alert.setCreatedAt(Instant.now());

        AlertEntity saved = alertRepository.save(alert);
        saved = applyNotification(saved);
        return Optional.of(saved);
    }

    private AlertEntity applyNotification(AlertEntity saved) {
        boolean caregiverSmsEligible = saved.getAlertCategory() == AlertCategory.CONFIRMED_FALL
                && saved.getDataSource() == DataSourceType.HARDWARE;
        if (caregiverSmsEligible) {
            NotificationStatus notifStatus = notificationService.notifyCaregiver(saved);
            saved.setNotificationStatus(notifStatus);
            return alertRepository.save(saved);
        }
        if (saved.getRiskLevel() == RiskLevel.CRITICAL) {
            saved.setNotificationStatus(NotificationStatus.NOT_CONFIGURED);
            return alertRepository.save(saved);
        }
        return saved;
    }

    public List<AlertEntity> getRecentAlerts(DataSourceType dataSource, int limit) {
        return alertRepository.findByDataSourceOrderByCreatedAtDesc(dataSource, PageRequest.of(0, Math.max(1, limit)));
    }

    @Transactional
    public AlertEntity acknowledgeAlert(Long alertId, String acknowledgedBy) {
        AlertEntity alert = alertRepository.findById(alertId)
                .orElseThrow(() -> new IllegalArgumentException("Alert not found: " + alertId));
        alert.setAcknowledged(true);
        alert.setAcknowledgedBy(acknowledgedBy != null && !acknowledgedBy.isBlank() ? acknowledgedBy : "Operator");
        alert.setAcknowledgedAt(Instant.now());
        // Note: Acknowledging an alert does NOT mark the person's physical condition as safe.
        return alertRepository.save(alert);
    }
}
