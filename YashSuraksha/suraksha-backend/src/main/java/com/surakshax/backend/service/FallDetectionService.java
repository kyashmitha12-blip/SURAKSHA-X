package com.surakshax.backend.service;

import com.surakshax.backend.model.entity.RiskThresholdEntity;
import com.surakshax.backend.model.enums.DataSourceType;
import com.surakshax.backend.model.enums.MovementState;
import org.springframework.stereotype.Service;

import java.time.Duration;
import java.time.Instant;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Multi-stage fall detection and movement state machine.
 * Stages:
 * 1. Free-fall or sudden jolt detection
 * 2. Impact spike + orientation/gyroscope change -> POTENTIAL_FALL
 * 3. Post-impact inactivity confirmation window -> CONFIRMED_FALL (or reset if normal movement resumes)
 * 4. Prolonged stillness without prior impact -> UNUSUAL_INACTIVITY
 */
@Service
public class FallDetectionService {

    private static final double GRAVITY_MS2 = 9.81;

    private final Map<String, DeviceMotionTracker> trackers = new ConcurrentHashMap<>();

    public synchronized MovementEvaluation evaluateMovement(
            String deviceId,
            DataSourceType dataSource,
            Double accelMag,
            Double gyroMag,
            Instant timestamp,
            RiskThresholdEntity thresholds) {

        if (accelMag == null || gyroMag == null || timestamp == null) {
            return new MovementEvaluation(MovementState.SENSOR_UNAVAILABLE, false, null);
        }

        String key = deviceId + "::" + dataSource.name();
        DeviceMotionTracker tracker = trackers.computeIfAbsent(key, k -> new DeviceMotionTracker());

        // Check if prior free-fall window expired (e.g., > 2 seconds without impact)
        if (tracker.freeFallDetectedAt != null
                && Duration.between(tracker.freeFallDetectedAt, timestamp).getSeconds() > 2) {
            tracker.freeFallDetectedAt = null;
        }

        boolean isFreeFall = accelMag < thresholds.getFreeFallAccelThreshold();
        boolean isHighImpact = accelMag >= thresholds.getImpactAccelThreshold();
        boolean isHighRotation = gyroMag >= thresholds.getGyroRotationThreshold();
        boolean isStill = Math.abs(accelMag - GRAVITY_MS2) <= thresholds.getInactivityAccelDeltaThreshold()
                && gyroMag < 0.35;

        if (isFreeFall) {
            tracker.freeFallDetectedAt = timestamp;
        }

        // If already in POTENTIAL_FALL, evaluate confirmation or recovery
        if (tracker.currentState == MovementState.POTENTIAL_FALL && tracker.potentialFallAt != null) {
            long secondsSinceImpact = Duration.between(tracker.potentialFallAt, timestamp).getSeconds();
            if (isStill) {
                if (secondsSinceImpact >= thresholds.getFallConfirmationSeconds()) {
                    tracker.currentState = MovementState.CONFIRMED_FALL;
                    return new MovementEvaluation(MovementState.CONFIRMED_FALL, false, tracker.potentialFallAt);
                }
                return new MovementEvaluation(MovementState.POTENTIAL_FALL, true, tracker.potentialFallAt);
            } else if (!isHighImpact && secondsSinceImpact >= 2) {
                // Wearer resumed active movement -> false-positive reduction
                tracker.currentState = MovementState.NORMAL_MOVEMENT;
                tracker.potentialFallAt = null;
                tracker.stillSince = null;
            } else {
                return new MovementEvaluation(MovementState.POTENTIAL_FALL, true, tracker.potentialFallAt);
            }
        }

        // If already CONFIRMED_FALL, stay confirmed until significant recovery movement
        if (tracker.currentState == MovementState.CONFIRMED_FALL) {
            if (!isStill && !isHighImpact && accelMag > 11.5 && gyroMag > 1.2) {
                tracker.currentState = MovementState.NORMAL_MOVEMENT;
                tracker.potentialFallAt = null;
                tracker.stillSince = null;
            } else {
                return new MovementEvaluation(MovementState.CONFIRMED_FALL, false, tracker.potentialFallAt);
            }
        }

        // Stage 2: Impact + orientation/rotation change (or free-fall followed by impact)
        if (isHighImpact && (isHighRotation || tracker.freeFallDetectedAt != null)) {
            tracker.currentState = MovementState.POTENTIAL_FALL;
            tracker.potentialFallAt = timestamp;
            tracker.freeFallDetectedAt = null;
            tracker.stillSince = isStill ? timestamp : null;
            return new MovementEvaluation(MovementState.POTENTIAL_FALL, true, tracker.potentialFallAt);
        }

        // Sudden acceleration/deceleration without confirmed orientation change
        if (isHighImpact || isFreeFall || Math.abs(accelMag - GRAVITY_MS2) > 6.0) {
            tracker.currentState = MovementState.SUDDEN_MOVEMENT;
            tracker.stillSince = null;
            return new MovementEvaluation(MovementState.SUDDEN_MOVEMENT, false, null);
        }

        // Inactivity tracking
        if (isStill) {
            if (tracker.stillSince == null) {
                tracker.stillSince = timestamp;
            }
            long stillSeconds = Duration.between(tracker.stillSince, timestamp).getSeconds();
            if (stillSeconds >= thresholds.getInactivityWarningSeconds()) {
                tracker.currentState = MovementState.UNUSUAL_INACTIVITY;
                return new MovementEvaluation(MovementState.UNUSUAL_INACTIVITY, false, null);
            }
        } else {
            tracker.stillSince = null;
        }

        tracker.currentState = MovementState.NORMAL_MOVEMENT;
        return new MovementEvaluation(MovementState.NORMAL_MOVEMENT, false, null);
    }

    public synchronized void resetTracker(String deviceId, DataSourceType dataSource) {
        trackers.remove(deviceId + "::" + dataSource.name());
    }

    private static class DeviceMotionTracker {
        MovementState currentState = MovementState.NORMAL_MOVEMENT;
        Instant freeFallDetectedAt;
        Instant potentialFallAt;
        Instant stillSince;
    }

    public record MovementEvaluation(
            MovementState state,
            boolean pendingConfirmation,
            Instant fallDetectedAt) {
    }
}
