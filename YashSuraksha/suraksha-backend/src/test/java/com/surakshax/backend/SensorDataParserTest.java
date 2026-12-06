package com.surakshax.backend;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.surakshax.backend.serial.SensorDataParser;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class SensorDataParserTest {

    private final SensorDataParser parser = new SensorDataParser(new ObjectMapper());

    @Test
    void parsesExactUnifiedSerialJsonSchema() {
        String line = """
                {"deviceId":"SURAKSHA-X-ESP32","uptimeMs":3000,"temperature":29.4,"humidity":65.2,\
                "accelerationX":0.02,"accelerationY":0.01,"accelerationZ":0.99,\
                "gyroscopeX":0.15,"gyroscopeY":0.22,"gyroscopeZ":0.08,\
                "accelerationMagnitude":0.99,"impactDetected":false,\
                "environmentStatus":"NORMAL","movementStatus":"NORMAL","overallStatus":"NORMAL",\
                "fallState":"CHECK_STILLNESS","fallIncidentId":"FALL-SURAKSHA-X-ESP32-1234",\
                "envSampleId":7,"buzzerMuted":true,\
                "dhtConnected":true,"mpuConnected":true,"oledConnected":true,"buzzerConnected":true,"mpuModel":"MPU6050"}""";

        var result = parser.parseLine(line);
        assertTrue(result.isPresent());
        var r = result.get();
        assertEquals("SURAKSHA-X-ESP32", r.getDeviceId());
        assertEquals(3000L, r.getUptimeMs());
        assertEquals(29.4, r.getTemperature());
        assertEquals(65.2, r.getHumidity());
        assertEquals(0.99, r.getAccelerationMagnitude());
        assertFalse(r.getImpactDetected());
        assertEquals("NORMAL", r.getEnvironmentStatus());
        assertEquals("NORMAL", r.getMovementStatus());
        assertEquals("NORMAL", r.getOverallStatus());
        assertEquals("CHECK_STILLNESS", r.getFallState());
        assertEquals("FALL-SURAKSHA-X-ESP32-1234", r.getFallIncidentId());
        assertEquals(7L, r.getEnvSampleId());
        assertTrue(r.getBuzzerMuted());
        assertTrue(r.getDht22Ok());
        assertTrue(r.getMpuOk());
        assertTrue(r.getOledOk());
        assertTrue(r.getBuzzerOk());
        assertEquals("MPU6050", r.getMpuModel());
    }

    @Test
    void ignoresStartupDiagnosticsAndIncompleteJsonLines() {
        assertTrue(parser.parseLine("SURAKSHA-X STARTING").isEmpty());
        assertTrue(parser.parseLine("I2C DEVICE FOUND: 0x3C").isEmpty());
        assertTrue(parser.parseLine("JSON STREAM STARTED").isEmpty());
        assertTrue(parser.parseLine("{\"deviceId\":\"SURAKSHA-X-ESP32\",\"tempera").isEmpty());
        assertTrue(parser.parseLine("").isEmpty());
        assertTrue(parser.parseLine(null).isEmpty());
    }

    @Test
    void parsesNullNumericalFieldsWhenMpuDisconnected() {
        String line = """
                {"deviceId":"SURAKSHA-X-ESP32","uptimeMs":5000,"temperature":31.0,"humidity":58.0,\
                "accelerationX":null,"accelerationY":null,"accelerationZ":null,\
                "gyroscopeX":null,"gyroscopeY":null,"gyroscopeZ":null,\
                "accelerationMagnitude":null,"impactDetected":false,\
                "environmentStatus":"NORMAL","movementStatus":"SENSOR_ERROR","overallStatus":"SENSOR_ERROR",\
                "dhtConnected":true,"mpuConnected":false,"oledConnected":true,"buzzerConnected":true,"mpuModel":"NOT_DETECTED"}""";

        var result = parser.parseLine(line);
        assertTrue(result.isPresent());
        assertTrue(result.get().getDht22Ok());
        assertFalse(result.get().getMpuOk());
        assertNull(result.get().getAccelerationX());
        assertNull(result.get().getAccelerationMagnitude());
        assertEquals("NOT_DETECTED", result.get().getMpuModel());
    }
}
