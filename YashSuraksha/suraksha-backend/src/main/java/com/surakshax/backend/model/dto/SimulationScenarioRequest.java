package com.surakshax.backend.model.dto;

public class SimulationScenarioRequest {
    private String scenario; // NORMAL, HEAT_WARNING, HIGH_HEAT_RISK, POTENTIAL_FALL, CONFIRMED_FALL, UNUSUAL_INACTIVITY, SENSOR_DISCONNECTED, MISSING_INVALID_DATA, CUSTOM
    private Double temperature;
    private Double humidity;
    private Double accelerationX;
    private Double accelerationY;
    private Double accelerationZ;
    private Double gyroscopeX;
    private Double gyroscopeY;
    private Double gyroscopeZ;

    public String getScenario() { return scenario; }
    public void setScenario(String scenario) { this.scenario = scenario; }

    public Double getTemperature() { return temperature; }
    public void setTemperature(Double temperature) { this.temperature = temperature; }

    public Double getHumidity() { return humidity; }
    public void setHumidity(Double humidity) { this.humidity = humidity; }

    public Double getAccelerationX() { return accelerationX; }
    public void setAccelerationX(Double accelerationX) { this.accelerationX = accelerationX; }

    public Double getAccelerationY() { return accelerationY; }
    public void setAccelerationY(Double accelerationY) { this.accelerationY = accelerationY; }

    public Double getAccelerationZ() { return accelerationZ; }
    public void setAccelerationZ(Double accelerationZ) { this.accelerationZ = accelerationZ; }

    public Double getGyroscopeX() { return gyroscopeX; }
    public void setGyroscopeX(Double gyroscopeX) { this.gyroscopeX = gyroscopeX; }

    public Double getGyroscopeY() { return gyroscopeY; }
    public void setGyroscopeY(Double gyroscopeY) { this.gyroscopeY = gyroscopeY; }

    public Double getGyroscopeZ() { return gyroscopeZ; }
    public void setGyroscopeZ(Double gyroscopeZ) { this.gyroscopeZ = gyroscopeZ; }
}
