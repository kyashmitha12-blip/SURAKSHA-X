-- SURAKSHA-X MySQL 8 Database Schema
-- Normalized schema with indexes for real-time telemetry, risk assessments, alerts, and device diagnostics.

CREATE DATABASE IF NOT EXISTS suraksha_x
  CHARACTER SET utf8mb4
  COLLATE utf8mb4_unicode_ci;

USE suraksha_x;

CREATE TABLE IF NOT EXISTS devices (
    device_id VARCHAR(64) NOT NULL PRIMARY KEY,
    connection_status VARCHAR(32) NOT NULL DEFAULT 'DISCONNECTED',
    operating_mode VARCHAR(32) NOT NULL DEFAULT 'HARDWARE_USB',
    last_communication_at DATETIME(3) NULL,
    dht22_status VARCHAR(32) NOT NULL DEFAULT 'UNKNOWN',
    mpu_status VARCHAR(32) NOT NULL DEFAULT 'UNKNOWN',
    mpu_model VARCHAR(32) NOT NULL DEFAULT 'UNKNOWN',
    oled_status VARCHAR(32) NOT NULL DEFAULT 'UNKNOWN',
    buzzer_status VARCHAR(32) NOT NULL DEFAULT 'UNKNOWN',
    buzzer_muted BOOLEAN NULL,
    firmware_version VARCHAR(32) NULL,
    updated_at DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3) ON UPDATE CURRENT_TIMESTAMP(3)
);

CREATE TABLE IF NOT EXISTS sensor_readings (
    id BIGINT NOT NULL AUTO_INCREMENT PRIMARY KEY,
    device_id VARCHAR(64) NOT NULL,
    temperature DOUBLE NULL,
    humidity DOUBLE NULL,
    heat_index DOUBLE NULL,
    acceleration_x DOUBLE NULL,
    acceleration_y DOUBLE NULL,
    acceleration_z DOUBLE NULL,
    acceleration_magnitude DOUBLE NULL,
    gyroscope_x DOUBLE NULL,
    gyroscope_y DOUBLE NULL,
    gyroscope_z DOUBLE NULL,
    gyroscope_magnitude DOUBLE NULL,
    impact_detected BOOLEAN NOT NULL DEFAULT FALSE,
    reading_valid BOOLEAN NOT NULL DEFAULT TRUE,
    validation_note VARCHAR(255) NULL,
    fall_state VARCHAR(32) NULL,
    fall_incident_id VARCHAR(64) NULL,
    env_sample_id BIGINT NULL,
    buzzer_muted BOOLEAN NULL,
    data_source VARCHAR(16) NOT NULL DEFAULT 'HARDWARE',
    recorded_at DATETIME(3) NOT NULL,
    created_at DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
    INDEX idx_readings_device_source_time (device_id, data_source, recorded_at DESC),
    INDEX idx_readings_source_time (data_source, recorded_at DESC),
    CONSTRAINT fk_readings_device FOREIGN KEY (device_id) REFERENCES devices(device_id)
        ON UPDATE CASCADE ON DELETE RESTRICT
);

CREATE TABLE IF NOT EXISTS risk_assessments (
    id BIGINT NOT NULL AUTO_INCREMENT PRIMARY KEY,
    device_id VARCHAR(64) NOT NULL,
    reading_id BIGINT NULL,
    environmental_risk VARCHAR(32) NOT NULL,
    movement_risk VARCHAR(32) NOT NULL,
    movement_state VARCHAR(32) NOT NULL,
    overall_risk VARCHAR(32) NOT NULL,
    overall_status VARCHAR(64) NOT NULL,
    recommended_action VARCHAR(512) NOT NULL,
    assessment_engine VARCHAR(32) NOT NULL DEFAULT 'RULE_BASED',
    heat_metric_note VARCHAR(255) NULL,
    data_source VARCHAR(16) NOT NULL DEFAULT 'HARDWARE',
    assessed_at DATETIME(3) NOT NULL,
    INDEX idx_risk_device_source_time (device_id, data_source, assessed_at DESC),
    CONSTRAINT fk_risk_device FOREIGN KEY (device_id) REFERENCES devices(device_id)
        ON UPDATE CASCADE ON DELETE RESTRICT,
    CONSTRAINT fk_risk_reading FOREIGN KEY (reading_id) REFERENCES sensor_readings(id)
        ON UPDATE CASCADE ON DELETE SET NULL
);

CREATE TABLE IF NOT EXISTS alerts (
    id BIGINT NOT NULL AUTO_INCREMENT PRIMARY KEY,
    device_id VARCHAR(64) NOT NULL,
    alert_category VARCHAR(48) NOT NULL,
    risk_level VARCHAR(32) NOT NULL,
    event_description VARCHAR(512) NOT NULL,
    temperature_at_detection DOUBLE NULL,
    humidity_at_detection DOUBLE NULL,
    acceleration_magnitude DOUBLE NULL,
    movement_state VARCHAR(32) NULL,
    alert_source VARCHAR(32) NOT NULL,
    data_source VARCHAR(16) NOT NULL DEFAULT 'HARDWARE',
    acknowledged BOOLEAN NOT NULL DEFAULT FALSE,
    acknowledged_by VARCHAR(64) NULL,
    acknowledged_at DATETIME(3) NULL,
    notification_status VARCHAR(32) NOT NULL DEFAULT 'NOT_CONFIGURED',
    incident_id VARCHAR(64) NULL,
    created_at DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
    INDEX idx_alerts_source_created (data_source, created_at DESC),
    INDEX idx_alerts_ack_created (acknowledged, created_at DESC),
    INDEX idx_alerts_device_cat_created (device_id, alert_category, data_source, created_at DESC),
    INDEX idx_alerts_device_incident (device_id, incident_id),
    CONSTRAINT fk_alerts_device FOREIGN KEY (device_id) REFERENCES devices(device_id)
        ON UPDATE CASCADE ON DELETE RESTRICT
);

CREATE TABLE IF NOT EXISTS risk_thresholds (
    id BIGINT NOT NULL AUTO_INCREMENT PRIMARY KEY,
    config_key VARCHAR(64) NOT NULL UNIQUE,
    temp_warning_c DOUBLE NOT NULL DEFAULT 35.0,
    temp_clear_c DOUBLE NOT NULL DEFAULT 34.0,
    humidity_high_warning DOUBLE NOT NULL DEFAULT 80.0,
    humidity_high_clear DOUBLE NOT NULL DEFAULT 77.0,
    -- Legacy columns retained for upgrades; the application ignores them.
    temp_critical_c DOUBLE NOT NULL DEFAULT 0.0,
    heat_index_warning_c DOUBLE NOT NULL DEFAULT 0.0,
    heat_index_critical_c DOUBLE NOT NULL DEFAULT 0.0,
    humidity_low_warning DOUBLE NOT NULL DEFAULT 0.0,
    humidity_high_critical DOUBLE NOT NULL DEFAULT 0.0,
    free_fall_accel_threshold DOUBLE NOT NULL,
    impact_accel_threshold DOUBLE NOT NULL,
    gyro_rotation_threshold DOUBLE NOT NULL,
    inactivity_accel_delta_threshold DOUBLE NOT NULL,
    fall_confirmation_seconds INT NOT NULL,
    inactivity_warning_seconds INT NOT NULL,
    sensor_timeout_seconds INT NOT NULL,
    alert_cooldown_seconds INT NOT NULL,
    buzzer_enabled BOOLEAN NOT NULL DEFAULT TRUE,
    updated_at DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3) ON UPDATE CURRENT_TIMESTAMP(3)
);

CREATE TABLE IF NOT EXISTS notification_logs (
    id BIGINT NOT NULL AUTO_INCREMENT PRIMARY KEY,
    alert_id BIGINT NOT NULL,
    device_id VARCHAR(64) NOT NULL,
    provider VARCHAR(32) NOT NULL,
    recipient VARCHAR(128) NULL,
    status VARCHAR(32) NOT NULL,
    payload_summary VARCHAR(512) NOT NULL,
    error_message VARCHAR(512) NULL,
    created_at DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
    INDEX idx_notif_alert (alert_id),
    CONSTRAINT fk_notif_alert FOREIGN KEY (alert_id) REFERENCES alerts(id)
        ON UPDATE CASCADE ON DELETE CASCADE
);
