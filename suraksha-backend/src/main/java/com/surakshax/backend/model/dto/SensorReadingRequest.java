package com.surakshax.backend.model.dto;

import jakarta.validation.constraints.NotBlank;
import java.time.Instant;

public class SensorReadingRequest {

    @NotBlank(message = "deviceId is required")
    private String deviceId = "SURAKSHA-X-001";

    private Double temperature;
    private Double humidity;

    private Double accelerationX;
    private Double accelerationY;
    private Double accelerationZ;

    private Double gyroscopeX;
    private Double gyroscopeY;
    private Double gyroscopeZ;

    private Instant timestamp;
    private Long uptimeMs;
    private Double accelerationMagnitude;
    private Boolean impactDetected;
    private String environmentStatus;
    private String movementStatus;
    private String overallStatus;

    // Firmware-owned fall state machine (authoritative for hardware readings)
    private String fallState;
    private String fallIncidentId;
    private Long envSampleId;
    private Boolean buzzerMuted;

    // Hardware diagnostic fields from ESP32
    private Boolean dht22Ok;
    private Boolean mpuOk;
    private String mpuModel;
    private Boolean oledOk;
    private Boolean buzzerOk;
    private String firmwareVersion;

    public String getDeviceId() { return deviceId; }
    public void setDeviceId(String deviceId) { this.deviceId = deviceId; }

    public Double getTemperature() { return temperature; }
    public void setTemperature(Double temperature) { this.temperature = temperature; }

    public Double getHumidity() { return humidity; }
    public void setHumidity(Double humidity) { this.humidity = humidity; }

    public Double getAccelerationX() { return accelerationX; }
    public void setAccelerationX(Double accelerationX) { this.accelerationX = accelerationX; }

    public Double getAccelerationY() { return accelerationY; }
    public void setAccelerationY(Double accelerationY) { this.accelerationY = accelerationY; }

    public Double getAccelerationZ() { return accelerationZ; }
    public void setAccelerationZ(Double accelerationZ) { this.accelerationZ = accelerationZ; }

    public Double getGyroscopeX() { return gyroscopeX; }
    public void setGyroscopeX(Double gyroscopeX) { this.gyroscopeX = gyroscopeX; }

    public Double getGyroscopeY() { return gyroscopeY; }
    public void setGyroscopeY(Double gyroscopeY) { this.gyroscopeY = gyroscopeY; }

    public Double getGyroscopeZ() { return gyroscopeZ; }
    public void setGyroscopeZ(Double gyroscopeZ) { this.gyroscopeZ = gyroscopeZ; }

    public Instant getTimestamp() { return timestamp; }
    public void setTimestamp(Instant timestamp) { this.timestamp = timestamp; }

    public Long getUptimeMs() { return uptimeMs; }
    public void setUptimeMs(Long uptimeMs) { this.uptimeMs = uptimeMs; }

    public Double getAccelerationMagnitude() { return accelerationMagnitude; }
    public void setAccelerationMagnitude(Double accelerationMagnitude) { this.accelerationMagnitude = accelerationMagnitude; }

    public Boolean getImpactDetected() { return impactDetected; }
    public void setImpactDetected(Boolean impactDetected) { this.impactDetected = impactDetected; }

    public String getEnvironmentStatus() { return environmentStatus; }
    public void setEnvironmentStatus(String environmentStatus) { this.environmentStatus = environmentStatus; }

    public String getMovementStatus() { return movementStatus; }
    public void setMovementStatus(String movementStatus) { this.movementStatus = movementStatus; }

    public String getOverallStatus() { return overallStatus; }
    public void setOverallStatus(String overallStatus) { this.overallStatus = overallStatus; }

    public String getFallState() { return fallState; }
    public void setFallState(String fallState) { this.fallState = fallState; }

    public String getFallIncidentId() { return fallIncidentId; }
    public void setFallIncidentId(String fallIncidentId) { this.fallIncidentId = fallIncidentId; }

    public Long getEnvSampleId() { return envSampleId; }
    public void setEnvSampleId(Long envSampleId) { this.envSampleId = envSampleId; }

    public Boolean getBuzzerMuted() { return buzzerMuted; }
    public void setBuzzerMuted(Boolean buzzerMuted) { this.buzzerMuted = buzzerMuted; }

    public Boolean getDht22Ok() { return dht22Ok; }
    public void setDht22Ok(Boolean dht22Ok) { this.dht22Ok = dht22Ok; }

    public Boolean getMpuOk() { return mpuOk; }
    public void setMpuOk(Boolean mpuOk) { this.mpuOk = mpuOk; }

    public String getMpuModel() { return mpuModel; }
    public void setMpuModel(String mpuModel) { this.mpuModel = mpuModel; }

    public Boolean getOledOk() { return oledOk; }
    public void setOledOk(Boolean oledOk) { this.oledOk = oledOk; }

    public Boolean getBuzzerOk() { return buzzerOk; }
    public void setBuzzerOk(Boolean buzzerOk) { this.buzzerOk = buzzerOk; }

    public String getFirmwareVersion() { return firmwareVersion; }
    public void setFirmwareVersion(String firmwareVersion) { this.firmwareVersion = firmwareVersion; }
}
