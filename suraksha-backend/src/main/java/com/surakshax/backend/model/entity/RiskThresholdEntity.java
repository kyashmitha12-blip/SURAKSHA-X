package com.surakshax.backend.model.entity;

import com.fasterxml.jackson.annotation.JsonIgnore;
import jakarta.persistence.*;
import org.hibernate.annotations.ColumnDefault;

import java.time.Instant;

/**
 * Configurable risk thresholds.
 * Prototype values only - not certified occupational-safety or medical limits.
 */
@Entity
@Table(name = "risk_thresholds")
public class RiskThresholdEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "config_key", length = 64, nullable = false, unique = true)
    private String configKey = "DEFAULT";

    @Column(name = "temp_warning_c", nullable = false)
    private double tempWarningC = 35.0;

    @Column(name = "temp_clear_c", nullable = false)
    @ColumnDefault("34.0")
    private double tempClearC = 34.0;

    // Legacy columns kept for schema compatibility only; no longer used for alerting.
    @JsonIgnore
    @Column(name = "temp_critical_c", nullable = false)
    private double tempCriticalC = 0.0;

    @JsonIgnore
    @Column(name = "heat_index_warning_c", nullable = false)
    private double heatIndexWarningC = 0.0;

    @JsonIgnore
    @Column(name = "heat_index_critical_c", nullable = false)
    private double heatIndexCriticalC = 0.0;

    @JsonIgnore
    @Column(name = "humidity_low_warning", nullable = false)
    private double humidityLowWarning = 0.0;

    @Column(name = "humidity_high_warning", nullable = false)
    private double humidityHighWarning = 80.0;

    @Column(name = "humidity_high_clear", nullable = false)
    @ColumnDefault("77.0")
    private double humidityHighClear = 77.0;

    @JsonIgnore
    @Column(name = "humidity_high_critical", nullable = false)
    private double humidityHighCritical = 0.0;

    @Column(name = "free_fall_accel_threshold", nullable = false)
    private double freeFallAccelThreshold = 4.5;

    @Column(name = "impact_accel_threshold", nullable = false)
    private double impactAccelThreshold = 22.0;

    @Column(name = "gyro_rotation_threshold", nullable = false)
    private double gyroRotationThreshold = 2.5;

    @Column(name = "inactivity_accel_delta_threshold", nullable = false)
    private double inactivityAccelDeltaThreshold = 0.6;

    @Column(name = "fall_confirmation_seconds", nullable = false)
    private int fallConfirmationSeconds = 4;

    @Column(name = "inactivity_warning_seconds", nullable = false)
    private int inactivityWarningSeconds = 20;

    // HTTPS telemetry on the ESP32 can take 10-15 s per POST (TLS handshake),
    // so a 10 s watchdog flapped a healthy device to DISCONNECTED.
    @Column(name = "sensor_timeout_seconds", nullable = false)
    private int sensorTimeoutSeconds = 30;

    @Column(name = "alert_cooldown_seconds", nullable = false)
    private int alertCooldownSeconds = 30;

    @Column(name = "buzzer_enabled", nullable = false)
    private boolean buzzerEnabled = true;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt = Instant.now();

    @PrePersist
    @PreUpdate
    public void onUpdate() {
        this.updatedAt = Instant.now();
    }

    public Long getId() { return id; }
    public void setId(Long id) { this.id = id; }

    public String getConfigKey() { return configKey; }
    public void setConfigKey(String configKey) { this.configKey = configKey; }

    public double getTempWarningC() { return tempWarningC; }
    public void setTempWarningC(double tempWarningC) { this.tempWarningC = tempWarningC; }

    public double getTempClearC() { return tempClearC; }
    public void setTempClearC(double tempClearC) { this.tempClearC = tempClearC; }

    public double getTempCriticalC() { return tempCriticalC; }
    public void setTempCriticalC(double tempCriticalC) { this.tempCriticalC = tempCriticalC; }

    public double getHeatIndexWarningC() { return heatIndexWarningC; }
    public void setHeatIndexWarningC(double heatIndexWarningC) { this.heatIndexWarningC = heatIndexWarningC; }

    public double getHeatIndexCriticalC() { return heatIndexCriticalC; }
    public void setHeatIndexCriticalC(double heatIndexCriticalC) { this.heatIndexCriticalC = heatIndexCriticalC; }

    public double getHumidityLowWarning() { return humidityLowWarning; }
    public void setHumidityLowWarning(double humidityLowWarning) { this.humidityLowWarning = humidityLowWarning; }

    public double getHumidityHighWarning() { return humidityHighWarning; }
    public void setHumidityHighWarning(double humidityHighWarning) { this.humidityHighWarning = humidityHighWarning; }

    public double getHumidityHighClear() { return humidityHighClear; }
    public void setHumidityHighClear(double humidityHighClear) { this.humidityHighClear = humidityHighClear; }

    public double getHumidityHighCritical() { return humidityHighCritical; }
    public void setHumidityHighCritical(double humidityHighCritical) { this.humidityHighCritical = humidityHighCritical; }

    public double getFreeFallAccelThreshold() { return freeFallAccelThreshold; }
    public void setFreeFallAccelThreshold(double freeFallAccelThreshold) { this.freeFallAccelThreshold = freeFallAccelThreshold; }

    public double getImpactAccelThreshold() { return impactAccelThreshold; }
    public void setImpactAccelThreshold(double impactAccelThreshold) { this.impactAccelThreshold = impactAccelThreshold; }

    public double getGyroRotationThreshold() { return gyroRotationThreshold; }
    public void setGyroRotationThreshold(double gyroRotationThreshold) { this.gyroRotationThreshold = gyroRotationThreshold; }

    public double getInactivityAccelDeltaThreshold() { return inactivityAccelDeltaThreshold; }
    public void setInactivityAccelDeltaThreshold(double inactivityAccelDeltaThreshold) { this.inactivityAccelDeltaThreshold = inactivityAccelDeltaThreshold; }

    public int getFallConfirmationSeconds() { return fallConfirmationSeconds; }
    public void setFallConfirmationSeconds(int fallConfirmationSeconds) { this.fallConfirmationSeconds = fallConfirmationSeconds; }

    public int getInactivityWarningSeconds() { return inactivityWarningSeconds; }
    public void setInactivityWarningSeconds(int inactivityWarningSeconds) { this.inactivityWarningSeconds = inactivityWarningSeconds; }

    public int getSensorTimeoutSeconds() { return sensorTimeoutSeconds; }
    public void setSensorTimeoutSeconds(int sensorTimeoutSeconds) { this.sensorTimeoutSeconds = sensorTimeoutSeconds; }

    public int getAlertCooldownSeconds() { return alertCooldownSeconds; }
    public void setAlertCooldownSeconds(int alertCooldownSeconds) { this.alertCooldownSeconds = alertCooldownSeconds; }

    public boolean isBuzzerEnabled() { return buzzerEnabled; }
    public void setBuzzerEnabled(boolean buzzerEnabled) { this.buzzerEnabled = buzzerEnabled; }

    public Instant getUpdatedAt() { return updatedAt; }
    public void setUpdatedAt(Instant updatedAt) { this.updatedAt = updatedAt; }
}
