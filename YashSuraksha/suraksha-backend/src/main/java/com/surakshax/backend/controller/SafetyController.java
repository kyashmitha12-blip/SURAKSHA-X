package com.surakshax.backend.controller;

import com.surakshax.backend.model.dto.AcknowledgeAlertRequest;
import com.surakshax.backend.model.dto.DashboardSnapshotResponse;
import com.surakshax.backend.model.entity.AlertEntity;
import com.surakshax.backend.model.entity.RiskAssessmentEntity;
import com.surakshax.backend.model.entity.RiskThresholdEntity;
import com.surakshax.backend.model.enums.DataSourceType;
import com.surakshax.backend.model.enums.OperatingMode;
import com.surakshax.backend.service.AlertService;
import com.surakshax.backend.service.DashboardQueryService;
import com.surakshax.backend.service.SimulationService;
import com.surakshax.backend.service.ThresholdConfigService;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/v1/safety")
public class SafetyController {

    private final DashboardQueryService queryService;
    private final AlertService alertService;
    private final ThresholdConfigService thresholdConfigService;
    private final SimulationService simulationService;

    public SafetyController(
            DashboardQueryService queryService,
            AlertService alertService,
            ThresholdConfigService thresholdConfigService,
            SimulationService simulationService) {
        this.queryService = queryService;
        this.alertService = alertService;
        this.thresholdConfigService = thresholdConfigService;
        this.simulationService = simulationService;
    }

    @GetMapping("/snapshot")
    public ResponseEntity<DashboardSnapshotResponse> getSnapshot(@RequestParam(required = false) String deviceId) {
        return ResponseEntity.ok(queryService.getSnapshot(deviceId));
    }

    @GetMapping("/risk-history")
    public ResponseEntity<List<RiskAssessmentEntity>> getRiskHistory(
            @RequestParam(required = false) String deviceId,
            @RequestParam(defaultValue = "60") int limit) {
        return ResponseEntity.ok(queryService.getRiskHistory(deviceId, limit));
    }

    @GetMapping("/alerts")
    public ResponseEntity<List<AlertEntity>> getAlerts(
            @RequestParam(defaultValue = "50") int limit,
            @RequestParam(required = false) DataSourceType dataSource) {
        DataSourceType source = dataSource != null ? dataSource
                : (simulationService.getOperatingMode() == OperatingMode.SIMULATION
                ? DataSourceType.SIMULATION : DataSourceType.HARDWARE);
        return ResponseEntity.ok(alertService.getRecentAlerts(source, limit));
    }

    @PostMapping("/alerts/{id}/acknowledge")
    public ResponseEntity<AlertEntity> acknowledgeAlert(
            @PathVariable Long id,
            @RequestBody(required = false) AcknowledgeAlertRequest request) {
        String by = request != null ? request.getAcknowledgedBy() : "Operator";
        return ResponseEntity.ok(alertService.acknowledgeAlert(id, by));
    }

    @GetMapping("/thresholds")
    public ResponseEntity<RiskThresholdEntity> getThresholds() {
        return ResponseEntity.ok(thresholdConfigService.getThresholds());
    }

    @PutMapping("/thresholds")
    public ResponseEntity<RiskThresholdEntity> updateThresholds(@RequestBody RiskThresholdEntity updated) {
        return ResponseEntity.ok(thresholdConfigService.updateThresholds(updated));
    }
}
