package com.surakshax.backend.serial;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.surakshax.backend.model.dto.SensorReadingRequest;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

import java.time.Instant;
import java.util.Optional;

/**
 * Parses complete newline-terminated JSON lines from ESP32 USB Serial.
 * Matches the unified SURAKSHA-X firmware JSON schema and rejects incomplete/corrupted lines.
 */
@Component
public class SensorDataParser {

    private static final Logger log = LoggerFactory.getLogger(SensorDataParser.class);
    private final ObjectMapper objectMapper;

    public SensorDataParser(ObjectMapper objectMapper) {
        this.objectMapper = objectMapper;
    }

    public Optional<SensorReadingRequest> parseLine(String rawLine) {
        if (rawLine == null) {
            return Optional.empty();
        }
        String trimmed = rawLine.trim();
        if (!trimmed.startsWith("{") || !trimmed.endsWith("}")) {
            return Optional.empty();
        }

        try {
            JsonNode root = objectMapper.readTree(trimmed);
            if (!root.isObject() || !root.has("deviceId")) {
                return Optional.empty();
            }

            SensorReadingRequest req = new SensorReadingRequest();
            String deviceId = textOrNull(root, "deviceId");
            req.setDeviceId(deviceId != null && !deviceId.isBlank() ? deviceId : "SURAKSHA-X-ESP32");

            req.setUptimeMs(longOrNull(root, "uptimeMs"));
            req.setTemperature(doubleOrNull(root, "temperature"));
            req.setHumidity(doubleOrNull(root, "humidity"));
            req.setAccelerationX(doubleOrNull(root, "accelerationX"));
            req.setAccelerationY(doubleOrNull(root, "accelerationY"));
            req.setAccelerationZ(doubleOrNull(root, "accelerationZ"));
            req.setGyroscopeX(doubleOrNull(root, "gyroscopeX"));
            req.setGyroscopeY(doubleOrNull(root, "gyroscopeY"));
            req.setGyroscopeZ(doubleOrNull(root, "gyroscopeZ"));
            req.setAccelerationMagnitude(doubleOrNull(root, "accelerationMagnitude"));
            req.setImpactDetected(boolOrNull(root, "impactDetected"));
            req.setEnvironmentStatus(textOrNull(root, "environmentStatus"));
            req.setMovementStatus(textOrNull(root, "movementStatus"));
            req.setOverallStatus(textOrNull(root, "overallStatus"));
            req.setFallState(textOrNull(root, "fallState"));
            req.setFallIncidentId(textOrNull(root, "fallIncidentId"));
            req.setEnvSampleId(longOrNull(root, "envSampleId"));
            req.setBuzzerMuted(boolOrNull(root, "buzzerMuted"));

            req.setDht22Ok(boolOrNull(root, "dhtConnected"));
            req.setMpuOk(boolOrNull(root, "mpuConnected"));
            req.setOledOk(boolOrNull(root, "oledConnected"));
            req.setBuzzerOk(boolOrNull(root, "buzzerConnected"));
            req.setMpuModel(textOrNull(root, "mpuModel"));
            req.setFirmwareVersion(textOrNull(root, "firmwareVersion"));
            req.setTimestamp(Instant.now());

            return Optional.of(req);
        } catch (Exception ex) {
            log.warn("Failed to parse serial JSON line: {} ({})", trimmed, ex.getMessage());
            return Optional.empty();
        }
    }

    private String textOrNull(JsonNode root, String field) {
        JsonNode node = root.get(field);
        return (node != null && !node.isNull() && node.isTextual()) ? node.asText() : null;
    }

    private Double doubleOrNull(JsonNode root, String field) {
        JsonNode node = root.get(field);
        if (node == null || node.isNull() || !node.isNumber()) {
            return null;
        }
        double v = node.asDouble();
        return (Double.isNaN(v) || Double.isInfinite(v)) ? null : v;
    }

    private Long longOrNull(JsonNode root, String field) {
        JsonNode node = root.get(field);
        return (node != null && !node.isNull() && node.isNumber()) ? node.asLong() : null;
    }

    private Boolean boolOrNull(JsonNode root, String field) {
        JsonNode node = root.get(field);
        return (node != null && node.isBoolean()) ? node.asBoolean() : null;
    }
}
