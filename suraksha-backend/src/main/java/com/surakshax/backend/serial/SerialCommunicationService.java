package com.surakshax.backend.serial;

import com.fazecast.jSerialComm.SerialPort;
import com.surakshax.backend.model.dto.SensorReadingRequest;
import com.surakshax.backend.model.enums.DataSourceType;
import com.surakshax.backend.model.enums.OperatingMode;
import com.surakshax.backend.model.enums.SerialConnectionState;
import com.surakshax.backend.service.SensorIngestionService;
import com.surakshax.backend.service.SimulationService;
import jakarta.annotation.PostConstruct;
import jakarta.annotation.PreDestroy;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;

import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.Arrays;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicReference;

@Service
public class SerialCommunicationService {

    private static final Logger log = LoggerFactory.getLogger(SerialCommunicationService.class);

    private final SensorDataParser parser;
    private final SensorIngestionService ingestionService;
    private final SimulationService simulationService;
    private final boolean autoConnectOnStartup;
    private final int defaultBaudRate;

    private final AtomicReference<SerialConnectionState> connectionState =
            new AtomicReference<>(SerialConnectionState.DISCONNECTED);
    private final AtomicReference<String> selectedPortName = new AtomicReference<>("");
    private final AtomicReference<Integer> configuredBaudRate = new AtomicReference<>(115200);
    private final AtomicReference<String> lastReceivedMessage = new AtomicReference<>("");
    private final AtomicReference<Instant> lastMessageAt = new AtomicReference<>(null);
    private final AtomicReference<String> lastError = new AtomicReference<>("");
    private final AtomicBoolean autoReconnect = new AtomicBoolean(true);
    private final AtomicBoolean readerRunning = new AtomicBoolean(false);

    private volatile SerialPort activePort;
    private volatile OutputStream activeOutputStream;
    private volatile Thread readerThread;

    public SerialCommunicationService(
            SensorDataParser parser,
            SensorIngestionService ingestionService,
            SimulationService simulationService,
            @Value("${suraksha.serial.auto-connect:true}") boolean autoConnectOnStartup,
            @Value("${suraksha.serial.baud-rate:115200}") int defaultBaudRate) {
        this.parser = parser;
        this.ingestionService = ingestionService;
        this.simulationService = simulationService;
        this.autoConnectOnStartup = autoConnectOnStartup;
        this.defaultBaudRate = defaultBaudRate;
        this.configuredBaudRate.set(defaultBaudRate);
    }

    @PostConstruct
    public void init() {
        if (autoConnectOnStartup && simulationService.getOperatingMode() == OperatingMode.HARDWARE_USB) {
            autoDetectPortName().ifPresent(port -> {
                log.info("Auto-detected ESP32 serial port on startup: {}", port);
                connectAsync(port, defaultBaudRate);
            });
        }
    }

    public List<PortInfo> listAvailablePorts() {
        return Arrays.stream(SerialPort.getCommPorts())
                .map(p -> new PortInfo(
                        p.getSystemPortName(),
                        p.getDescriptivePortName(),
                        p.getPortDescription()))
                .toList();
    }

    public Optional<String> autoDetectPortName() {
        SerialPort[] ports = SerialPort.getCommPorts();
        for (SerialPort p : ports) {
            String desc = (p.getDescriptivePortName() + " " + p.getPortDescription()).toLowerCase();
            if (desc.contains("esp32") || desc.contains("cp210") || desc.contains("ch340")
                    || desc.contains("usb jtag") || desc.contains("usb serial")
                    || desc.contains("uart")) {
                return Optional.of(p.getSystemPortName());
            }
        }
        if (ports.length == 1) {
            return Optional.of(ports[0].getSystemPortName());
        }
        return Optional.empty();
    }

    public synchronized void connectAsync(String portName, Integer baudRate) {
        String targetPort = (portName == null || portName.isBlank())
                ? autoDetectPortName().orElse("")
                : portName.trim();
        int targetBaud = (baudRate != null && baudRate > 0) ? baudRate : configuredBaudRate.get();

        if (targetPort.isBlank()) {
            connectionState.set(SerialConnectionState.CONNECTION_ERROR);
            lastError.set("No ESP32 COM port selected or detected.");
            return;
        }

        disconnectInternal(false);
        selectedPortName.set(targetPort);
        configuredBaudRate.set(targetBaud);
        autoReconnect.set(true);
        connectionState.set(SerialConnectionState.CONNECTING);
        lastError.set("");

        Thread t = new Thread(() -> openAndReadLoop(targetPort, targetBaud), "suraksha-serial-reader");
        t.setDaemon(true);
        readerThread = t;
        t.start();
    }

    public synchronized void disconnect() {
        autoReconnect.set(false);
        disconnectInternal(true);
    }

    public synchronized void reconnect() {
        String port = selectedPortName.get();
        if (port == null || port.isBlank()) {
            port = autoDetectPortName().orElse("");
        }
        connectAsync(port, configuredBaudRate.get());
    }

    private void disconnectInternal(boolean clearError) {
        readerRunning.set(false);
        SerialPort port = activePort;
        activePort = null;
        activeOutputStream = null;
        if (port != null && port.isOpen()) {
            try {
                port.closePort();
            } catch (Exception ignored) {
            }
        }
        if (readerThread != null && readerThread != Thread.currentThread()) {
            readerThread.interrupt();
        }
        connectionState.set(SerialConnectionState.DISCONNECTED);
        if (clearError) {
            lastError.set("");
        }
    }

    private void openAndReadLoop(String portName, int baudRate) {
        SerialPort port = SerialPort.getCommPort(portName);
        port.setBaudRate(baudRate);
        port.setNumDataBits(8);
        port.setNumStopBits(SerialPort.ONE_STOP_BIT);
        port.setParity(SerialPort.NO_PARITY);
        port.setComPortTimeouts(SerialPort.TIMEOUT_READ_SEMI_BLOCKING, 1500, 0);

        if (!port.openPort()) {
            connectionState.set(SerialConnectionState.CONNECTION_ERROR);
            lastError.set("Unable to open COM port " + portName + " (in use or disconnected).");
            log.warn("Failed to open serial port {}", portName);
            return;
        }

        activePort = port;
        activeOutputStream = port.getOutputStream();
        readerRunning.set(true);
        connectionState.set(SerialConnectionState.CONNECTED);
        lastError.set("");
        log.info("Connected to ESP32 USB Serial on {} at {} baud", portName, baudRate);

        try (BufferedReader reader = new BufferedReader(
                new InputStreamReader(port.getInputStream(), StandardCharsets.UTF_8))) {

            while (readerRunning.get() && port.isOpen()) {
                try {
                    String line = reader.readLine();
                    if (line == null) {
                        // Stream ended (USB unplugged)
                        break;
                    }
                    String trimmed = line.trim();
                    if (trimmed.isEmpty()) {
                        continue;
                    }

                    lastReceivedMessage.set(trimmed);
                    lastMessageAt.set(Instant.now());

                    if (simulationService.getOperatingMode() == OperatingMode.HARDWARE_USB) {
                        Optional<SensorReadingRequest> parsed = parser.parseLine(trimmed);
                        parsed.ifPresent(req -> {
                            try {
                                ingestionService.ingestReading(req, DataSourceType.HARDWARE);
                            } catch (Exception dbEx) {
                                log.error("Error processing serial reading (DB may be unavailable): {}", dbEx.getMessage());
                                lastError.set("Backend/DB error: " + dbEx.getMessage());
                            }
                        });
                    }
                } catch (Exception readEx) {
                    if (!port.isOpen() || !readerRunning.get()) {
                        break;
                    }
                    // Read timeout is normal when ESP32 pauses between intervals; ignore timeout noise
                    if (readEx.getMessage() != null && readEx.getMessage().toLowerCase().contains("timed out")) {
                        continue;
                    }
                    log.warn("Serial read interruption on {}: {}", portName, readEx.getMessage());
                    break;
                }
            }
        } catch (Exception ex) {
            log.warn("Serial reader closed on {}: {}", portName, ex.getMessage());
            lastError.set("USB Serial disconnected: " + ex.getMessage());
        } finally {
            readerRunning.set(false);
            if (port.isOpen()) {
                port.closePort();
            }
            if (activePort == port) {
                activePort = null;
                activeOutputStream = null;
            }
            if (connectionState.get() == SerialConnectionState.CONNECTED) {
                connectionState.set(SerialConnectionState.DISCONNECTED);
            }
            log.info("ESP32 USB Serial disconnected from {}", portName);
        }
    }

    @Scheduled(fixedDelay = 4000)
    public void autoReconnectIfNeeded() {
        if (!autoReconnect.get()) {
            return;
        }
        if (simulationService.getOperatingMode() != OperatingMode.HARDWARE_USB) {
            return;
        }
        SerialConnectionState state = connectionState.get();
        if (state == SerialConnectionState.DISCONNECTED || state == SerialConnectionState.CONNECTION_ERROR) {
            String target = selectedPortName.get();
            if (target == null || target.isBlank()) {
                target = autoDetectPortName().orElse("");
            }
            if (!target.isBlank()) {
                String finalTarget = target;
                boolean portPresent = listAvailablePorts().stream()
                        .anyMatch(p -> p.systemPortName().equalsIgnoreCase(finalTarget));
                if (portPresent) {
                    log.info("Attempting automatic USB Serial reconnection to {}", finalTarget);
                    connectAsync(finalTarget, configuredBaudRate.get());
                }
            }
        }
    }

    /**
     * Writes a newline-terminated command while the reader thread keeps consuming telemetry.
     */
    public synchronized boolean sendCommand(String command) {
        OutputStream out = activeOutputStream;
        SerialPort port = activePort;
        if (out == null || port == null || !port.isOpen() || command == null || command.isBlank()) {
            return false;
        }
        try {
            out.write((command.trim() + "\n").getBytes(StandardCharsets.UTF_8));
            out.flush();
            log.info("Sent serial command '{}' on {}", command.trim(), port.getSystemPortName());
            return true;
        } catch (Exception ex) {
            lastError.set("Failed to write serial command: " + ex.getMessage());
            log.warn("Failed to write serial command '{}': {}", command.trim(), ex.getMessage());
            return false;
        }
    }

    public SerialStatusDto getStatus() {
        return new SerialStatusDto(
                connectionState.get().name(),
                connectionState.get().getDisplayLabel(),
                selectedPortName.get(),
                configuredBaudRate.get(),
                lastReceivedMessage.get(),
                lastMessageAt.get(),
                lastError.get(),
                autoReconnect.get()
        );
    }

    @PreDestroy
    public void shutdown() {
        autoReconnect.set(false);
        disconnectInternal(true);
    }

    public record PortInfo(String systemPortName, String descriptivePortName, String portDescription) {}

    public record SerialStatusDto(
            String state,
            String stateLabel,
            String portName,
            int baudRate,
            String lastMessage,
            Instant lastMessageAt,
            String lastError,
            boolean autoReconnect) {}
}
