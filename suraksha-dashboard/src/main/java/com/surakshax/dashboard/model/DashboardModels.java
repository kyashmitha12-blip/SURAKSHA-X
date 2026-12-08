package com.surakshax.dashboard.model;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import java.time.Instant;
import java.util.List;

public class DashboardModels {

    @JsonIgnoreProperties(ignoreUnknown = true)
    public static class Snapshot {
        public String operatingMode;
        public String dataSource;
        public String modeBanner;
        public DeviceStatus device;
        public SensorReading latestReading;
        public RiskAssessment latestRisk;
        public SystemHealth systemHealth;
        public EdgeAiMetadata edgeAiMetadata;
        public SerialStatus serialStatus;
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    public static class SerialPortInfo {
        public String systemPortName;
        public String descriptivePortName;
        public String portDescription;
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    public static class SerialStatus {
        public String state;
        public String stateLabel;
        public String portName;
        public int baudRate;
        public String lastMessage;
        public Instant lastMessageAt;
        public String lastError;
        public boolean autoReconnect;
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    public static class DeviceStatus {
        public String deviceId;
        public String connectionStatus;
        public Instant lastCommunicationAt;
        public String dht22Status;
        public String mpuStatus;
        public String mpuModel;
        public String oledStatus;
        public String buzzerStatus;
        public Boolean buzzerMuted;
        public String firmwareVersion;
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    public static class SensorReading {
        public Long id;
        public String deviceId;
        public Double temperature;
        public Double humidity;
        public Double heatIndex;
        public Double accelerationX;
        public Double accelerationY;
        public Double accelerationZ;
        public Double accelerationMagnitude;
        public Double gyroscopeX;
        public Double gyroscopeY;
        public Double gyroscopeZ;
        public Double gyroscopeMagnitude;
        public Boolean impactDetected;
        public boolean readingValid;
        public String validationNote;
        public String dataSource;
        public Instant recordedAt;
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    public static class RiskAssessment {
        public String environmentalRisk;
        public String movementRisk;
        public String movementState;
        public String overallRisk;
        public String overallStatus;
        public String overallStatusLabel;
        public String recommendedAction;
        public String assessmentEngine;
        public String heatMetricNote;
        public boolean potentialFallPendingConfirmation;
        public Instant assessedAt;
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    public static class SystemHealth {
        public boolean backendConnected;
        public boolean databaseConnected;
        public boolean esp32Connected;
        public long totalReadings;
        public long totalAlerts;
        public long unacknowledgedAlerts;
        public Instant serverTime;
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    public static class EdgeAiMetadata {
        public boolean modelLoaded;
        public String currentEngine;
        public String targetPlatform;
        public String statusDescription;
        public List<String> plannedInputFeatures;
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    public static class AlertRecord {
        public Long id;
        public String deviceId;
        public String alertCategory;
        public String riskLevel;
        public String eventDescription;
        public Double temperatureAtDetection;
        public Double humidityAtDetection;
        public Double accelerationMagnitude;
        public String movementState;
        public String alertSource;
        public String dataSource;
        public boolean acknowledged;
        public String acknowledgedBy;
        public String notificationStatus;
        public Instant createdAt;
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    public static class ThresholdConfig {
        public double tempWarningC;
        public double tempClearC;
        public double humidityHighWarning;
        public double humidityHighClear;
        public double freeFallAccelThreshold;
        public double impactAccelThreshold;
        public double gyroRotationThreshold;
        public double inactivityAccelDeltaThreshold;
        public int fallConfirmationSeconds;
        public int inactivityWarningSeconds;
        public int sensorTimeoutSeconds;
        public int alertCooldownSeconds;
        public boolean buzzerEnabled;
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    public static class NotificationStatus {
        public Long id;
        public Long alertId;
        public String deviceId;
        public String provider;
        public String recipientMasked;
        public String status;
        public String payloadSummary;
        public String errorMessage;
        public Instant createdAt;
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    public static class BuzzerCommand {
        public long commandId;
        public String deviceId;
        public String action;
        public String status;
        public String transport;
        public String message;
        public Instant createdAt;
        public Instant updatedAt;
    }
}
