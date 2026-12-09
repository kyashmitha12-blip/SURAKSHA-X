package com.surakshax.backend;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.surakshax.backend.model.dto.SensorReadingRequest;
import com.surakshax.backend.repository.AlertRepository;
import com.surakshax.backend.repository.NotificationLogRepository;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;

import java.time.Instant;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.httpBasic;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest(properties = {
        "suraksha.notify.provider=TWILIO",
        "suraksha.notify.dry-run=true",
        "suraksha.notify.recipient=+919498476149",
        "suraksha.notify.twilio.account-sid=ACtest",
        "suraksha.notify.twilio.auth-token=test-token",
        "suraksha.notify.twilio.from-number=+10000000001"
})
@AutoConfigureMockMvc
class FallIncidentNotificationTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private AlertRepository alertRepository;

    @Autowired
    private NotificationLogRepository notificationLogRepository;

    private SensorReadingRequest latchedFall(String deviceId, Instant timestamp) {
        SensorReadingRequest req = new SensorReadingRequest();
        req.setDeviceId(deviceId);
        req.setTemperature(30.5);
        req.setHumidity(55.0);
        req.setAccelerationX(0.1);
        req.setAccelerationY(9.75);
        req.setAccelerationZ(0.2);
        req.setGyroscopeX(0.01);
        req.setGyroscopeY(0.01);
        req.setGyroscopeZ(0.01);
        req.setAccelerationMagnitude(9.81);
        req.setFallState("ALERT_LATCHED");
        req.setFallIncidentId("FALL-TEST-INCIDENT-1");
        req.setBuzzerMuted(false);
        req.setMpuModel("MPU-6500");
        req.setDht22Ok(true);
        req.setMpuOk(true);
        req.setOledOk(true);
        req.setBuzzerOk(true);
        req.setFirmwareVersion("3.0.0-test");
        req.setTimestamp(timestamp);
        return req;
    }

    @Test
    void oneDryRunNotificationPerLatchedIncident() throws Exception {
        String deviceId = "SURAKSHA-X-SMS-TEST";
        Instant base = Instant.parse("2026-12-04T10:00:00Z");

        for (int i = 0; i < 3; i++) {
            mockMvc.perform(post("/api/v1/sensors/readings")
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(objectMapper.writeValueAsString(
                                    latchedFall(deviceId, base.plusSeconds(i)))))
                    .andExpect(status().isCreated());
        }

        assertEquals(1L, alertRepository.count());
        assertEquals(1L, notificationLogRepository.count());
        assertEquals("DRY_RUN", notificationLogRepository.findTopByOrderByCreatedAtDesc()
                .orElseThrow().getStatus().name());

        mockMvc.perform(get("/api/v1/notifications/latest")
                        .with(httpBasic("test-dashboard", "test-dashboard-password-0123456789")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("DRY_RUN"))
                .andExpect(jsonPath("$.provider").value("TWILIO"))
                .andExpect(jsonPath("$.recipientMasked").value("****6149"));
    }
}
