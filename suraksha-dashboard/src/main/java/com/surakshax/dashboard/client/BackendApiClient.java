package com.surakshax.dashboard.client;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.datatype.jsr310.JavaTimeModule;
import com.surakshax.dashboard.model.DashboardModels.*;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.Base64;
import java.util.List;
import java.util.Map;

public class BackendApiClient {

    private final String baseUrl;
    private final String authorizationHeader;
    private final HttpClient httpClient;
    private final ObjectMapper mapper;

    public BackendApiClient(String baseUrl) {
        this.baseUrl = baseUrl.endsWith("/") ? baseUrl.substring(0, baseUrl.length() - 1) : baseUrl;
        this.authorizationHeader = buildAuthorizationHeader(
                System.getenv("SURAKSHA_DASHBOARD_USER"),
                System.getenv("SURAKSHA_DASHBOARD_PASSWORD"));
        this.httpClient = HttpClient.newBuilder()
                .connectTimeout(Duration.ofSeconds(3))
                .build();
        this.mapper = new ObjectMapper();
        this.mapper.registerModule(new JavaTimeModule());
    }

    private static String buildAuthorizationHeader(String username, String password) {
        if (username == null || username.isBlank() || password == null || password.isEmpty()) {
            return null;
        }
        String credentials = username.trim() + ":" + password;
        return "Basic " + Base64.getEncoder()
                .encodeToString(credentials.getBytes(StandardCharsets.UTF_8));
    }

    public Snapshot fetchSnapshot() throws Exception {
        String body = get("/api/v1/safety/snapshot");
        return mapper.readValue(body, Snapshot.class);
    }

    public List<SensorReading> fetchHistory(int limit) throws Exception {
        String body = get("/api/v1/sensors/history?limit=" + limit);
        return mapper.readValue(body, new TypeReference<>() {});
    }

    public List<RiskAssessment> fetchRiskHistory(int limit) throws Exception {
        String body = get("/api/v1/safety/risk-history?limit=" + limit);
        return mapper.readValue(body, new TypeReference<>() {});
    }

    public List<AlertRecord> fetchAlerts(int limit) throws Exception {
        String body = get("/api/v1/safety/alerts?limit=" + limit);
        return mapper.readValue(body, new TypeReference<>() {});
    }

    public void acknowledgeAlert(long alertId, String operator) throws Exception {
        postJson("/api/v1/safety/alerts/" + alertId + "/acknowledge", Map.of("acknowledgedBy", operator));
    }

    public ThresholdConfig fetchThresholds() throws Exception {
        String body = get("/api/v1/safety/thresholds");
        return mapper.readValue(body, ThresholdConfig.class);
    }

    public ThresholdConfig updateThresholds(ThresholdConfig config) throws Exception {
        String resp = sendJson("PUT", "/api/v1/safety/thresholds", config);
        return mapper.readValue(resp, ThresholdConfig.class);
    }

    public void setOperatingMode(String mode) throws Exception {
        postJson("/api/v1/simulation/mode?mode=" + mode, Map.of());
    }

    public void triggerSimulationScenario(String scenario) throws Exception {
        postJson("/api/v1/simulation/scenario", Map.of("scenario", scenario));
    }

    public List<SerialPortInfo> fetchSerialPorts() throws Exception {
        String body = get("/api/v1/serial/ports");
        return mapper.readValue(body, new TypeReference<>() {});
    }

    public SerialStatus connectSerial(String portName, int baudRate) throws Exception {
        String q = "?baudRate=" + baudRate + (portName != null && !portName.isBlank() ? "&portName=" + portName : "");
        String body = postJson("/api/v1/serial/connect" + q, Map.of());
        return mapper.readValue(body, SerialStatus.class);
    }

    public SerialStatus disconnectSerial() throws Exception {
        String body = postJson("/api/v1/serial/disconnect", Map.of());
        return mapper.readValue(body, SerialStatus.class);
    }

    public SerialStatus reconnectSerial() throws Exception {
        String body = postJson("/api/v1/serial/reconnect", Map.of());
        return mapper.readValue(body, SerialStatus.class);
    }

    public NotificationStatus fetchLatestNotification() throws Exception {
        String body = get("/api/v1/notifications/latest");
        return body == null || body.isBlank() ? null : mapper.readValue(body, NotificationStatus.class);
    }

    public BuzzerCommand sendBuzzerCommand(String action) throws Exception {
        String body = postJson("/api/v1/device/buzzer", Map.of("action", action));
        return mapper.readValue(body, BuzzerCommand.class);
    }

    public BuzzerCommand fetchBuzzerStatus() throws Exception {
        String body = get("/api/v1/device/buzzer/status");
        return body == null || body.isBlank() || "null".equals(body.trim())
                ? null : mapper.readValue(body, BuzzerCommand.class);
    }

    private String get(String path) throws Exception {
        HttpRequest.Builder builder = HttpRequest.newBuilder()
                .uri(URI.create(baseUrl + path))
                .timeout(Duration.ofSeconds(4))
                .GET();
        if (authorizationHeader != null) {
            builder.header("Authorization", authorizationHeader);
        }
        HttpResponse<String> resp = httpClient.send(builder.build(), HttpResponse.BodyHandlers.ofString());
        if (resp.statusCode() < 200 || resp.statusCode() >= 300) {
            throw new RuntimeException("HTTP " + resp.statusCode() + ": " + resp.body());
        }
        return resp.body();
    }

    private String postJson(String path, Object payload) throws Exception {
        return sendJson("POST", path, payload);
    }

    private String sendJson(String method, String path, Object payload) throws Exception {
        String json = mapper.writeValueAsString(payload);
        HttpRequest.Builder builder = HttpRequest.newBuilder()
                .uri(URI.create(baseUrl + path))
                .timeout(Duration.ofSeconds(4))
                .header("Content-Type", "application/json")
                .method(method, HttpRequest.BodyPublishers.ofString(json));
        if (authorizationHeader != null) {
            builder.header("Authorization", authorizationHeader);
        }
        HttpResponse<String> resp = httpClient.send(builder.build(), HttpResponse.BodyHandlers.ofString());
        if (resp.statusCode() < 200 || resp.statusCode() >= 300) {
            throw new RuntimeException("HTTP " + resp.statusCode() + ": " + resp.body());
        }
        return resp.body();
    }
}
