package com.surakshax.backend.service;

import com.surakshax.backend.model.entity.RiskThresholdEntity;
import com.surakshax.backend.repository.RiskThresholdRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class ThresholdConfigService {

    private static final String DEFAULT_KEY = "DEFAULT";
    private final RiskThresholdRepository thresholdRepository;

    public ThresholdConfigService(RiskThresholdRepository thresholdRepository) {
        this.thresholdRepository = thresholdRepository;
    }

    @Transactional
    public RiskThresholdEntity getThresholds() {
        return thresholdRepository.findByConfigKey(DEFAULT_KEY)
                .orElseGet(() -> thresholdRepository.save(new RiskThresholdEntity()));
    }

    @Transactional
    public RiskThresholdEntity updateThresholds(RiskThresholdEntity updated) {
        RiskThresholdEntity existing = getThresholds();
        if (updated.getTempWarningC() > 0) existing.setTempWarningC(updated.getTempWarningC());
        if (updated.getTempClearC() > 0) existing.setTempClearC(updated.getTempClearC());
        if (updated.getHumidityHighWarning() > 0) existing.setHumidityHighWarning(updated.getHumidityHighWarning());
        if (updated.getHumidityHighClear() > 0) existing.setHumidityHighClear(updated.getHumidityHighClear());
        if (updated.getFreeFallAccelThreshold() > 0) existing.setFreeFallAccelThreshold(updated.getFreeFallAccelThreshold());
        if (updated.getImpactAccelThreshold() > 0) existing.setImpactAccelThreshold(updated.getImpactAccelThreshold());
        if (updated.getGyroRotationThreshold() > 0) existing.setGyroRotationThreshold(updated.getGyroRotationThreshold());
        if (updated.getInactivityAccelDeltaThreshold() > 0) existing.setInactivityAccelDeltaThreshold(updated.getInactivityAccelDeltaThreshold());
        if (updated.getFallConfirmationSeconds() > 0) existing.setFallConfirmationSeconds(updated.getFallConfirmationSeconds());
        if (updated.getInactivityWarningSeconds() > 0) existing.setInactivityWarningSeconds(updated.getInactivityWarningSeconds());
        if (updated.getSensorTimeoutSeconds() > 0) existing.setSensorTimeoutSeconds(updated.getSensorTimeoutSeconds());
        if (updated.getAlertCooldownSeconds() >= 0) existing.setAlertCooldownSeconds(updated.getAlertCooldownSeconds());
        if (existing.getTempClearC() >= existing.getTempWarningC()) {
            existing.setTempClearC(existing.getTempWarningC() - 1.0);
        }
        if (existing.getHumidityHighClear() >= existing.getHumidityHighWarning()) {
            existing.setHumidityHighClear(existing.getHumidityHighWarning() - 3.0);
        }
        existing.setBuzzerEnabled(updated.isBuzzerEnabled());
        return thresholdRepository.save(existing);
    }
}
