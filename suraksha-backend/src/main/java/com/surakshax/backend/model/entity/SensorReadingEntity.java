package com.surakshax.backend.model.entity;

import com.surakshax.backend.model.enums.DataSourceType;
import jakarta.persistence.*;
import java.time.Instant;

@Entity
@Table(name = "sensor_readings", indexes = {
        @Index(name = "idx_readings_device_source_time", columnList = "device_id, data_source, recorded_at"),
        @Index(name = "idx_readings_source_time", columnList = "data_source, recorded_at")
})
public class SensorReadingEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "device_id", length = 64, nullable = false)
    private String deviceId;

    @Column(name = "temperature")
    private Double temperature;

    @Column(name = "humidity")
    private Double humidity;

    @Column(name = "heat_index")
    private Double heatIndex;

    @Column(name = "acceleration_x")
    private Double accelerationX;

    @Column(name = "acceleration_y")
    private Double accelerationY;

    @Column(name = "acceleration_z")
    private Double accelerationZ;

    @Column(name = "acceleration_magnitude")
    private Double accelerationMagnitude;

    @Column(name = "gyroscope_x")
    private Double gyroscopeX;

    @Column(name = "gyroscope_y")
    private Double gyroscopeY;

    @Column(name = "gyroscope_z")
    private Double gyroscopeZ;

    @Column(name = "gyroscope_magnitude")
    private Double gyroscopeMagnitude;

    @Column(name = "impact_detected")
    private Boolean impactDetected = false;

    @Column(name = "reading_valid", nullable = false)
    private boolean readingValid = true;

    @Column(name = "validation_note", length = 255)
    private String validationNote;

    @Column(name = "fall_state", length = 32)
    private String fallState;

    @Column(name = "fall_incident_id", length = 64)
    private String fallIncidentId;

    @Column(name = "env_sample_id")
    private Long envSampleId;

    @Column(name = "buzzer_muted")
    private Boolean buzzerMuted;

    @Enumerated(EnumType.STRING)
    @Column(name = "data_source", length = 16, nullable = false)
    private DataSourceType dataSource = DataSourceType.HARDWARE;

    @Column(name = "recorded_at", nullable = false)
    private Instant recordedAt;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt = Instant.now();

    public Long getId() { return id; }
    public void setId(Long id) { this.id = id; }

    public String getDeviceId() { return deviceId; }
    public void setDeviceId(String deviceId) { this.deviceId = deviceId; }

    public Double getTemperature() { return temperature; }
    public void setTemperature(Double temperature) { this.temperature = temperature; }

    public Double getHumidity() { return humidity; }
    public void setHumidity(Double humidity) { this.humidity = humidity; }

    public Double getHeatIndex() { return heatIndex; }
    public void setHeatIndex(Double heatIndex) { this.heatIndex = heatIndex; }

    public Double getAccelerationX() { return accelerationX; }
    public void setAccelerationX(Double accelerationX) { this.accelerationX = accelerationX; }

    public Double getAccelerationY() { return accelerationY; }
    public void setAccelerationY(Double accelerationY) { this.accelerationY = accelerationY; }

    public Double getAccelerationZ() { return accelerationZ; }
    public void setAccelerationZ(Double accelerationZ) { this.accelerationZ = accelerationZ; }

    public Double getAccelerationMagnitude() { return accelerationMagnitude; }
    public void setAccelerationMagnitude(Double accelerationMagnitude) { this.accelerationMagnitude = accelerationMagnitude; }

    public Double getGyroscopeX() { return gyroscopeX; }
    public void setGyroscopeX(Double gyroscopeX) { this.gyroscopeX = gyroscopeX; }

    public Double getGyroscopeY() { return gyroscopeY; }
    public void setGyroscopeY(Double gyroscopeY) { this.gyroscopeY = gyroscopeY; }

    public Double getGyroscopeZ() { return gyroscopeZ; }
    public void setGyroscopeZ(Double gyroscopeZ) { this.gyroscopeZ = gyroscopeZ; }

    public Double getGyroscopeMagnitude() { return gyroscopeMagnitude; }
    public void setGyroscopeMagnitude(Double gyroscopeMagnitude) { this.gyroscopeMagnitude = gyroscopeMagnitude; }

    public Boolean getImpactDetected() { return impactDetected; }
    public void setImpactDetected(Boolean impactDetected) { this.impactDetected = impactDetected; }

    public boolean isReadingValid() { return readingValid; }
    public void setReadingValid(boolean readingValid) { this.readingValid = readingValid; }

    public String getValidationNote() { return validationNote; }
    public void setValidationNote(String validationNote) { this.validationNote = validationNote; }

    public String getFallState() { return fallState; }
    public void setFallState(String fallState) { this.fallState = fallState; }

    public String getFallIncidentId() { return fallIncidentId; }
    public void setFallIncidentId(String fallIncidentId) { this.fallIncidentId = fallIncidentId; }

    public Long getEnvSampleId() { return envSampleId; }
    public void setEnvSampleId(Long envSampleId) { this.envSampleId = envSampleId; }

    public Boolean getBuzzerMuted() { return buzzerMuted; }
    public void setBuzzerMuted(Boolean buzzerMuted) { this.buzzerMuted = buzzerMuted; }

    public DataSourceType getDataSource() { return dataSource; }
    public void setDataSource(DataSourceType dataSource) { this.dataSource = dataSource; }

    public Instant getRecordedAt() { return recordedAt; }
    public void setRecordedAt(Instant recordedAt) { this.recordedAt = recordedAt; }

    public Instant getCreatedAt() { return createdAt; }
    public void setCreatedAt(Instant createdAt) { this.createdAt = createdAt; }
}
