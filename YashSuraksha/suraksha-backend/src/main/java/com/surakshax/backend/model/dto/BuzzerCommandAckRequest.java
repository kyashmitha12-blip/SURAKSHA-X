package com.surakshax.backend.model.dto;

public class BuzzerCommandAckRequest {

    private String deviceId;
    private Boolean applied;
    private Boolean buzzerMuted;

    public String getDeviceId() { return deviceId; }
    public void setDeviceId(String deviceId) { this.deviceId = deviceId; }

    public Boolean getApplied() { return applied; }
    public void setApplied(Boolean applied) { this.applied = applied; }

    public Boolean getBuzzerMuted() { return buzzerMuted; }
    public void setBuzzerMuted(Boolean buzzerMuted) { this.buzzerMuted = buzzerMuted; }
}
