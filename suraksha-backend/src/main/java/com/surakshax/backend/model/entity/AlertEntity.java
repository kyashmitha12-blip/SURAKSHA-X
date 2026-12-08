package com.surakshax.backend.model.entity;

import com.surakshax.backend.model.enums.*;
import jakarta.persistence.*;
import java.time.Instant;

@Entity
@Table(name = "alerts", indexes = {
        @Index(name = "idx_alerts_source_created", columnList = "data_source, created_at"),
        @Index(name = "idx_alerts_ack_created", columnList = "acknowledged, created_at"),
        @Index(name = "idx_alerts_device_cat_created", columnList = "device_id, alert_category, data_source, created_at")
})
public class AlertEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "device_id", length = 64, nullable = false)
    private String deviceId;

    @Enumerated(EnumType.STRING)
    @Column(name = "alert_category", length = 48, nullable = false)
    private AlertCategory alertCategory;

    @Enumerated(EnumType.STRING)
    @Column(name = "risk_level", length = 32, nullable = false)
    private RiskLevel riskLevel;

    @Column(name = "event_description", length = 512, nullable = false)
    private String eventDescription;

    @Column(name = "temperature_at_detection")
    private Double temperatureAtDetection;

    @Column(name = "humidity_at_detection")
    private Double humidityAtDetection;

    @Column(name = "acceleration_magnitude")
    private Double accelerationMagnitude;

    @Enumerated(EnumType.STRING)
    @Column(name = "movement_state", length = 32)
    private MovementState movementState;

    @Column(name = "alert_source", length = 32, nullable = false)
    private String alertSource;

    @Column(name = "incident_id", length = 64)
    private String incidentId;

    @Enumerated(EnumType.STRING)
    @Column(name = "data_source", length = 16, nullable = false)
    private DataSourceType dataSource = DataSourceType.HARDWARE;

    @Column(name = "acknowledged", nullable = false)
    private boolean acknowledged = false;

    @Column(name = "acknowledged_by", length = 64)
    private String acknowledgedBy;

    @Column(name = "acknowledged_at")
    private Instant acknowledgedAt;

    @Enumerated(EnumType.STRING)
    @Column(name = "notification_status", length = 32, nullable = false)
    private NotificationStatus notificationStatus = NotificationStatus.NOT_CONFIGURED;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt = Instant.now();

    public Long getId() { return id; }
    public void setId(Long id) { this.id = id; }

    public String getDeviceId() { return deviceId; }
    public void setDeviceId(String deviceId) { this.deviceId = deviceId; }

    public AlertCategory getAlertCategory() { return alertCategory; }
    public void setAlertCategory(AlertCategory alertCategory) { this.alertCategory = alertCategory; }

    public RiskLevel getRiskLevel() { return riskLevel; }
    public void setRiskLevel(RiskLevel riskLevel) { this.riskLevel = riskLevel; }

    public String getEventDescription() { return eventDescription; }
    public void setEventDescription(String eventDescription) { this.eventDescription = eventDescription; }

    public Double getTemperatureAtDetection() { return temperatureAtDetection; }
    public void setTemperatureAtDetection(Double temperatureAtDetection) { this.temperatureAtDetection = temperatureAtDetection; }

    public Double getHumidityAtDetection() { return humidityAtDetection; }
    public void setHumidityAtDetection(Double humidityAtDetection) { this.humidityAtDetection = humidityAtDetection; }

    public Double getAccelerationMagnitude() { return accelerationMagnitude; }
    public void setAccelerationMagnitude(Double accelerationMagnitude) { this.accelerationMagnitude = accelerationMagnitude; }

    public MovementState getMovementState() { return movementState; }
    public void setMovementState(MovementState movementState) { this.movementState = movementState; }

    public String getAlertSource() { return alertSource; }
    public void setAlertSource(String alertSource) { this.alertSource = alertSource; }

    public String getIncidentId() { return incidentId; }
    public void setIncidentId(String incidentId) { this.incidentId = incidentId; }

    public DataSourceType getDataSource() { return dataSource; }
    public void setDataSource(DataSourceType dataSource) { this.dataSource = dataSource; }

    public boolean isAcknowledged() { return acknowledged; }
    public void setAcknowledged(boolean acknowledged) { this.acknowledged = acknowledged; }

    public String getAcknowledgedBy() { return acknowledgedBy; }
    public void setAcknowledgedBy(String acknowledgedBy) { this.acknowledgedBy = acknowledgedBy; }

    public Instant getAcknowledgedAt() { return acknowledgedAt; }
    public void setAcknowledgedAt(Instant acknowledgedAt) { this.acknowledgedAt = acknowledgedAt; }

    public NotificationStatus getNotificationStatus() { return notificationStatus; }
    public void setNotificationStatus(NotificationStatus notificationStatus) { this.notificationStatus = notificationStatus; }

    public Instant getCreatedAt() { return createdAt; }
    public void setCreatedAt(Instant createdAt) { this.createdAt = createdAt; }
}
