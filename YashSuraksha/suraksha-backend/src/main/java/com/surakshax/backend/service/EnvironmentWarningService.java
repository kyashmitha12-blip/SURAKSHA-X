package com.surakshax.backend.service;

import com.surakshax.backend.model.entity.RiskThresholdEntity;
import com.surakshax.backend.model.entity.SensorReadingEntity;
import com.surakshax.backend.model.enums.DataSourceType;
import org.springframework.stereotype.Service;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Prototype temperature/humidity hysteresis:
 * - 2 consecutive valid readings at/above the warning limit start a warning
 * - 3 consecutive valid readings at/below the clear limit clear it
 * - values in the hysteresis band keep the existing state
 * - invalid readings never count
 * Telemetry duplicates sharing the same envSampleId are counted once.
 */
@Service
public class EnvironmentWarningService {

    static final int WARN_CONFIRM_READINGS = 2;
    static final int CLEAR_CONFIRM_READINGS = 3;

    private final Map<String, DeviceEnvState> states = new ConcurrentHashMap<>();

    public EnvironmentEvaluation evaluate(
            String deviceId,
            DataSourceType dataSource,
            SensorReadingEntity reading,
            RiskThresholdEntity thresholds) {

        String key = deviceId + "::" + dataSource.name();
        DeviceEnvState state = states.computeIfAbsent(key, k -> new DeviceEnvState());

        Long sampleId = reading.getEnvSampleId();
        if (sampleId != null && sampleId.equals(state.lastSampleId)) {
            return new EnvironmentEvaluation(state.temp.warning, state.humidity.warning);
        }
        if (sampleId != null) {
            state.lastSampleId = sampleId;
        }

        updateMetric(state.temp, reading.getTemperature(),
                thresholds.getTempWarningC(), thresholds.getTempClearC());
        updateMetric(state.humidity, reading.getHumidity(),
                thresholds.getHumidityHighWarning(), thresholds.getHumidityHighClear());

        return new EnvironmentEvaluation(state.temp.warning, state.humidity.warning);
    }

    public void reset(String deviceId, DataSourceType dataSource) {
        states.remove(deviceId + "::" + dataSource.name());
    }

    private void updateMetric(MetricState metric, Double value, double warningLimit, double clearLimit) {
        if (value == null || Double.isNaN(value) || Double.isInfinite(value)) {
            return;
        }
        if (value >= warningLimit) {
            if (metric.highCount < WARN_CONFIRM_READINGS) {
                metric.highCount++;
            }
            metric.clearCount = 0;
            if (metric.highCount >= WARN_CONFIRM_READINGS) {
                metric.warning = true;
            }
        } else if (value <= clearLimit) {
            if (metric.clearCount < CLEAR_CONFIRM_READINGS) {
                metric.clearCount++;
            }
            metric.highCount = 0;
            if (metric.clearCount >= CLEAR_CONFIRM_READINGS) {
                metric.warning = false;
            }
        } else {
            // Hysteresis band: keep the current warning state.
            metric.highCount = 0;
            metric.clearCount = 0;
        }
    }

    private static class DeviceEnvState {
        private final MetricState temp = new MetricState();
        private final MetricState humidity = new MetricState();
        private Long lastSampleId;
    }

    private static class MetricState {
        private boolean warning;
        private int highCount;
        private int clearCount;
    }

    public record EnvironmentEvaluation(boolean temperatureWarning, boolean humidityWarning) {
        public boolean anyWarning() {
            return temperatureWarning || humidityWarning;
        }
    }
}
