package com.surakshax.backend.model.dto;

public class BuzzerCommandRequest {

    private String action;
    private String deviceId;

    public String getAction() { return action; }
    public void setAction(String action) { this.action = action; }

    public String getDeviceId() { return deviceId; }
    public void setDeviceId(String deviceId) { this.deviceId = deviceId; }
}
