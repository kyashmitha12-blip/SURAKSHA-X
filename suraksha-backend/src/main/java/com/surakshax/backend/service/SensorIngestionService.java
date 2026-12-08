package com.surakshax.backend.service;

import com.surakshax.backend.model.dto.SensorReadingRequest;
import com.surakshax.backend.model.entity.DeviceEntity;
import com.surakshax.backend.model.entity.RiskThresholdEntity;
import com.surakshax.backend.model.entity.SensorReadingEntity;
import com.surakshax.backend.model.enums.*;
import com.surakshax.backend.repository.DeviceRepository;
import com.surakshax.backend.repository.SensorReadingRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Duration;
import java.time.Instant;
import java.util.List;

@Service
public class SensorIngestionService {

    private static final Logger log = LoggerFactory.getLogger(SensorIngestionService.class);

    private final DeviceRepository deviceRepository;
    private final SensorReadingRepository readingRepository;
    private final HeatStressCalculator heatStressCalculator;
    private final ThresholdConfigService thresholdConfigService;
    private final RiskAssessmentService riskAssessmentService;
    private final AlertService alertService;
    private final BuzzerCommandService buzzerCommandService;
    private final String defaultDeviceId;

    public SensorIngestionService(
            DeviceRepository deviceRepository,
            SensorReadingRepository readingRepository,
            HeatStressCalculator heatStressCalculator,
            ThresholdConfigService thresholdConfigService,
            RiskAssessmentService riskAssessmentService,
            AlertService alertService,
            BuzzerCommandService buzzerCommandService,
            @Value("${suraksha.default-device-id:SURAKSHA-X-001}") String defaultDeviceId) {
        this.deviceRepository = deviceRepository;
        this.readingRepository = readingRepository;
        this.heatStressCalculator = heatStressCalculator;
        this.thresholdConfigService = thresholdConfigService;
        this.riskAssessmentService = riskAssessmentService;
        this.alertService = alertService;
        this.buzzerCommandService = buzzerCommandService;
        this.defaultDeviceId = defaultDeviceId;
    }

    @Transactional
    public IngestionResult ingestReading(SensorReadingRequest req, DataSourceType dataSource) {
        String deviceId = (req.getDeviceId() == null || req.getDeviceId().isBlank())
                ? defaultDeviceId : req.getDeviceId().trim();
        Instant recordedAt = req.getTimestamp() != null ? req.getTimestamp() : Instant.now();

        // Prevent duplicate submissions with identical deviceId + dataSource + recordedAt
        if (readingRepository.existsByDeviceIdAndDataSourceAndRecordedAt(deviceId, dataSource, recordedAt)) {
            log.debug("Duplicate reading ignored for device={} source={} ts={}", deviceId, dataSource, recordedAt);
            return new IngestionResult(null, null, true);
        }

        // Ensure device row exists; NEVER overwrite hardware device status with simulation data
        DeviceEntity device = deviceRepository.findById(deviceId).orElseGet(() -> {
            DeviceEntity d = new DeviceEntity();
            d.setDeviceId(deviceId);
            return deviceRepository.save(d);
        });

        if (dataSource == DataSourceType.HARDWARE) {
            device.setConnectionStatus("CONNECTED");
            device.setLastCommunicationAt(Instant.now());
            device.setDht22Status(Boolean.FALSE.equals(req.getDht22Ok()) ? ComponentStatus.FAILED
                    : (req.getTemperature() != null && req.getHumidity() != null ? ComponentStatus.OK : ComponentStatus.FAILED));
            device.setMpuStatus(Boolean.FALSE.equals(req.getMpuOk()) ? ComponentStatus.FAILED
                    : (req.getAccelerationX() != null && req.getGyroscopeX() != null ? ComponentStatus.OK : ComponentStatus.FAILED));
            if (req.getMpuModel() != null && !req.getMpuModel().isBlank()) {
                device.setMpuModel(req.getMpuModel().trim());
            }
            if (req.getOledOk() != null) {
                device.setOledStatus(req.getOledOk() ? ComponentStatus.OK : ComponentStatus.FAILED);
            }
            if (req.getBuzzerOk() != null) {
                device.setBuzzerStatus(req.getBuzzerOk() ? ComponentStatus.OK : ComponentStatus.FAILED);
            }
            if (req.getBuzzerMuted() != null) {
                device.setBuzzerMuted(req.getBuzzerMuted());
            }
            if (req.getFirmwareVersion() != null && !req.getFirmwareVersion().isBlank()) {
                device.setFirmwareVersion(req.getFirmwareVersion().trim());
            }
            deviceRepository.save(device);
        }

        SensorReadingEntity reading = new SensorReadingEntity();
        reading.setDeviceId(deviceId);
        reading.setTemperature(req.getTemperature());
        reading.setHumidity(req.getHumidity());
        reading.setAccelerationX(req.getAccelerationX());
        reading.setAccelerationY(req.getAccelerationY());
        reading.setAccelerationZ(req.getAccelerationZ());
        reading.setGyroscopeX(req.getGyroscopeX());
        reading.setGyroscopeY(req.getGyroscopeY());
        reading.setGyroscopeZ(req.getGyroscopeZ());
        reading.setFallState(req.getFallState());
        reading.setFallIncidentId(req.getFallIncidentId());
        reading.setEnvSampleId(req.getEnvSampleId());
        reading.setBuzzerMuted(req.getBuzzerMuted());
        reading.setDataSource(dataSource);
        reading.setRecordedAt(recordedAt);

        RiskAssessmentService.ValidationResult validation = riskAssessmentService.validateReading(reading);
        reading.setReadingValid(validation.allValid());
        reading.setValidationNote(validation.note().isEmpty() ? null : validation.note());

        if (validation.envValid()) {
            reading.setHeatIndex(heatStressCalculator.calculateHeatIndexC(
                    reading.getTemperature(), reading.getHumidity()));
        }
        if (validation.mpuValid()) {
            double ax = reading.getAccelerationX();
            double ay = reading.getAccelerationY();
            double az = reading.getAccelerationZ();
            double computedMag = roundTwo(Math.sqrt(ax * ax + ay * ay + az * az));
            reading.setAccelerationMagnitude(req.getAccelerationMagnitude() != null
                    ? roundTwo(req.getAccelerationMagnitude()) : computedMag);

            double gx = reading.getGyroscopeX();
            double gy = reading.getGyroscopeY();
            double gz = reading.getGyroscopeZ();
            reading.setGyroscopeMagnitude(roundTwo(Math.sqrt(gx * gx + gy * gy + gz * gz)));
            reading.setImpactDetected(Boolean.TRUE.equals(req.getImpactDetected())
                    || reading.getAccelerationMagnitude() >= thresholdConfigService.getThresholds().getImpactAccelThreshold());
        } else {
            reading.setImpactDetected(false);
        }

        SensorReadingEntity savedReading = readingRepository.save(reading);
        RiskThresholdEntity thresholds = thresholdConfigService.getThresholds();
        RiskAssessmentService.AssessmentOutput assessmentOutput =
                riskAssessmentService.assessAndPersist(savedReading, validation, thresholds);

        if (dataSource == DataSourceType.HARDWARE) {
            buzzerCommandService.confirmFromTelemetry(deviceId, req.getBuzzerMuted());
        }

        return new IngestionResult(savedReading, assessmentOutput, false);
    }

    @Scheduled(fixedDelay = 3000)
    @Transactional
    public void monitorHardwareTimeouts() {
        RiskThresholdEntity thresholds = thresholdConfigService.getThresholds();
        Instant now = Instant.now();
        List<DeviceEntity> devices = deviceRepository.findAll();

        for (DeviceEntity device : devices) {
            if ("CONNECTED".equals(device.getConnectionStatus()) && device.getLastCommunicationAt() != null) {
                long elapsed = Duration.between(device.getLastCommunicationAt(), now).getSeconds();
                if (elapsed > thresholds.getSensorTimeoutSeconds()) {
                    device.setConnectionStatus("DISCONNECTED");
                    device.setDht22Status(ComponentStatus.DISCONNECTED);
                    device.setMpuStatus(ComponentStatus.DISCONNECTED);
                    deviceRepository.save(device);
                    log.warn("ESP32 device {} timed out after {}s without telemetry", device.getDeviceId(), elapsed);

                    alertService.recordAlertIfNotInCooldown(
                            device.getDeviceId(),
                            AlertCategory.HARDWARE_DISCONNECTION,
                            RiskLevel.WARNING,
                            "ESP32 hardware disconnected (no telemetry for " + elapsed + "s).",
                            null,
                            MovementState.SENSOR_UNAVAILABLE,
                            "WATCHDOG",
                            DataSourceType.HARDWARE,
                            thresholds
                    );
                }
            }
        }
    }

    private double roundTwo(double v) {
        return Math.round(v * 100.0) / 100.0;
    }

    public record IngestionResult(
            SensorReadingEntity reading,
            RiskAssessmentService.AssessmentOutput assessmentOutput,
            boolean duplicateIgnored) {}
}
