package com.surakshax.backend.model.entity;

import com.surakshax.backend.model.enums.ComponentStatus;
import com.surakshax.backend.model.enums.OperatingMode;
import jakarta.persistence.*;
import java.time.Instant;

@Entity
@Table(name = "devices")
public class DeviceEntity {

    @Id
    @Column(name = "device_id", length = 64, nullable = false)
    private String deviceId;

    @Column(name = "connection_status", length = 32, nullable = false)
    private String connectionStatus = "DISCONNECTED";

    @Enumerated(EnumType.STRING)
    @Column(name = "operating_mode", length = 32, nullable = false)
    private OperatingMode operatingMode = OperatingMode.HARDWARE_USB;

    @Column(name = "last_communication_at")
    private Instant lastCommunicationAt;

    @Enumerated(EnumType.STRING)
    @Column(name = "dht22_status", length = 32, nullable = false)
    private ComponentStatus dht22Status = ComponentStatus.UNKNOWN;

    @Enumerated(EnumType.STRING)
    @Column(name = "mpu_status", length = 32, nullable = false)
    private ComponentStatus mpuStatus = ComponentStatus.UNKNOWN;

    @Column(name = "mpu_model", length = 32, nullable = false)
    private String mpuModel = "UNKNOWN";

    @Enumerated(EnumType.STRING)
    @Column(name = "oled_status", length = 32, nullable = false)
    private ComponentStatus oledStatus = ComponentStatus.UNKNOWN;

    @Enumerated(EnumType.STRING)
    @Column(name = "buzzer_status", length = 32, nullable = false)
    private ComponentStatus buzzerStatus = ComponentStatus.UNKNOWN;

    @Column(name = "firmware_version", length = 32)
    private String firmwareVersion;

    @Column(name = "buzzer_muted")
    private Boolean buzzerMuted;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt = Instant.now();

    @PrePersist
    @PreUpdate
    public void onUpdate() {
        this.updatedAt = Instant.now();
    }

    public String getDeviceId() { return deviceId; }
    public void setDeviceId(String deviceId) { this.deviceId = deviceId; }

    public String getConnectionStatus() { return connectionStatus; }
    public void setConnectionStatus(String connectionStatus) { this.connectionStatus = connectionStatus; }

    public OperatingMode getOperatingMode() { return operatingMode; }
    public void setOperatingMode(OperatingMode operatingMode) { this.operatingMode = operatingMode; }

    public Instant getLastCommunicationAt() { return lastCommunicationAt; }
    public void setLastCommunicationAt(Instant lastCommunicationAt) { this.lastCommunicationAt = lastCommunicationAt; }

    public ComponentStatus getDht22Status() { return dht22Status; }
    public void setDht22Status(ComponentStatus dht22Status) { this.dht22Status = dht22Status; }

    public ComponentStatus getMpuStatus() { return mpuStatus; }
    public void setMpuStatus(ComponentStatus mpuStatus) { this.mpuStatus = mpuStatus; }

    public String getMpuModel() { return mpuModel; }
    public void setMpuModel(String mpuModel) { this.mpuModel = mpuModel; }

    public ComponentStatus getOledStatus() { return oledStatus; }
    public void setOledStatus(ComponentStatus oledStatus) { this.oledStatus = oledStatus; }

    public ComponentStatus getBuzzerStatus() { return buzzerStatus; }
    public void setBuzzerStatus(ComponentStatus buzzerStatus) { this.buzzerStatus = buzzerStatus; }

    public String getFirmwareVersion() { return firmwareVersion; }
    public void setFirmwareVersion(String firmwareVersion) { this.firmwareVersion = firmwareVersion; }

    public Boolean getBuzzerMuted() { return buzzerMuted; }
    public void setBuzzerMuted(Boolean buzzerMuted) { this.buzzerMuted = buzzerMuted; }

    public Instant getUpdatedAt() { return updatedAt; }
    public void setUpdatedAt(Instant updatedAt) { this.updatedAt = updatedAt; }
}
