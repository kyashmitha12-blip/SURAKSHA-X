package com.surakshax.backend.controller;

import com.surakshax.backend.model.dto.SimulationScenarioRequest;
import com.surakshax.backend.model.enums.OperatingMode;
import com.surakshax.backend.service.SimulationService;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.Map;

@RestController
@RequestMapping("/api/v1/simulation")
public class SimulationController {

    private final SimulationService simulationService;

    public SimulationController(SimulationService simulationService) {
        this.simulationService = simulationService;
    }

    @PostMapping("/mode")
    public ResponseEntity<Map<String, Object>> setMode(@RequestParam String mode) {
        String normalized = mode == null ? "HARDWARE_USB" : mode.trim().toUpperCase();
        if ("HARDWARE".equals(normalized)) {
            normalized = "HARDWARE_USB";
        }
        OperatingMode targetMode;
        try {
            targetMode = OperatingMode.valueOf(normalized);
        } catch (IllegalArgumentException ex) {
            return ResponseEntity.badRequest().body(Map.of(
                    "error", "Unknown operating mode: " + mode,
                    "operatingMode", simulationService.getOperatingMode().name()
            ));
        }
        simulationService.setOperatingMode(targetMode);
        return ResponseEntity.ok(Map.of(
                "operatingMode", simulationService.getOperatingMode().name(),
                "simulationRunning", simulationService.isSimulationRunning()
        ));
    }

    @PostMapping("/scenario")
    public ResponseEntity<Map<String, Object>> triggerScenario(@RequestBody SimulationScenarioRequest request) {
        simulationService.triggerScenario(request);
        return ResponseEntity.ok(Map.of(
                "operatingMode", simulationService.getOperatingMode().name(),
                "activeScenario", simulationService.getActiveScenario(),
                "simulationRunning", simulationService.isSimulationRunning()
        ));
    }
}
