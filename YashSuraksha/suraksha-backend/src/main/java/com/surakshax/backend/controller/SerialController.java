package com.surakshax.backend.controller;

import com.surakshax.backend.serial.SerialCommunicationService;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/v1/serial")
public class SerialController {

    private final SerialCommunicationService serialService;

    public SerialController(SerialCommunicationService serialService) {
        this.serialService = serialService;
    }

    @GetMapping("/ports")
    public ResponseEntity<List<SerialCommunicationService.PortInfo>> listPorts() {
        return ResponseEntity.ok(serialService.listAvailablePorts());
    }

    @GetMapping("/status")
    public ResponseEntity<SerialCommunicationService.SerialStatusDto> getStatus() {
        return ResponseEntity.ok(serialService.getStatus());
    }

    @PostMapping("/connect")
    public ResponseEntity<SerialCommunicationService.SerialStatusDto> connect(
            @RequestParam(required = false) String portName,
            @RequestParam(required = false) Integer baudRate) {
        serialService.connectAsync(portName, baudRate);
        return ResponseEntity.ok(serialService.getStatus());
    }

    @PostMapping("/disconnect")
    public ResponseEntity<SerialCommunicationService.SerialStatusDto> disconnect() {
        serialService.disconnect();
        return ResponseEntity.ok(serialService.getStatus());
    }

    @PostMapping("/reconnect")
    public ResponseEntity<SerialCommunicationService.SerialStatusDto> reconnect() {
        serialService.reconnect();
        return ResponseEntity.ok(serialService.getStatus());
    }
}
