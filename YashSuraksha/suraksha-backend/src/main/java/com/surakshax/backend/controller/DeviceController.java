package com.surakshax.backend.controller;

import com.surakshax.backend.model.dto.BuzzerCommandAckRequest;
import com.surakshax.backend.model.dto.BuzzerCommandRequest;
import com.surakshax.backend.service.BuzzerCommandService;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v1/device")
public class DeviceController {

    private final BuzzerCommandService buzzerCommandService;

    public DeviceController(BuzzerCommandService buzzerCommandService) {
        this.buzzerCommandService = buzzerCommandService;
    }

    @PostMapping("/buzzer")
    public ResponseEntity<BuzzerCommandService.CommandView> sendBuzzerCommand(
            @RequestBody BuzzerCommandRequest request) {
        try {
            return ResponseEntity.ok(buzzerCommandService.submit(request.getDeviceId(), request.getAction()));
        } catch (IllegalArgumentException ex) {
            return ResponseEntity.status(HttpStatus.BAD_REQUEST).build();
        }
    }

    @GetMapping("/buzzer/status")
    public ResponseEntity<BuzzerCommandService.CommandView> buzzerStatus(
            @RequestParam(required = false) String deviceId) {
        return ResponseEntity.ok(buzzerCommandService.latestFor(deviceId).orElse(null));
    }

    /** ESP32 Wi-Fi mode polls this for a pending command. */
    @GetMapping("/commands")
    public ResponseEntity<BuzzerCommandService.CommandView> pendingCommand(
            @RequestParam(required = false) String deviceId) {
        return ResponseEntity.ok(buzzerCommandService.pendingFor(deviceId).orElse(null));
    }

    @PostMapping("/commands/{id}/ack")
    public ResponseEntity<BuzzerCommandService.CommandView> acknowledgeCommand(
            @PathVariable long id,
            @RequestBody BuzzerCommandAckRequest request) {
        try {
            return ResponseEntity.ok(buzzerCommandService.acknowledge(
                    id, request.getDeviceId(), request.getApplied(), request.getBuzzerMuted()));
        } catch (IllegalArgumentException ex) {
            return ResponseEntity.status(HttpStatus.NOT_FOUND).build();
        }
    }
}
