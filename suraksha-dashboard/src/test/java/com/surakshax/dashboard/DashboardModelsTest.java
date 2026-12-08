package com.surakshax.dashboard;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.datatype.jsr310.JavaTimeModule;
import com.surakshax.dashboard.model.DashboardModels.Snapshot;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class DashboardModelsTest {

    @Test
    void deserializesSnapshotPayload() throws Exception {
        String json = """
                {
                  "operatingMode": "HARDWARE",
                  "dataSource": "HARDWARE",
                  "latestRisk": {
                    "overallStatus": "SAFE",
                    "overallStatusLabel": "SAFE - NORMAL CONDITIONS",
                    "environmentalRisk": "NORMAL",
                    "movementRisk": "NORMAL"
                  }
                }
                """;
        ObjectMapper mapper = new ObjectMapper().registerModule(new JavaTimeModule());
        Snapshot snap = mapper.readValue(json, Snapshot.class);
        assertEquals("HARDWARE", snap.operatingMode);
        assertEquals("SAFE", snap.latestRisk.overallStatus);
    }
}
