package com.surakshax.backend.service;

import com.surakshax.backend.model.dto.SensorReadingRequest;
import com.surakshax.backend.model.dto.SimulationScenarioRequest;
import com.surakshax.backend.model.entity.RiskThresholdEntity;
import com.surakshax.backend.model.enums.*;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;

import java.time.Instant;
import java.util.concurrent.ThreadLocalRandom;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicReference;

/**
 * Isolated simulation engine.
 * Never writes to HARDWARE dataSource or overwrites real hardware device diagnostics.
 */
@Service
public class SimulationService {

    private final SensorIngestionService ingestionService;
    private final FallDetectionService fallDetectionService;
    private final AlertService alertService;
    private final ThresholdConfigService thresholdConfigService;
    private final String defaultDeviceId;

    private final AtomicReference<OperatingMode> operatingMode = new AtomicReference<>(OperatingMode.HARDWARE_USB);
    private final AtomicBoolean simulationRunning = new AtomicBoolean(false);
    private final AtomicReference<String> activeScenario = new AtomicReference<>("NORMAL");
    private final AtomicBoolean simulatedDisconnected = new AtomicBoolean(false);

    public SimulationService(
            SensorIngestionService ingestionService,
            FallDetectionService fallDetectionService,
            AlertService alertService,
            ThresholdConfigService thresholdConfigService,
            @Value("${suraksha.default-device-id:SURAKSHA-X-001}") String defaultDeviceId) {
        this.ingestionService = ingestionService;
        this.fallDetectionService = fallDetectionService;
        this.alertService = alertService;
        this.thresholdConfigService = thresholdConfigService;
        this.defaultDeviceId = defaultDeviceId;
    }

    public OperatingMode getOperatingMode() {
        return operatingMode.get();
    }

    public boolean isSimulationRunning() {
        return simulationRunning.get();
    }

    public String getActiveScenario() {
        return activeScenario.get();
    }

    public boolean isSimulatedDisconnected() {
        return simulatedDisconnected.get();
    }

    public synchronized void setOperatingMode(OperatingMode mode) {
        operatingMode.set(mode);
        if (mode != OperatingMode.SIMULATION) {
            stopSimulation();
        }
    }

    public synchronized void stopSimulation() {
        simulationRunning.set(false);
        simulatedDisconnected.set(false);
        activeScenario.set("NORMAL");
    }

    public synchronized void triggerScenario(SimulationScenarioRequest req) {
        operatingMode.set(OperatingMode.SIMULATION);
        String scenario = req.getScenario() == null ? "NORMAL" : req.getScenario().trim().toUpperCase();
        activeScenario.set(scenario);

        if ("STOP".equals(scenario)) {
            stopSimulation();
            operatingMode.set(OperatingMode.HARDWARE_USB);
            return;
        }

        if ("SENSOR_DISCONNECTED".equals(scenario)) {
            simulationRunning.set(false);
            simulatedDisconnected.set(true);
            RiskThresholdEntity thresholds = thresholdConfigService.getThresholds();
            alertService.recordAlertIfNotInCooldown(
                    defaultDeviceId,
                    AlertCategory.HARDWARE_DISCONNECTION,
                    RiskLevel.WARNING,
                    "Simulated hardware disconnection (SIMULATION MODE).",
                    null,
                    MovementState.SENSOR_UNAVAILABLE,
                    "SIMULATION",
                    DataSourceType.SIMULATION,
                    thresholds
            );
            return;
        }

        simulatedDisconnected.set(false);
        simulationRunning.set(true);

        if ("HEAT_WARNING".equals(scenario) || "HIGH_HEAT_RISK".equals(scenario)) {
            // The hysteresis rule needs two valid readings before a warning.
            final boolean severe = "HIGH_HEAT_RISK".equals(scenario);
            final double temp = severe ? 40.5 : 36.2;
            final double humidity = severe ? 83.0 : 82.0;
            Instant first = Instant.now().minusMillis(250);
            ingestSim(temp, humidity, 0.1, 0.1, 9.8, 0.02, 0.02, 0.01, first);
            ingestSim(temp, humidity, 0.1, 0.1, 9.8, 0.02, 0.02, 0.01, Instant.now());
            return;
        }

        if ("CONFIRMED_FALL".equals(scenario)) {
            // Execute genuine multi-stage sequence: free-fall -> impact+rotation -> post-impact stillness
            fallDetectionService.resetTracker(defaultDeviceId, DataSourceType.SIMULATION);
            Instant base = Instant.now().minusSeconds(6);
            ingestSim(30.5, 55.0, 0.2, 0.2, 1.8, 0.5, 0.4, 0.3, base); // Stage 1: Free-fall
            ingestSim(30.5, 55.0, 14.0, 16.5, 12.0, 2.4, 2.1, 1.5, base.plusSeconds(1)); // Stage 2: Impact + rotation -> POTENTIAL_FALL
            ingestSim(30.5, 55.0, 0.1, 9.75, 0.2, 0.02, 0.01, 0.01, base.plusSeconds(6)); // Stage 3: Stillness after confirmation window -> CONFIRMED_FALL
            activeScenario.set("CONFIRMED_FALL_HOLD");
            return;
        }

        if ("POTENTIAL_FALL".equals(scenario)) {
            fallDetectionService.resetTracker(defaultDeviceId, DataSourceType.SIMULATION);
            Instant base = Instant.now().minusSeconds(1);
            ingestSim(30.2, 54.0, 0.3, 0.3, 2.1, 0.4, 0.3, 0.2, base);
            ingestSim(30.2, 54.0, 13.5, 15.0, 11.5, 2.2, 1.9, 1.4, Instant.now());
            activeScenario.set("POTENTIAL_FALL_HOLD");
            return;
        }

        if ("UNUSUAL_INACTIVITY".equals(scenario)) {
            fallDetectionService.resetTracker(defaultDeviceId, DataSourceType.SIMULATION);
            RiskThresholdEntity t = thresholdConfigService.getThresholds();
            Instant past = Instant.now().minusSeconds(t.getInactivityWarningSeconds() + 2L);
            ingestSim(29.5, 52.0, 0.05, 0.05, 9.81, 0.01, 0.01, 0.01, past);
            ingestSim(29.5, 52.0, 0.04, 0.06, 9.80, 0.01, 0.01, 0.01, Instant.now());
            activeScenario.set("INACTIVITY_HOLD");
            return;
        }

        if ("CUSTOM".equals(scenario)) {
            ingestSim(req.getTemperature(), req.getHumidity(),
                    req.getAccelerationX(), req.getAccelerationY(), req.getAccelerationZ(),
                    req.getGyroscopeX(), req.getGyroscopeY(), req.getGyroscopeZ(),
                    Instant.now());
            return;
        }

        // Immediate tick for NORMAL, HEAT_WARNING, HIGH_HEAT_RISK, MISSING_INVALID_DATA
        emitScenarioTick();
    }

    @Scheduled(fixedDelay = 2000)
    public void scheduledSimulationTick() {
        if (operatingMode.get() == OperatingMode.SIMULATION && simulationRunning.get() && !simulatedDisconnected.get()) {
            emitScenarioTick();
        }
    }

    private void emitScenarioTick() {
        ThreadLocalRandom rnd = ThreadLocalRandom.current();
        String scenario = activeScenario.get();
        switch (scenario) {
            case "HEAT_WARNING" -> ingestSim(
                    34.5 + rnd.nextDouble(-0.4, 0.6),
                    68.0 + rnd.nextDouble(-2.0, 2.0),
                    rnd.nextDouble(-0.3, 0.3), rnd.nextDouble(-0.3, 0.3), 9.8 + rnd.nextDouble(-0.2, 0.2),
                    rnd.nextDouble(-0.1, 0.1), rnd.nextDouble(-0.1, 0.1), rnd.nextDouble(-0.1, 0.1),
                    Instant.now());
            case "HIGH_HEAT_RISK" -> ingestSim(
                    40.5 + rnd.nextDouble(-0.3, 0.8),
                    78.0 + rnd.nextDouble(-2.0, 3.0),
                    rnd.nextDouble(-0.4, 0.4), rnd.nextDouble(-0.4, 0.4), 9.75 + rnd.nextDouble(-0.2, 0.2),
                    rnd.nextDouble(-0.15, 0.15), rnd.nextDouble(-0.15, 0.15), rnd.nextDouble(-0.15, 0.15),
                    Instant.now());
            case "MISSING_INVALID_DATA" -> ingestSim(
                    null, -5.0,
                    null, null, null,
                    0.01, 0.01, 0.01,
                    Instant.now());
            case "CONFIRMED_FALL_HOLD", "INACTIVITY_HOLD" -> ingestSim(
                    30.5, 55.0,
                    0.05, 9.78, 0.08,
                    0.01, 0.01, 0.01,
                    Instant.now());
            case "POTENTIAL_FALL_HOLD" -> {
                // Keep showing normal slight movement after a few seconds or hold once
                ingestSim(30.2, 54.0, 0.1, 9.76, 0.1, 0.02, 0.02, 0.01, Instant.now());
            }
            default -> ingestSim(
                    28.5 + rnd.nextDouble(-0.5, 0.5),
                    52.0 + rnd.nextDouble(-2.0, 2.0),
                    rnd.nextDouble(-0.5, 0.5), rnd.nextDouble(-0.5, 0.5), 9.81 + rnd.nextDouble(-0.3, 0.3),
                    rnd.nextDouble(-0.2, 0.2), rnd.nextDouble(-0.2, 0.2), rnd.nextDouble(-0.2, 0.2),
                    Instant.now());
        }
    }

    private void ingestSim(
            Double temp, Double hum,
            Double ax, Double ay, Double az,
            Double gx, Double gy, Double gz,
            Instant ts) {
        SensorReadingRequest req = new SensorReadingRequest();
        req.setDeviceId(defaultDeviceId);
        req.setTemperature(temp);
        req.setHumidity(hum);
        req.setAccelerationX(ax);
        req.setAccelerationY(ay);
        req.setAccelerationZ(az);
        req.setGyroscopeX(gx);
        req.setGyroscopeY(gy);
        req.setGyroscopeZ(gz);
        req.setTimestamp(ts);
        ingestionService.ingestReading(req, DataSourceType.SIMULATION);
    }
}
