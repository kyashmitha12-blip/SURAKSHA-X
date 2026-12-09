package com.surakshax.backend.service;

import com.surakshax.backend.model.entity.RiskThresholdEntity;
import com.surakshax.backend.repository.RiskThresholdRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

/**
 * Replaces the legacy 33/39 C and 75/90 %RH defaults in an existing database row
 * with the approved prototype values. User-customized non-legacy values are kept.
 */
@Component
public class ThresholdDefaultsMigration implements ApplicationRunner {

    private static final Logger log = LoggerFactory.getLogger(ThresholdDefaultsMigration.class);

    private final RiskThresholdRepository thresholdRepository;

    public ThresholdDefaultsMigration(RiskThresholdRepository thresholdRepository) {
        this.thresholdRepository = thresholdRepository;
    }

    @Override
    @Transactional
    public void run(ApplicationArguments args) {
        RiskThresholdEntity t = thresholdRepository.findByConfigKey("DEFAULT").orElse(null);
        if (t == null) {
            return;
        }

        boolean changed = false;
        if (t.getTempWarningC() == 33.0 && t.getTempCriticalC() == 39.0) {
            t.setTempWarningC(35.0);
            changed = true;
        }
        if (t.getTempClearC() <= 0) {
            t.setTempClearC(34.0);
            changed = true;
        }
        if (t.getHumidityHighWarning() == 75.0 && t.getHumidityHighCritical() == 90.0) {
            t.setHumidityHighWarning(80.0);
            changed = true;
        }
        if (t.getHumidityHighClear() <= 0) {
            t.setHumidityHighClear(77.0);
            changed = true;
        }
        // Legacy 10 s watchdog is shorter than the ESP32's TLS POST cadence.
        if (t.getSensorTimeoutSeconds() == 10) {
            t.setSensorTimeoutSeconds(30);
            changed = true;
        }

        // These legacy metrics are no longer used for alerting; keep them neutral.
        if (t.getTempCriticalC() != 0.0) {
            t.setTempCriticalC(0.0);
            changed = true;
        }
        if (t.getHumidityHighCritical() != 0.0) {
            t.setHumidityHighCritical(0.0);
            changed = true;
        }
        if (t.getHumidityLowWarning() != 0.0) {
            t.setHumidityLowWarning(0.0);
            changed = true;
        }
        if (t.getHeatIndexWarningC() != 0.0) {
            t.setHeatIndexWarningC(0.0);
            changed = true;
        }
        if (t.getHeatIndexCriticalC() != 0.0) {
            t.setHeatIndexCriticalC(0.0);
            changed = true;
        }

        if (changed) {
            thresholdRepository.save(t);
            log.info("Applied prototype threshold defaults: temp {} / clear {} C, RH {} / clear {} %",
                    t.getTempWarningC(), t.getTempClearC(), t.getHumidityHighWarning(), t.getHumidityHighClear());
        }
    }
}
