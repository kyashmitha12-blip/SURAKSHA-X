package com.surakshax.backend.controller;

import com.surakshax.backend.model.dto.SensorReadingRequest;
import com.surakshax.backend.model.enums.DataSourceType;
import com.surakshax.backend.service.SensorIngestionService;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.Map;

@RestController
@RequestMapping("/api/v1/device")
public class DeviceTelemetryController {

    private final SensorIngestionService ingestionService;

    public DeviceTelemetryController(SensorIngestionService ingestionService) {
        this.ingestionService = ingestionService;
    }

    @PostMapping("/telemetry")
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
}
