package com.surakshax.backend.service;

import com.surakshax.backend.serial.SerialCommunicationService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;

import java.time.Duration;
import java.time.Instant;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicLong;

/**
 * Queues buzzer MUTE/UNMUTE commands and tracks delivery status.
 * USB mode: writes the command to the open serial port.
 * Wi-Fi mode: the ESP32 polls the pending command and acknowledges it.
 */
@Service
public class BuzzerCommandService {

    private static final Logger log = LoggerFactory.getLogger(BuzzerCommandService.class);
    private static final long CONFIRMATION_TIMEOUT_SECONDS = 12;

    private final ObjectProvider<SerialCommunicationService> serialProvider;
    private final String defaultDeviceId;

    private final AtomicLong sequence = new AtomicLong();
    private final Map<String, Command> pendingByDevice = new ConcurrentHashMap<>();
    private final Map<String, Command> latestByDevice = new ConcurrentHashMap<>();

    public BuzzerCommandService(
            ObjectProvider<SerialCommunicationService> serialProvider,
            @Value("${suraksha.default-device-id:SURAKSHA-X-ESP32}") String defaultDeviceId) {
        this.serialProvider = serialProvider;
        this.defaultDeviceId = defaultDeviceId;
    }

    public synchronized CommandView submit(String deviceIdParam, String actionParam) {
        String deviceId = resolveDeviceId(deviceIdParam);
        String action = actionParam == null ? "" : actionParam.trim().toUpperCase();
        if (!"MUTE".equals(action) && !"UNMUTE".equals(action)) {
            throw new IllegalArgumentException("Buzzer action must be MUTE or UNMUTE.");
        }

        Command pending = pendingByDevice.get(deviceId);
        if (pending != null && pending.status == CommandStatus.PENDING && action.equals(pending.action)) {
            return pending.view();
        }

        Command command = new Command(sequence.incrementAndGet(), deviceId, action, Instant.now());

        SerialCommunicationService serial = serialProvider.getIfAvailable();
        boolean serialSent = serial != null && serial.sendCommand(action);
        command.transport = serialSent ? "USB+WIFI" : "WIFI";
        command.message = serialSent
                ? "Command written to USB serial; queued for Wi-Fi poll until the ESP32 confirms."
                : "Queued for the ESP32 Wi-Fi command poll (USB serial is not connected).";

        pendingByDevice.put(deviceId, command);
        latestByDevice.put(deviceId, command);
        log.info("Buzzer command {} queued for device {} via {}", action, deviceId, command.transport);
        return command.view();
    }

    public Optional<CommandView> pendingFor(String deviceIdParam) {
        Command command = pendingByDevice.get(resolveDeviceId(deviceIdParam));
        if (command == null || command.status != CommandStatus.PENDING) {
            return Optional.empty();
        }
        return Optional.of(command.view());
    }

    public Optional<CommandView> latestFor(String deviceIdParam) {
        return Optional.ofNullable(latestByDevice.get(resolveDeviceId(deviceIdParam)))
                .map(Command::view);
    }

    public synchronized CommandView acknowledge(long commandId, String deviceIdParam, Boolean applied, Boolean buzzerMuted) {
        String deviceId = resolveDeviceId(deviceIdParam);
        Command command = pendingByDevice.get(deviceId);
        if (command == null || command.id != commandId) {
            throw new IllegalArgumentException("Unknown or already completed buzzer command: " + commandId);
        }

        boolean expectedMuted = "MUTE".equals(command.action);
        boolean stateMatches = buzzerMuted == null || buzzerMuted == expectedMuted;
        if (Boolean.FALSE.equals(applied) || !stateMatches) {
            command.status = CommandStatus.FAILED;
            command.message = "ESP32 reported the command was not applied.";
        } else {
            command.status = CommandStatus.CONFIRMED;
            command.message = "Confirmed by ESP32.";
        }
        command.updatedAt = Instant.now();
        pendingByDevice.remove(deviceId);
        latestByDevice.put(deviceId, command);
        return command.view();
    }

    /** Called for every hardware telemetry packet; confirms a pending command from the reported buzzer state. */
    public synchronized void confirmFromTelemetry(String deviceId, Boolean buzzerMuted) {
        if (buzzerMuted == null) {
            return;
        }
        Command command = pendingByDevice.get(deviceId);
        if (command == null || command.status != CommandStatus.PENDING) {
            return;
        }
        boolean expectedMuted = "MUTE".equals(command.action);
        if (buzzerMuted == expectedMuted) {
            command.status = CommandStatus.CONFIRMED;
            command.message = "Confirmed by ESP32 telemetry.";
            command.updatedAt = Instant.now();
            pendingByDevice.remove(deviceId);
            latestByDevice.put(deviceId, command);
            log.info("Buzzer command {} confirmed by telemetry from {}", command.action, deviceId);
        }
    }

    @Scheduled(fixedDelay = 2000)
    public synchronized void expirePendingCommands() {
        Instant now = Instant.now();
        pendingByDevice.forEach((deviceId, command) -> {
            if (command.status == CommandStatus.PENDING
                    && Duration.between(command.createdAt, now).getSeconds() >= CONFIRMATION_TIMEOUT_SECONDS) {
                command.status = CommandStatus.FAILED;
                command.message = "No confirmation from the ESP32 within "
                        + CONFIRMATION_TIMEOUT_SECONDS + " seconds.";
                command.updatedAt = now;
                pendingByDevice.remove(deviceId);
                latestByDevice.put(deviceId, command);
                log.warn("Buzzer command {} for {} timed out", command.action, deviceId);
            }
        });
    }

    private String resolveDeviceId(String deviceIdParam) {
        return (deviceIdParam == null || deviceIdParam.isBlank()) ? defaultDeviceId : deviceIdParam.trim();
    }

    public enum CommandStatus {
        PENDING,
        CONFIRMED,
        FAILED
    }

    private static class Command {
        private final long id;
        private final String deviceId;
        private final String action;
        private final Instant createdAt;
        private CommandStatus status = CommandStatus.PENDING;
        private String transport = "WIFI";
        private String message = "";
        private Instant updatedAt = Instant.now();

        private Command(long id, String deviceId, String action, Instant createdAt) {
            this.id = id;
            this.deviceId = deviceId;
            this.action = action;
            this.createdAt = createdAt;
        }

        private CommandView view() {
            return new CommandView(id, deviceId, action, status.name(), transport, message, createdAt, updatedAt);
        }
    }

    public record CommandView(
            long commandId,
            String deviceId,
            String action,
            String status,
            String transport,
            String message,
            Instant createdAt,
            Instant updatedAt) {}
}
