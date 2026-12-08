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

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest(properties = {
        "suraksha.device.token=test-device-token-0123456789abcdef",
        "suraksha.cors.allowed-origins=https://kyashmitha12-blip.github.io"
})
@AutoConfigureMockMvc
class SurakshaApiIntegrationTest {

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
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.status").value("ACCEPTED"))
                .andExpect(jsonPath("$.overallStatus").value("SAFE"));

        // Duplicate timestamp must be ignored
        mockMvc.perform(post("/api/v1/sensors/readings")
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
    void simulationModeRemainsIsolatedFromHardware() throws Exception {
        SimulationScenarioRequest simReq = new SimulationScenarioRequest();
        simReq.setScenario("HIGH_HEAT_RISK");

        mockMvc.perform(post("/api/v1/simulation/scenario")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(simReq)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.operatingMode").value("SIMULATION"));

        mockMvc.perform(get("/api/v1/safety/snapshot"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.dataSource").value("SIMULATION"))
                .andExpect(jsonPath("$.latestRisk.environmentalRisk").value("WARNING"));

        // Switch back to HARDWARE_USB (and verify HARDWARE_WIFI & serial ports endpoint)
        mockMvc.perform(post("/api/v1/simulation/mode?mode=HARDWARE_USB"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.operatingMode").value("HARDWARE_USB"));

        mockMvc.perform(post("/api/v1/simulation/mode?mode=HARDWARE_WIFI"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.operatingMode").value("HARDWARE_WIFI"));

        mockMvc.perform(post("/api/v1/simulation/mode?mode=HARDWARE_USB"))
                .andExpect(status().isOk());

        mockMvc.perform(get("/api/v1/serial/ports"))
                .andExpect(status().isOk());
    }
}
