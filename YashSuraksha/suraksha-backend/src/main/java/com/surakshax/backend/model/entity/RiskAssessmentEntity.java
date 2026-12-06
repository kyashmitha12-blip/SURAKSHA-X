package com.surakshax.backend.model.entity;

import com.surakshax.backend.model.enums.DataSourceType;
import com.surakshax.backend.model.enums.MovementState;
import com.surakshax.backend.model.enums.OverallStatus;
import com.surakshax.backend.model.enums.RiskLevel;
import jakarta.persistence.*;
import java.time.Instant;

@Entity
@Table(name = "risk_assessments", indexes = {
        @Index(name = "idx_risk_device_source_time", columnList = "device_id, data_source, assessed_at")
})
public class RiskAssessmentEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "device_id", length = 64, nullable = false)
    private String deviceId;

    @Column(name = "reading_id")
    private Long readingId;

    @Enumerated(EnumType.STRING)
    @Column(name = "environmental_risk", length = 32, nullable = false)
    private RiskLevel environmentalRisk;

    @Enumerated(EnumType.STRING)
    @Column(name = "movement_risk", length = 32, nullable = false)
    private RiskLevel movementRisk;

    @Enumerated(EnumType.STRING)
    @Column(name = "movement_state", length = 32, nullable = false)
    private MovementState movementState;

    @Enumerated(EnumType.STRING)
    @Column(name = "overall_risk", length = 32, nullable = false)
    private RiskLevel overallRisk;

    @Enumerated(EnumType.STRING)
    @Column(name = "overall_status", length = 64, nullable = false)
    private OverallStatus overallStatus;

    @Column(name = "recommended_action", length = 512, nullable = false)
    private String recommendedAction;

    @Column(name = "assessment_engine", length = 32, nullable = false)
    private String assessmentEngine = "RULE_BASED";

    @Column(name = "heat_metric_note", length = 255)
    private String heatMetricNote;

    @Enumerated(EnumType.STRING)
    @Column(name = "data_source", length = 16, nullable = false)
    private DataSourceType dataSource = DataSourceType.HARDWARE;

    @Column(name = "assessed_at", nullable = false)
    private Instant assessedAt;

    public Long getId() { return id; }
    public void setId(Long id) { this.id = id; }

    public String getDeviceId() { return deviceId; }
    public void setDeviceId(String deviceId) { this.deviceId = deviceId; }

    public Long getReadingId() { return readingId; }
    public void setReadingId(Long readingId) { this.readingId = readingId; }

    public RiskLevel getEnvironmentalRisk() { return environmentalRisk; }
    public void setEnvironmentalRisk(RiskLevel environmentalRisk) { this.environmentalRisk = environmentalRisk; }

    public RiskLevel getMovementRisk() { return movementRisk; }
    public void setMovementRisk(RiskLevel movementRisk) { this.movementRisk = movementRisk; }

    public MovementState getMovementState() { return movementState; }
    public void setMovementState(MovementState movementState) { this.movementState = movementState; }

    public RiskLevel getOverallRisk() { return overallRisk; }
    public void setOverallRisk(RiskLevel overallRisk) { this.overallRisk = overallRisk; }

    public OverallStatus getOverallStatus() { return overallStatus; }
    public void setOverallStatus(OverallStatus overallStatus) { this.overallStatus = overallStatus; }

    public String getRecommendedAction() { return recommendedAction; }
    public void setRecommendedAction(String recommendedAction) { this.recommendedAction = recommendedAction; }

    public String getAssessmentEngine() { return assessmentEngine; }
    public void setAssessmentEngine(String assessmentEngine) { this.assessmentEngine = assessmentEngine; }

    public String getHeatMetricNote() { return heatMetricNote; }
    public void setHeatMetricNote(String heatMetricNote) { this.heatMetricNote = heatMetricNote; }

    public DataSourceType getDataSource() { return dataSource; }
    public void setDataSource(DataSourceType dataSource) { this.dataSource = dataSource; }

    public Instant getAssessedAt() { return assessedAt; }
    public void setAssessedAt(Instant assessedAt) { this.assessedAt = assessedAt; }
}
