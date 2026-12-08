package com.surakshax.backend;

import com.surakshax.backend.model.entity.RiskThresholdEntity;
import com.surakshax.backend.model.entity.SensorReadingEntity;
import com.surakshax.backend.model.enums.DataSourceType;
import com.surakshax.backend.service.EnvironmentWarningService;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class EnvironmentWarningServiceTest {

    private final EnvironmentWarningService service = new EnvironmentWarningService();
    private final RiskThresholdEntity thresholds = new RiskThresholdEntity();
    private long sampleId = 0;

    private EnvironmentWarningService.EnvironmentEvaluation evaluate(Double temp, Double humidity) {
        SensorReadingEntity reading = new SensorReadingEntity();
        reading.setTemperature(temp);
        reading.setHumidity(humidity);
        reading.setEnvSampleId(++sampleId);
        return service.evaluate("SURAKSHA-X-TEST", DataSourceType.HARDWARE, reading, thresholds);
    }

    private EnvironmentWarningService.EnvironmentEvaluation evaluateWithSample(
            Double temp, Double humidity, Long envSampleId) {
        SensorReadingEntity reading = new SensorReadingEntity();
        reading.setTemperature(temp);
        reading.setHumidity(humidity);
        reading.setEnvSampleId(envSampleId);
        return service.evaluate("SURAKSHA-X-TEST", DataSourceType.HARDWARE, reading, thresholds);
    }

    @Test
    void warningStartsOnlyAfterTwoConsecutiveValidHighReadings() {
        assertFalse(evaluate(35.4, 70.0).temperatureWarning());
        assertTrue(evaluate(35.1, 70.0).temperatureWarning());
    }

    @Test
    void warningClearsOnlyAfterThreeConsecutiveValidLowReadings() {
        evaluate(36.0, 70.0);
        assertTrue(evaluate(36.0, 70.0).temperatureWarning());

        assertTrue(evaluate(33.9, 70.0).temperatureWarning());
        assertTrue(evaluate(33.9, 70.0).temperatureWarning());
        assertFalse(evaluate(33.9, 70.0).temperatureWarning());
    }

    @Test
    void invalidReadingsDoNotCountTowardWarningOrClear() {
        assertFalse(evaluate(null, null).temperatureWarning());
        assertFalse(evaluate(Double.NaN, Double.NaN).temperatureWarning());
        // Only one valid high reading so far, so no warning yet.
        assertFalse(evaluate(36.0, Double.NaN).temperatureWarning());
        assertTrue(evaluate(36.0, Double.NaN).temperatureWarning());

        // Invalid values must not count toward the three clear readings.
        assertTrue(evaluate(33.0, null).temperatureWarning());
        assertTrue(evaluate(null, null).temperatureWarning());
        assertTrue(evaluate(33.0, null).temperatureWarning());
        assertFalse(evaluate(33.0, null).temperatureWarning());
    }

    @Test
    void hysteresisBandKeepsExistingWarningState() {
        evaluate(36.0, 70.0);
        assertTrue(evaluate(36.0, 70.0).temperatureWarning());

        // 34.5°C is between clear (34.0) and warn (35.0); the state must hold.
        assertTrue(evaluate(34.5, 70.0).temperatureWarning());
        assertTrue(evaluate(34.5, 70.0).temperatureWarning());
        assertTrue(evaluate(34.5, 70.0).temperatureWarning());
    }

    @Test
    void humidityUsesSameTwoUpThreeDownRule() {
        assertFalse(evaluate(30.0, 80.4).humidityWarning());
        assertTrue(evaluate(30.0, 80.1).humidityWarning());
        assertTrue(evaluate(30.0, 76.5).humidityWarning());
        assertTrue(evaluate(30.0, 76.5).humidityWarning());
        assertFalse(evaluate(30.0, 76.5).humidityWarning());
    }

    @Test
    void duplicateEnvSampleIdIsCountedOnce() {
        assertFalse(evaluateWithSample(36.0, 70.0, 42L).temperatureWarning());
        assertFalse(evaluateWithSample(36.0, 70.0, 42L).temperatureWarning());
        assertTrue(evaluateWithSample(36.0, 70.0, 43L).temperatureWarning());
    }

    @Test
    void resetForgetsConfirmedState() {
        evaluate(36.0, 70.0);
        assertTrue(evaluate(36.0, 70.0).temperatureWarning());
        service.reset("SURAKSHA-X-TEST", DataSourceType.HARDWARE);
        assertFalse(evaluate(36.0, 70.0).temperatureWarning());
    }
}
