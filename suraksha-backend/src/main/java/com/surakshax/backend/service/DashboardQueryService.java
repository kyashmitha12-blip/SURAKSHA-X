package com.surakshax.backend.service;

import com.surakshax.backend.model.dto.DashboardSnapshotResponse;
import com.surakshax.backend.model.entity.DeviceEntity;
import com.surakshax.backend.model.entity.RiskAssessmentEntity;
import com.surakshax.backend.model.entity.SensorReadingEntity;
import com.surakshax.backend.model.enums.*;
import com.surakshax.backend.repository.AlertRepository;
import com.surakshax.backend.repository.DeviceRepository;
import com.surakshax.backend.repository.RiskAssessmentRepository;
import com.surakshax.backend.repository.SensorReadingRepository;
import com.surakshax.backend.serial.SerialCommunicationService;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.dao.DataAccessException;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;

import java.time.Instant;
import java.util.Collections;
import java.util.List;
import java.util.Optional;

@Service
public class DashboardQueryService {

    private final DeviceRepository deviceRepository;
    private final SensorReadingRepository readingRepository;
    private final RiskAssessmentRepository riskAssessmentRepository;
    private final AlertRepository alertRepository;
    private final SimulationService simulationService;
    private final SerialCommunicationService serialService;
    private final String defaultDeviceId;

    public DashboardQueryService(
            DeviceRepository deviceRepository,
            SensorReadingRepository readingRepository,
            RiskAssessmentRepository riskAssessmentRepository,
            AlertRepository alertRepository,
            SimulationService simulationService,
            SerialCommunicationService serialService,
            @Value("${suraksha.default-device-id:SURAKSHA-X-001}") String defaultDeviceId) {
        this.deviceRepository = deviceRepository;
        this.readingRepository = readingRepository;
        this.riskAssessmentRepository = riskAssessmentRepository;
        this.alertRepository = alertRepository;
        this.simulationService = simulationService;
        this.serialService = serialService;
        this.defaultDeviceId = defaultDeviceId;
    }

    public DashboardSnapshotResponse getSnapshot(String deviceIdParam) {
        String deviceId = (deviceIdParam == null || deviceIdParam.isBlank()) ? defaultDeviceId : deviceIdParam;
        OperatingMode mode = simulationService.getOperatingMode();
        DataSourceType dataSource = (mode == OperatingMode.SIMULATION) ? DataSourceType.SIMULATION : DataSourceType.HARDWARE;
        SerialCommunicationService.SerialStatusDto serialStatus = serialService.getStatus();

        DashboardSnapshotResponse response = new DashboardSnapshotResponse();
        response.setDataSource(dataSource);
        response.setSerialStatus(serialStatus);

        boolean dbAvailable = true;
        DeviceEntity device;
        try {
            device = deviceRepository.findById(deviceId).orElseGet(() -> {
                DeviceEntity d = new DeviceEntity();
                d.setDeviceId(deviceId);
                return d;
            });
        } catch (DataAccessException ex) {
            dbAvailable = false;
            device = new DeviceEntity();
            device.setDeviceId(deviceId);
        }

        boolean serialLive = "CONNECTED".equals(serialStatus.state());
        boolean deviceLive = "CONNECTED".equals(device.getConnectionStatus());
        boolean deviceHasCommunicated = device.getLastCommunicationAt() != null;

        // USB is only the active link when the serial port is open. If the device has
        // reported telemetry without serial, it is arriving over Wi-Fi/cloud HTTP.
        OperatingMode effectiveMode = mode;
        if (mode == OperatingMode.HARDWARE_USB && !serialLive && deviceHasCommunicated) {
            effectiveMode = OperatingMode.HARDWARE_WIFI;
        }
        response.setOperatingMode(effectiveMode);
        response.setModeBanner(switch (effectiveMode) {
            case SIMULATION -> "SIMULATION MODE - NOT REAL HARDWARE DATA (" + simulationService.getActiveScenario() + ")";
            case HARDWARE_WIFI -> "HARDWARE WIFI / CLOUD MODE ("
                    + (deviceLive ? "LIVE TELEMETRY" : "NO RECENT TELEMETRY") + ")";
            case HARDWARE_USB -> "HARDWARE USB SERIAL MODE ("
                    + (serialLive ? "LIVE TELEMETRY" : "OFFLINE") + ")";
        });

        boolean esp32Connected;
        if (mode == OperatingMode.SIMULATION) {
            esp32Connected = !simulationService.isSimulatedDisconnected();
        } else if (mode == OperatingMode.HARDWARE_USB) {
            esp32Connected = "CONNECTED".equals(serialService.getStatus().state())
                    || "CONNECTED".equals(device.getConnectionStatus());
        } else {
            esp32Connected = "CONNECTED".equals(device.getConnectionStatus());
        }

        DashboardSnapshotResponse.DeviceStatusDto deviceDto = new DashboardSnapshotResponse.DeviceStatusDto();
        deviceDto.setDeviceId(device.getDeviceId());
        if (mode == OperatingMode.SIMULATION) {
            deviceDto.setConnectionStatus(simulationService.isSimulatedDisconnected() ? "DISCONNECTED (SIM)" : "CONNECTED (SIM)");
            deviceDto.setDht22Status(simulationService.isSimulatedDisconnected() ? ComponentStatus.DISCONNECTED : ComponentStatus.OK);
            deviceDto.setMpuStatus(simulationService.isSimulatedDisconnected() ? ComponentStatus.DISCONNECTED : ComponentStatus.OK);
            deviceDto.setMpuModel("SIMULATED");
            deviceDto.setOledStatus(ComponentStatus.UNKNOWN);
            deviceDto.setBuzzerStatus(ComponentStatus.UNKNOWN);
            deviceDto.setBuzzerMuted(false);
            deviceDto.setFirmwareVersion("SIM-1.0");
            deviceDto.setLastCommunicationAt(Instant.now());
        } else {
            deviceDto.setConnectionStatus(device.getConnectionStatus());
            deviceDto.setLastCommunicationAt(device.getLastCommunicationAt());
            deviceDto.setDht22Status(device.getDht22Status());
            deviceDto.setMpuStatus(device.getMpuStatus());
            deviceDto.setMpuModel(device.getMpuModel());
            deviceDto.setOledStatus(device.getOledStatus());
            deviceDto.setBuzzerStatus(device.getBuzzerStatus());
            deviceDto.setBuzzerMuted(device.getBuzzerMuted());
            deviceDto.setFirmwareVersion(device.getFirmwareVersion());
        }
        response.setDevice(deviceDto);

        Optional<SensorReadingEntity> latestReadingOpt = Optional.empty();
        Optional<RiskAssessmentEntity> latestRiskOpt = Optional.empty();
        if (dbAvailable) {
            try {
                latestReadingOpt = readingRepository.findTopByDeviceIdAndDataSourceOrderByRecordedAtDesc(deviceId, dataSource);
                latestRiskOpt = riskAssessmentRepository.findTopByDeviceIdAndDataSourceOrderByAssessedAtDesc(deviceId, dataSource);
            } catch (DataAccessException ex) {
                dbAvailable = false;
            }
        }

        if (latestReadingOpt.isPresent() && (mode != OperatingMode.SIMULATION || !simulationService.isSimulatedDisconnected())) {
            response.setLatestReading(toReadingDto(latestReadingOpt.get()));
        }

        DashboardSnapshotResponse.RiskAssessmentDto riskDto = new DashboardSnapshotResponse.RiskAssessmentDto();
        if (!esp32Connected || latestRiskOpt.isEmpty()) {
            riskDto.setEnvironmentalRisk(RiskLevel.UNAVAILABLE);
            riskDto.setMovementRisk(RiskLevel.UNAVAILABLE);
            riskDto.setMovementState(MovementState.SENSOR_UNAVAILABLE);
            riskDto.setOverallRisk(RiskLevel.UNAVAILABLE);
            riskDto.setOverallStatus(OverallStatus.SENSOR_ERROR);
            riskDto.setOverallStatusLabel(OverallStatus.SENSOR_ERROR.getDisplayLabel());
            riskDto.setRecommendedAction(mode != OperatingMode.SIMULATION
                    ? (!dbAvailable ? "MySQL database temporarily unavailable. Check local MySQL service."
                    : "ESP32 hardware is disconnected or awaiting first telemetry packet. Connect USB Serial or enable Simulation Mode.")
                    : "Simulated sensor disconnection active.");
            riskDto.setAssessmentEngine("RULE_BASED");
            riskDto.setHeatMetricNote(HeatStressCalculator.HEAT_METRIC_NOTE);
            riskDto.setAssessedAt(Instant.now());
        } else {
            RiskAssessmentEntity r = latestRiskOpt.get();
            riskDto.setEnvironmentalRisk(r.getEnvironmentalRisk());
            riskDto.setMovementRisk(r.getMovementRisk());
            riskDto.setMovementState(r.getMovementState());
            riskDto.setOverallRisk(r.getOverallRisk());
            riskDto.setOverallStatus(r.getOverallStatus());
            riskDto.setOverallStatusLabel(r.getOverallStatus().getDisplayLabel());
            riskDto.setRecommendedAction(r.getRecommendedAction());
            riskDto.setAssessmentEngine(r.getAssessmentEngine());
            riskDto.setHeatMetricNote(r.getHeatMetricNote());
            riskDto.setPotentialFallPendingConfirmation(r.getMovementState() == MovementState.POTENTIAL_FALL);
            riskDto.setAssessedAt(r.getAssessedAt());
        }
        response.setLatestRisk(riskDto);

        DashboardSnapshotResponse.SystemHealthDto health = new DashboardSnapshotResponse.SystemHealthDto();
        health.setBackendConnected(true);
        health.setDatabaseConnected(dbAvailable);
        health.setEsp32Connected(esp32Connected);
        if (dbAvailable) {
            try {
                health.setTotalReadings(readingRepository.countByDataSource(dataSource));
                health.setTotalAlerts(alertRepository.countByDataSource(dataSource));
                health.setUnacknowledgedAlerts(alertRepository.countByDataSourceAndAcknowledgedFalse(dataSource));
            } catch (DataAccessException ex) {
                health.setDatabaseConnected(false);
            }
        }
        health.setServerTime(Instant.now());
        response.setSystemHealth(health);

        DashboardSnapshotResponse.EdgeAiMetadataDto edgeAi = new DashboardSnapshotResponse.EdgeAiMetadataDto();
        edgeAi.setModelLoaded(false);
        edgeAi.setCurrentEngine("RULE_BASED");
        edgeAi.setTargetPlatform("ESP32 (TensorFlow Lite Micro / Edge Impulse)");
        edgeAi.setStatusDescription("No trained ML model loaded. Using transparent rule-based risk assessment.");
        edgeAi.setPlannedInputFeatures(List.of(
                "temperature_c", "humidity_pct", "heat_index_c",
                "accel_x", "accel_y", "accel_z", "accel_mag",
                "gyro_x", "gyro_y", "gyro_z", "gyro_mag"
        ));
        response.setEdgeAiMetadata(edgeAi);

        return response;
    }

    public List<DashboardSnapshotResponse.SensorReadingDto> getHistory(String deviceIdParam, int limit) {
        String deviceId = (deviceIdParam == null || deviceIdParam.isBlank()) ? defaultDeviceId : deviceIdParam;
        DataSourceType source = simulationService.getOperatingMode() == OperatingMode.SIMULATION
                ? DataSourceType.SIMULATION : DataSourceType.HARDWARE;
        List<SensorReadingEntity> list = readingRepository.findByDeviceIdAndDataSourceOrderByRecordedAtDesc(
                deviceId, source, PageRequest.of(0, Math.max(1, Math.min(limit, 500))));
        Collections.reverse(list); // chronological order for charts
        return list.stream().map(this::toReadingDto).toList();
    }

    public List<RiskAssessmentEntity> getRiskHistory(String deviceIdParam, int limit) {
        String deviceId = (deviceIdParam == null || deviceIdParam.isBlank()) ? defaultDeviceId : deviceIdParam;
        DataSourceType source = simulationService.getOperatingMode() == OperatingMode.SIMULATION
                ? DataSourceType.SIMULATION : DataSourceType.HARDWARE;
        List<RiskAssessmentEntity> list = riskAssessmentRepository.findByDeviceIdAndDataSourceOrderByAssessedAtDesc(
                deviceId, source, PageRequest.of(0, Math.max(1, Math.min(limit, 500))));
        Collections.reverse(list);
        return list;
    }

    public DashboardSnapshotResponse.SensorReadingDto toReadingDto(SensorReadingEntity e) {
        DashboardSnapshotResponse.SensorReadingDto dto = new DashboardSnapshotResponse.SensorReadingDto();
        dto.setId(e.getId());
        dto.setDeviceId(e.getDeviceId());
        dto.setTemperature(e.getTemperature());
        dto.setHumidity(e.getHumidity());
        dto.setHeatIndex(e.getHeatIndex());
        dto.setAccelerationX(e.getAccelerationX());
        dto.setAccelerationY(e.getAccelerationY());
        dto.setAccelerationZ(e.getAccelerationZ());
        dto.setAccelerationMagnitude(e.getAccelerationMagnitude());
        dto.setGyroscopeX(e.getGyroscopeX());
        dto.setGyroscopeY(e.getGyroscopeY());
        dto.setGyroscopeZ(e.getGyroscopeZ());
        dto.setGyroscopeMagnitude(e.getGyroscopeMagnitude());
        dto.setImpactDetected(e.getImpactDetected());
        dto.setReadingValid(e.isReadingValid());
        dto.setValidationNote(e.getValidationNote());
        dto.setDataSource(e.getDataSource());
        dto.setRecordedAt(e.getRecordedAt());
        return dto;
    }
}
