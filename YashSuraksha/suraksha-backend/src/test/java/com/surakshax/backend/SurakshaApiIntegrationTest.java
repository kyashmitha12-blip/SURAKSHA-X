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

@SpringBootTest
@AutoConfigureMockMvc
class SurakshaApiIntegrationTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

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
                .andExpect(jsonPath("$.operatingMode").value("HARDWARE_USB"))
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
