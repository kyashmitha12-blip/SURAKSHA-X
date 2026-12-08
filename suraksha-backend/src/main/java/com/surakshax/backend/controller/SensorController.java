package com.surakshax.backend.controller;

import com.surakshax.backend.model.dto.DashboardSnapshotResponse;
import com.surakshax.backend.model.dto.SensorReadingRequest;
import com.surakshax.backend.model.enums.DataSourceType;
import com.surakshax.backend.service.DashboardQueryService;
import com.surakshax.backend.service.SensorIngestionService;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/v1/sensors")
public class SensorController {

    private final SensorIngestionService ingestionService;
    private final DashboardQueryService queryService;

    public SensorController(SensorIngestionService ingestionService, DashboardQueryService queryService) {
        this.ingestionService = ingestionService;
        this.queryService = queryService;
    }

    @PostMapping("/readings")
    public ResponseEntity<Map<String, Object>> ingestHardwareReading(@Valid @RequestBody SensorReadingRequest request) {
        SensorIngestionService.IngestionResult result = ingestionService.ingestReading(request, DataSourceType.HARDWARE);
        if (result.duplicateIgnored()) {
            return ResponseEntity.ok(Map.of(
                    "status", "DUPLICATE_IGNORED",
                    "deviceId", request.getDeviceId()
            ));
        }
        return ResponseEntity.status(HttpStatus.CREATED).body(Map.of(
                "status", "ACCEPTED",
                "readingId", result.reading().getId(),
                "overallStatus", result.assessmentOutput().assessment().getOverallStatus().name(),
                "overallRisk", result.assessmentOutput().assessment().getOverallRisk().name(),
                "movementState", result.assessmentOutput().assessment().getMovementState().name()
        ));
    }

    @GetMapping("/latest")
    public ResponseEntity<DashboardSnapshotResponse.SensorReadingDto> getLatestReading(
            @RequestParam(required = false) String deviceId) {
        DashboardSnapshotResponse snapshot = queryService.getSnapshot(deviceId);
        if (snapshot.getLatestReading() == null) {
            return ResponseEntity.noContent().build();
        }
        return ResponseEntity.ok(snapshot.getLatestReading());
    }

    @GetMapping("/history")
    public ResponseEntity<List<DashboardSnapshotResponse.SensorReadingDto>> getHistory(
            @RequestParam(required = false) String deviceId,
            @RequestParam(defaultValue = "60") int limit) {
        return ResponseEntity.ok(queryService.getHistory(deviceId, limit));
    }
}
