package com.surakshax.backend.model.enums;

public enum SerialConnectionState {
    CONNECTED("DEVICE CONNECTED"),
    DISCONNECTED("DEVICE DISCONNECTED"),
    CONNECTING("CONNECTING"),
    CONNECTION_ERROR("CONNECTION ERROR");

    private final String displayLabel;

    SerialConnectionState(String displayLabel) {
        this.displayLabel = displayLabel;
    }

    public String getDisplayLabel() {
        return displayLabel;
    }
}
