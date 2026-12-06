package com.surakshax.backend.service;

import com.surakshax.backend.model.entity.RiskAssessmentEntity;
import com.surakshax.backend.model.entity.RiskThresholdEntity;
import com.surakshax.backend.model.entity.SensorReadingEntity;
import com.surakshax.backend.model.enums.*;
import com.surakshax.backend.repository.RiskAssessmentRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;

@Service
public class RiskAssessmentService {

    private final FallDetectionService fallDetectionService;
    private final EnvironmentWarningService environmentWarningService;
    private final RiskAssessmentRepository riskAssessmentRepository;
    private final AlertService alertService;

    public RiskAssessmentService(
            FallDetectionService fallDetectionService,
            EnvironmentWarningService environmentWarningService,
            RiskAssessmentRepository riskAssessmentRepository,
            AlertService alertService) {
        this.fallDetectionService = fallDetectionService;
        this.environmentWarningService = environmentWarningService;
        this.riskAssessmentRepository = riskAssessmentRepository;
        this.alertService = alertService;
    }

    public ValidationResult validateReading(SensorReadingEntity reading) {
        List<String> issues = new ArrayList<>();

        if (reading.getTemperature() == null || Double.isNaN(reading.getTemperature())
                || reading.getTemperature() < -40.0 || reading.getTemperature() > 85.0) {
            issues.add("DHT22 temperature missing or out of valid range (-40..85 C)");
        }
        if (reading.getHumidity() == null || Double.isNaN(reading.getHumidity())
                || reading.getHumidity() < 0.0 || reading.getHumidity() > 100.0) {
            issues.add("DHT22 humidity missing or out of valid range (0..100%)");
        }
        if (reading.getAccelerationX() == null || reading.getAccelerationY() == null || reading.getAccelerationZ() == null
                || !isFinite(reading.getAccelerationX()) || !isFinite(reading.getAccelerationY()) || !isFinite(reading.getAccelerationZ())) {
            issues.add("MPU acceleration axes missing or invalid");
        }
        if (reading.getGyroscopeX() == null || reading.getGyroscopeY() == null || reading.getGyroscopeZ() == null
                || !isFinite(reading.getGyroscopeX()) || !isFinite(reading.getGyroscopeY()) || !isFinite(reading.getGyroscopeZ())) {
            issues.add("MPU gyroscope axes missing or invalid");
        }

        boolean envValid = reading.getTemperature() != null && reading.getHumidity() != null
                && !Double.isNaN(reading.getTemperature()) && !Double.isNaN(reading.getHumidity())
                && reading.getTemperature() >= -40.0 && reading.getTemperature() <= 85.0
                && reading.getHumidity() >= 0.0 && reading.getHumidity() <= 100.0;

        boolean mpuValid = reading.getAccelerationX() != null && reading.getAccelerationY() != null && reading.getAccelerationZ() != null
                && reading.getGyroscopeX() != null && reading.getGyroscopeY() != null && reading.getGyroscopeZ() != null
                && isFinite(reading.getAccelerationX()) && isFinite(reading.getAccelerationY()) && isFinite(reading.getAccelerationZ())
                && isFinite(reading.getGyroscopeX()) && isFinite(reading.getGyroscopeY()) && isFinite(reading.getGyroscopeZ());

        return new ValidationResult(issues.isEmpty(), envValid, mpuValid, String.join("; ", issues));
    }

    @Transactional
    public AssessmentOutput assessAndPersist(
            SensorReadingEntity reading,
            ValidationResult validation,
            RiskThresholdEntity thresholds) {

        DataSourceType source = reading.getDataSource();
        String deviceId = reading.getDeviceId();
        Instant now = reading.getRecordedAt() != null ? reading.getRecordedAt() : Instant.now();

        EnvironmentWarningService.EnvironmentEvaluation envEval =
                environmentWarningService.evaluate(deviceId, source, reading, thresholds);
        RiskLevel envRisk = !validation.envValid()
                ? RiskLevel.UNAVAILABLE
                : (envEval.anyWarning() ? RiskLevel.WARNING : RiskLevel.NORMAL);

        FallDetectionService.MovementEvaluation movementEval;
        RiskLevel moveRisk;
        if (validation.mpuValid()) {
            String firmwareFallState = reading.getFallState();
            if (source == DataSourceType.HARDWARE && firmwareFallState != null && !firmwareFallState.isBlank()) {
                movementEval = fromFirmwareFallState(firmwareFallState, now);
            } else {
                movementEval = fallDetectionService.evaluateMovement(
                        deviceId,
                        source,
                        reading.getAccelerationMagnitude(),
                        reading.getGyroscopeMagnitude(),
                        now,
                        thresholds);
            }
            moveRisk = mapMovementStateToRisk(movementEval.state());
        } else {
            movementEval = new FallDetectionService.MovementEvaluation(MovementState.SENSOR_UNAVAILABLE, false, null);
            moveRisk = RiskLevel.UNAVAILABLE;
        }

        RiskLevel overallRisk;
        OverallStatus overallStatus;
        String action;

        if (!validation.envValid() || !validation.mpuValid()) {
            // Never classify missing sensor data as a person's medical emergency or SAFE
            if (envRisk == RiskLevel.CRITICAL || moveRisk == RiskLevel.CRITICAL) {
                overallRisk = RiskLevel.CRITICAL;
                overallStatus = OverallStatus.CRITICAL;
                action = "Critical safety risk detected while partial sensor failure occurred. Check wearer and inspect hardware.";
            } else {
                overallRisk = RiskLevel.UNAVAILABLE;
                overallStatus = OverallStatus.SENSOR_ERROR;
                action = "Sensor data unavailable or invalid (" + validation.note() + "). Inspect DHT22/MPU hardware.";
            }
            alertService.recordAlertIfNotInCooldown(
                    deviceId,
                    AlertCategory.SENSOR_FAILURE,
                    RiskLevel.WARNING,
                    "Sensor reading failure: " + validation.note(),
                    reading,
                    movementEval.state(),
                    "SYSTEM_DIAGNOSTIC",
                    source,
                    thresholds
            );
        } else if (moveRisk == RiskLevel.CRITICAL) {
            overallRisk = RiskLevel.CRITICAL;
            overallStatus = OverallStatus.CRITICAL;
            action = buildActionMessage(envRisk, movementEval.state(), overallStatus);
        } else if (envRisk == RiskLevel.WARNING || moveRisk == RiskLevel.WARNING) {
            overallRisk = RiskLevel.WARNING;
            overallStatus = OverallStatus.WARNING;
            action = buildActionMessage(envRisk, movementEval.state(), overallStatus);
        } else {
            overallRisk = RiskLevel.NORMAL;
            overallStatus = OverallStatus.SAFE;
            action = "Conditions within configured safety thresholds. Continue routine monitoring.";
        }

        // Record safety alerts (with cooldown)
        if (envEval.temperatureWarning()) {
            alertService.recordAlertIfNotInCooldown(
                    deviceId, AlertCategory.HIGH_TEMPERATURE, RiskLevel.WARNING,
                    String.format("Prototype high ambient temperature: T=%.1fC (warn >= %.1fC, clear <= %.1fC)",
                            reading.getTemperature(), thresholds.getTempWarningC(), thresholds.getTempClearC()),
                    reading, movementEval.state(), "ENVIRONMENTAL_ENGINE", source, thresholds);
        }
        if (envEval.humidityWarning()) {
            alertService.recordAlertIfNotInCooldown(
                    deviceId, AlertCategory.HIGH_HUMIDITY, RiskLevel.WARNING,
                    String.format("Prototype high relative humidity: RH=%.1f%% (warn >= %.1f%%, clear <= %.1f%%)",
                            reading.getHumidity(), thresholds.getHumidityHighWarning(), thresholds.getHumidityHighClear()),
                    reading, movementEval.state(), "ENVIRONMENTAL_ENGINE", source, thresholds);
        }

        if (movementEval.state() == MovementState.CONFIRMED_FALL) {
            String incidentId = reading.getFallIncidentId();
            String description = String.format(
                    "Confirmed fall pattern (firmware multi-stage: impact + posture change + stillness): |a|=%.2f m/s2",
                    reading.getAccelerationMagnitude());
            if (source == DataSourceType.HARDWARE && incidentId != null && !incidentId.isBlank()) {
                alertService.recordFallIncidentIfNew(
                        deviceId, incidentId, description, reading, source, thresholds);
            } else {
                alertService.recordAlertIfNotInCooldown(
                        deviceId, AlertCategory.CONFIRMED_FALL, RiskLevel.CRITICAL,
                        description, reading, MovementState.CONFIRMED_FALL, "MOVEMENT_ENGINE", source, thresholds);
            }
        } else if (movementEval.state() == MovementState.POTENTIAL_FALL) {
            alertService.recordAlertIfNotInCooldown(
                    deviceId, AlertCategory.POTENTIAL_FALL, RiskLevel.WARNING,
                    String.format("Potential fall detected (awaiting confirmation): |a|=%.2f m/s2, |g|=%.2f rad/s",
                            reading.getAccelerationMagnitude(), reading.getGyroscopeMagnitude()),
                    reading, MovementState.POTENTIAL_FALL, "MOVEMENT_ENGINE", source, thresholds);
        } else if (movementEval.state() == MovementState.UNUSUAL_INACTIVITY) {
            alertService.recordAlertIfNotInCooldown(
                    deviceId, AlertCategory.UNUSUAL_INACTIVITY, RiskLevel.WARNING,
                    "Prolonged movement inactivity exceeded configured duration.",
                    reading, MovementState.UNUSUAL_INACTIVITY, "MOVEMENT_ENGINE", source, thresholds);
        }

        RiskAssessmentEntity entity = new RiskAssessmentEntity();
        entity.setDeviceId(deviceId);
        entity.setReadingId(reading.getId());
        entity.setEnvironmentalRisk(envRisk);
        entity.setMovementRisk(moveRisk);
        entity.setMovementState(movementEval.state());
        entity.setOverallRisk(overallRisk);
        entity.setOverallStatus(overallStatus);
        entity.setRecommendedAction(action);
        entity.setAssessmentEngine("RULE_BASED");
        entity.setHeatMetricNote(HeatStressCalculator.HEAT_METRIC_NOTE);
        entity.setDataSource(source);
        entity.setAssessedAt(now);

        RiskAssessmentEntity saved = riskAssessmentRepository.save(entity);
        return new AssessmentOutput(saved, movementEval.pendingConfirmation(), movementEval.fallDetectedAt());
    }

    private FallDetectionService.MovementEvaluation fromFirmwareFallState(String fallState, Instant now) {
        String state = fallState.trim().toUpperCase();
        return switch (state) {
            case "ALERT_LATCHED" -> new FallDetectionService.MovementEvaluation(
                    MovementState.CONFIRMED_FALL, false, now);
            case "CHECK_POSTURE", "CHECK_STILLNESS" -> new FallDetectionService.MovementEvaluation(
                    MovementState.POTENTIAL_FALL, true, now);
            default -> new FallDetectionService.MovementEvaluation(
                    MovementState.NORMAL_MOVEMENT, false, null);
        };
    }

    private RiskLevel mapMovementStateToRisk(MovementState state) {
        return switch (state) {
            case CONFIRMED_FALL -> RiskLevel.CRITICAL;
            case POTENTIAL_FALL, SUDDEN_MOVEMENT, UNUSUAL_INACTIVITY -> RiskLevel.WARNING;
            case NORMAL_MOVEMENT -> RiskLevel.NORMAL;
            case SENSOR_UNAVAILABLE -> RiskLevel.UNAVAILABLE;
        };
    }

    private String buildActionMessage(RiskLevel envRisk, MovementState moveState, OverallStatus overallStatus) {
        if (moveState == MovementState.CONFIRMED_FALL) {
            return "IMMEDIATE ATTENTION: Confirmed fall pattern detected. Check on wearer immediately.";
        }
        if (overallStatus == OverallStatus.CRITICAL) {
            return "Multiple safety risk indicators active. Verify wearer safety immediately.";
        }
        if (moveState == MovementState.POTENTIAL_FALL) {
            return "Potential fall event detected; monitoring post-event movement for confirmation.";
        }
        if (moveState == MovementState.UNUSUAL_INACTIVITY) {
            return "Prolonged inactivity detected. Check wearer responsiveness.";
        }
        if (envRisk == RiskLevel.WARNING) {
            return "Elevated heat exposure: monitor wearer condition and reduce heat exposure.";
        }
        return "Unusual sudden movement detected. Continue monitoring.";
    }

    private boolean isFinite(Double value) {
        return value != null && !Double.isNaN(value) && !Double.isInfinite(value);
    }

    public record ValidationResult(boolean allValid, boolean envValid, boolean mpuValid, String note) {}

    public record AssessmentOutput(
            RiskAssessmentEntity assessment,
            boolean potentialFallPendingConfirmation,
            Instant fallDetectedAt) {}
}
