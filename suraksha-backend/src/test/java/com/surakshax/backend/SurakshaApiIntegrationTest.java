package com.surakshax.backend;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.surakshax.backend.model.dto.SensorReadingRequest;
import com.surakshax.backend.model.dto.SimulationScenarioRequest;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;

import java.time.Instant;

import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.httpBasic;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest(properties = {
        "suraksha.device.token=test-device-token-0123456789abcdef",
        "suraksha.cors.allowed-origins=https://kyashmitha12-blip.github.io"
})
@AutoConfigureMockMvc
class SurakshaApiIntegrationTest {

    private static final String DASHBOARD_USER = "test-dashboard";
    private static final String DASHBOARD_PASSWORD = "test-dashboard-password-0123456789";
    private static final String DEVICE_TOKEN = "test-device-token-0123456789abcdef";

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Test
    void corsAllowsOnlyTheGitHubPagesOrigin() throws Exception {
        mockMvc.perform(options("/api/v1/safety/snapshot")
                        .header("Origin", "https://kyashmitha12-blip.github.io")
                        .header("Access-Control-Request-Method", "GET"))
                .andExpect(status().isOk())
                .andExpect(header().string("Access-Control-Allow-Origin", "https://kyashmitha12-blip.github.io"));

        mockMvc.perform(options("/api/v1/safety/snapshot")
                        .header("Origin", "https://kyashmitha12-blip.github.io")
                        .header("Access-Control-Request-Method", "GET")
                        .header("Access-Control-Request-Headers", "authorization"))
                .andExpect(status().isOk())
                .andExpect(header().string("Access-Control-Allow-Origin", "https://kyashmitha12-blip.github.io"));

        mockMvc.perform(options("/api/v1/safety/snapshot")
                        .header("Origin", "https://evil.example")
                        .header("Access-Control-Request-Method", "GET"))
                .andExpect(status().isForbidden());
    }

    @Test
    void hardwareIngestionSnapshotHistoryAndDuplicatePrevention() throws Exception {
        SensorReadingRequest req = new SensorReadingRequest();
        req.setDeviceId("SURAKSHA-X-001");
        req.setTemperature(31.0);
        req.setHumidity(55.0);
        req.setAccelerationX(0.1);
        req.setAccelerationY(0.2);
        req.setAccelerationZ(9.8);
        req.setGyroscopeX(0.01);
        req.setGyroscopeY(0.02);
        req.setGyroscopeZ(0.01);
        req.setTimestamp(Instant.parse("2026-12-04T09:00:00Z"));
        req.setMpuModel("MPU6050");
        req.setDht22Ok(true);
        req.setMpuOk(true);

        String json = objectMapper.writeValueAsString(req);

        mockMvc.perform(post("/api/v1/sensors/readings")
                        .header("X-Device-Token", DEVICE_TOKEN)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.status").value("ACCEPTED"))
                .andExpect(jsonPath("$.overallStatus").value("SAFE"));

        // Duplicate timestamp must be ignored
        mockMvc.perform(post("/api/v1/sensors/readings")
                        .header("X-Device-Token", DEVICE_TOKEN)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("DUPLICATE_IGNORED"));

        mockMvc.perform(get("/api/v1/safety/snapshot"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.operatingMode").value("HARDWARE_WIFI"))
                .andExpect(jsonPath("$.modeBanner").value("HARDWARE WIFI / CLOUD MODE (LIVE TELEMETRY)"))
                .andExpect(jsonPath("$.latestRisk.overallStatus").value("SAFE"))
                .andExpect(jsonPath("$.edgeAiMetadata.modelLoaded").value(false))
                .andExpect(jsonPath("$.serialStatus.state").exists());

        mockMvc.perform(get("/api/v1/sensors/history?limit=10"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].temperature").value(31.0));
    }

    @Test
    void missingSensorDataIsClassifiedAsSensorErrorNotHumanEmergency() throws Exception {
        SensorReadingRequest invalid = new SensorReadingRequest();
        invalid.setDeviceId("SURAKSHA-X-002");
        invalid.setTemperature(null);
        invalid.setHumidity(null);
        invalid.setAccelerationX(0.1);
        invalid.setAccelerationY(0.1);
        invalid.setAccelerationZ(9.8);
        invalid.setGyroscopeX(0.01);
        invalid.setGyroscopeY(0.01);
        invalid.setGyroscopeZ(0.01);
        invalid.setTimestamp(Instant.parse("2026-12-04T09:05:00Z"));

        mockMvc.perform(post("/api/v1/sensors/readings")
                        .header("X-Device-Token", DEVICE_TOKEN)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(invalid)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.overallStatus").value("SENSOR_ERROR"));
    }

    @Test
    void deviceTelemetryAndCommandsRequireDeviceToken() throws Exception {
        SensorReadingRequest req = new SensorReadingRequest();
        req.setDeviceId("SURAKSHA-X-CLOUD");
        req.setTemperature(30.0);
        req.setHumidity(50.0);
        req.setAccelerationX(0.1);
        req.setAccelerationY(0.2);
        req.setAccelerationZ(9.8);
        req.setGyroscopeX(0.01);
        req.setGyroscopeY(0.02);
        req.setGyroscopeZ(0.01);
        req.setTimestamp(Instant.parse("2026-12-04T10:00:00Z"));
        req.setDht22Ok(true);
        req.setMpuOk(true);

        String json = objectMapper.writeValueAsString(req);

        mockMvc.perform(post("/api/v1/device/telemetry")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json))
                .andExpect(status().isUnauthorized());

        mockMvc.perform(post("/api/v1/device/telemetry")
                        .header("X-Device-Token", "wrong-token")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json))
                .andExpect(status().isUnauthorized());

        mockMvc.perform(post("/api/v1/device/telemetry")
                        .header("X-Device-Token", "test-device-token-0123456789abcdef")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.status").value("ACCEPTED"));

        mockMvc.perform(get("/api/v1/device/commands?deviceId=SURAKSHA-X-CLOUD"))
                .andExpect(status().isUnauthorized());

        mockMvc.perform(get("/api/v1/device/commands?deviceId=SURAKSHA-X-CLOUD")
                        .header("X-Device-Token", "test-device-token-0123456789abcdef"))
                .andExpect(status().isOk());
    }

    @Test
    void publicReadsSucceedWhileActionsAndDeviceTokenRemainProtected() throws Exception {
        // Public read-only dashboard data loads without any login.
        mockMvc.perform(get("/api/v1/safety/snapshot"))
                .andExpect(status().isOk());
        mockMvc.perform(get("/api/v1/safety/alerts"))
                .andExpect(status().isOk());
        mockMvc.perform(get("/api/v1/safety/risk-history"))
                .andExpect(status().isOk());
        mockMvc.perform(get("/api/v1/sensors/latest"))
                .andExpect(status().is2xxSuccessful());
        mockMvc.perform(get("/api/v1/sensors/history"))
                .andExpect(status().isOk());

        // Data-changing and operator actions still require the dashboard login.
        mockMvc.perform(post("/api/v1/safety/alerts/1/acknowledge")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"acknowledgedBy\":\"anonymous\"}"))
                .andExpect(status().isUnauthorized());
        mockMvc.perform(put("/api/v1/safety/thresholds")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{}"))
                .andExpect(status().isUnauthorized());
        mockMvc.perform(post("/api/v1/device/buzzer")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"action\":\"MUTE\",\"deviceId\":\"SURAKSHA-X-BUZZER-AUTH\"}"))
                .andExpect(status().isUnauthorized());
        mockMvc.perform(get("/api/v1/device/buzzer/status?deviceId=SURAKSHA-X-BUZZER-AUTH"))
                .andExpect(status().isUnauthorized());
        mockMvc.perform(post("/api/v1/simulation/mode?mode=HARDWARE_USB"))
                .andExpect(status().isUnauthorized());
        mockMvc.perform(post("/api/v1/serial/connect"))
                .andExpect(status().isUnauthorized());
        mockMvc.perform(get("/api/v1/notifications/latest"))
                .andExpect(status().isUnauthorized());

        // The dashboard login unlocks the actions.
        mockMvc.perform(post("/api/v1/device/buzzer")
                        .with(httpBasic(DASHBOARD_USER, DASHBOARD_PASSWORD))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"action\":\"MUTE\",\"deviceId\":\"SURAKSHA-X-BUZZER-AUTH\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.action").value("MUTE"))
                .andExpect(jsonPath("$.status").value("PENDING"));

        // Dashboard credentials must not replace the device token for ESP32 ingestion.
        String telemetry = """
                {
                  "deviceId": "SURAKSHA-X-AUTH-TEST",
                  "temperature": 30.0,
                  "humidity": 50.0,
                  "accelerationX": 0.1,
                  "accelerationY": 0.2,
                  "accelerationZ": 9.8,
                  "gyroscopeX": 0.01,
                  "gyroscopeY": 0.02,
                  "gyroscopeZ": 0.01,
                  "timestamp": "2026-12-04T11:00:00Z",
                  "dht22Ok": true,
                  "mpuOk": true
                }
                """;
        mockMvc.perform(post("/api/v1/device/telemetry")
                        .with(httpBasic(DASHBOARD_USER, DASHBOARD_PASSWORD))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(telemetry))
                .andExpect(status().isUnauthorized());

        // A wrong password cannot reach a protected action.
        mockMvc.perform(post("/api/v1/device/buzzer")
                        .with(httpBasic(DASHBOARD_USER, "wrong-dashboard-password-0123456789"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"action\":\"MUTE\",\"deviceId\":\"SURAKSHA-X-BUZZER-AUTH\"}"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void simulationModeRemainsIsolatedFromHardware() throws Exception {
        SimulationScenarioRequest simReq = new SimulationScenarioRequest();
        simReq.setScenario("HIGH_HEAT_RISK");

        mockMvc.perform(post("/api/v1/simulation/scenario")
                        .with(httpBasic(DASHBOARD_USER, DASHBOARD_PASSWORD))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(simReq)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.operatingMode").value("SIMULATION"));

        mockMvc.perform(get("/api/v1/safety/snapshot"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.dataSource").value("SIMULATION"))
                .andExpect(jsonPath("$.latestRisk.environmentalRisk").value("WARNING"));

        // Switch back to HARDWARE_USB (and verify HARDWARE_WIFI & serial ports endpoint)
        mockMvc.perform(post("/api/v1/simulation/mode?mode=HARDWARE_USB")
                        .with(httpBasic(DASHBOARD_USER, DASHBOARD_PASSWORD)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.operatingMode").value("HARDWARE_USB"));

        mockMvc.perform(post("/api/v1/simulation/mode?mode=HARDWARE_WIFI")
                        .with(httpBasic(DASHBOARD_USER, DASHBOARD_PASSWORD)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.operatingMode").value("HARDWARE_WIFI"));

        mockMvc.perform(post("/api/v1/simulation/mode?mode=HARDWARE_USB")
                        .with(httpBasic(DASHBOARD_USER, DASHBOARD_PASSWORD)))
                .andExpect(status().isOk());

        mockMvc.perform(get("/api/v1/serial/ports").with(httpBasic(DASHBOARD_USER, DASHBOARD_PASSWORD)))
                .andExpect(status().isOk());
    }
}
