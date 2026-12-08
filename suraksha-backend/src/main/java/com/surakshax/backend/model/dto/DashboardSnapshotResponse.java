package com.surakshax.backend.model.dto;

import com.surakshax.backend.model.enums.*;
import com.surakshax.backend.serial.SerialCommunicationService;
import java.time.Instant;
import java.util.List;

public class DashboardSnapshotResponse {

    private OperatingMode operatingMode;
    private DataSourceType dataSource;
    private String modeBanner;
    private DeviceStatusDto device;
    private SensorReadingDto latestReading;
    private RiskAssessmentDto latestRisk;
    private SystemHealthDto systemHealth;
    private EdgeAiMetadataDto edgeAiMetadata;
    private SerialCommunicationService.SerialStatusDto serialStatus;

    public OperatingMode getOperatingMode() { return operatingMode; }
    public void setOperatingMode(OperatingMode operatingMode) { this.operatingMode = operatingMode; }

    public DataSourceType getDataSource() { return dataSource; }
    public void setDataSource(DataSourceType dataSource) { this.dataSource = dataSource; }

    public String getModeBanner() { return modeBanner; }
    public void setModeBanner(String modeBanner) { this.modeBanner = modeBanner; }

    public DeviceStatusDto getDevice() { return device; }
    public void setDevice(DeviceStatusDto device) { this.device = device; }

    public SensorReadingDto getLatestReading() { return latestReading; }
    public void setLatestReading(SensorReadingDto latestReading) { this.latestReading = latestReading; }

    public RiskAssessmentDto getLatestRisk() { return latestRisk; }
    public void setLatestRisk(RiskAssessmentDto latestRisk) { this.latestRisk = latestRisk; }

    public SystemHealthDto getSystemHealth() { return systemHealth; }
    public void setSystemHealth(SystemHealthDto systemHealth) { this.systemHealth = systemHealth; }

    public EdgeAiMetadataDto getEdgeAiMetadata() { return edgeAiMetadata; }
    public void setEdgeAiMetadata(EdgeAiMetadataDto edgeAiMetadata) { this.edgeAiMetadata = edgeAiMetadata; }

    public SerialCommunicationService.SerialStatusDto getSerialStatus() { return serialStatus; }
    public void setSerialStatus(SerialCommunicationService.SerialStatusDto serialStatus) { this.serialStatus = serialStatus; }

    public static class DeviceStatusDto {
        private String deviceId;
        private String connectionStatus;
        private Instant lastCommunicationAt;
        private ComponentStatus dht22Status;
        private ComponentStatus mpuStatus;
        private String mpuModel;
        private ComponentStatus oledStatus;
        private ComponentStatus buzzerStatus;
        private Boolean buzzerMuted;
        private String firmwareVersion;

        public String getDeviceId() { return deviceId; }
        public void setDeviceId(String deviceId) { this.deviceId = deviceId; }
        public String getConnectionStatus() { return connectionStatus; }
        public void setConnectionStatus(String connectionStatus) { this.connectionStatus = connectionStatus; }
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
        public Boolean getBuzzerMuted() { return buzzerMuted; }
        public void setBuzzerMuted(Boolean buzzerMuted) { this.buzzerMuted = buzzerMuted; }
        public String getFirmwareVersion() { return firmwareVersion; }
        public void setFirmwareVersion(String firmwareVersion) { this.firmwareVersion = firmwareVersion; }
    }

    public static class SensorReadingDto {
        private Long id;
        private String deviceId;
        private Double temperature;
        private Double humidity;
        private Double heatIndex;
        private Double accelerationX;
        private Double accelerationY;
        private Double accelerationZ;
        private Double accelerationMagnitude;
        private Double gyroscopeX;
        private Double gyroscopeY;
        private Double gyroscopeZ;
        private Double gyroscopeMagnitude;
        private Boolean impactDetected;
        private boolean readingValid;
        private String validationNote;
        private DataSourceType dataSource;
        private Instant recordedAt;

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
        public DataSourceType getDataSource() { return dataSource; }
        public void setDataSource(DataSourceType dataSource) { this.dataSource = dataSource; }
        public Instant getRecordedAt() { return recordedAt; }
        public void setRecordedAt(Instant recordedAt) { this.recordedAt = recordedAt; }
    }

    public static class RiskAssessmentDto {
        private RiskLevel environmentalRisk;
        private RiskLevel movementRisk;
        private MovementState movementState;
        private RiskLevel overallRisk;
        private OverallStatus overallStatus;
        private String overallStatusLabel;
        private String recommendedAction;
        private String assessmentEngine;
        private String heatMetricNote;
        private boolean potentialFallPendingConfirmation;
        private Instant fallDetectedAt;
        private Instant assessedAt;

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
        public String getOverallStatusLabel() { return overallStatusLabel; }
        public void setOverallStatusLabel(String overallStatusLabel) { this.overallStatusLabel = overallStatusLabel; }
        public String getRecommendedAction() { return recommendedAction; }
        public void setRecommendedAction(String recommendedAction) { this.recommendedAction = recommendedAction; }
        public String getAssessmentEngine() { return assessmentEngine; }
        public void setAssessmentEngine(String assessmentEngine) { this.assessmentEngine = assessmentEngine; }
        public String getHeatMetricNote() { return heatMetricNote; }
        public void setHeatMetricNote(String heatMetricNote) { this.heatMetricNote = heatMetricNote; }
        public boolean isPotentialFallPendingConfirmation() { return potentialFallPendingConfirmation; }
        public void setPotentialFallPendingConfirmation(boolean potentialFallPendingConfirmation) { this.potentialFallPendingConfirmation = potentialFallPendingConfirmation; }
        public Instant getFallDetectedAt() { return fallDetectedAt; }
        public void setFallDetectedAt(Instant fallDetectedAt) { this.fallDetectedAt = fallDetectedAt; }
        public Instant getAssessedAt() { return assessedAt; }
        public void setAssessedAt(Instant assessedAt) { this.assessedAt = assessedAt; }
    }

    public static class SystemHealthDto {
        private boolean backendConnected;
        private boolean databaseConnected;
        private boolean esp32Connected;
        private long totalReadings;
        private long totalAlerts;
        private long unacknowledgedAlerts;
        private Instant serverTime;

        public boolean isBackendConnected() { return backendConnected; }
        public void setBackendConnected(boolean backendConnected) { this.backendConnected = backendConnected; }
        public boolean isDatabaseConnected() { return databaseConnected; }
        public void setDatabaseConnected(boolean databaseConnected) { this.databaseConnected = databaseConnected; }
        public boolean isEsp32Connected() { return esp32Connected; }
        public void setEsp32Connected(boolean esp32Connected) { this.esp32Connected = esp32Connected; }
        public long getTotalReadings() { return totalReadings; }
        public void setTotalReadings(long totalReadings) { this.totalReadings = totalReadings; }
        public long getTotalAlerts() { return totalAlerts; }
        public void setTotalAlerts(long totalAlerts) { this.totalAlerts = totalAlerts; }
        public long getUnacknowledgedAlerts() { return unacknowledgedAlerts; }
        public void setUnacknowledgedAlerts(long unacknowledgedAlerts) { this.unacknowledgedAlerts = unacknowledgedAlerts; }
        public Instant getServerTime() { return serverTime; }
        public void setServerTime(Instant serverTime) { this.serverTime = serverTime; }
    }

    public static class EdgeAiMetadataDto {
        private boolean modelLoaded;
        private String currentEngine;
        private String targetPlatform;
        private String statusDescription;
        private List<String> plannedInputFeatures;

        public boolean isModelLoaded() { return modelLoaded; }
        public void setModelLoaded(boolean modelLoaded) { this.modelLoaded = modelLoaded; }
        public String getCurrentEngine() { return currentEngine; }
        public void setCurrentEngine(String currentEngine) { this.currentEngine = currentEngine; }
        public String getTargetPlatform() { return targetPlatform; }
        public void setTargetPlatform(String targetPlatform) { this.targetPlatform = targetPlatform; }
        public String getStatusDescription() { return statusDescription; }
        public void setStatusDescription(String statusDescription) { this.statusDescription = statusDescription; }
        public List<String> getPlannedInputFeatures() { return plannedInputFeatures; }
        public void setPlannedInputFeatures(List<String> plannedInputFeatures) { this.plannedInputFeatures = plannedInputFeatures; }
    }
}
