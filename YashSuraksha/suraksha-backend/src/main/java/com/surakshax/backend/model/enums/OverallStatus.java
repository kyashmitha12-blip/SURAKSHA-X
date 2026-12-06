package com.surakshax.backend.model.enums;

public enum OverallStatus {
    SAFE("SAFE - NORMAL CONDITIONS"),
    WARNING("WARNING - POTENTIAL SAFETY RISK"),
    CRITICAL("CRITICAL - IMMEDIATE ATTENTION REQUIRED"),
    SENSOR_ERROR("SENSOR ERROR - MONITORING UNAVAILABLE");

    private final String displayLabel;

    OverallStatus(String displayLabel) {
        this.displayLabel = displayLabel;
    }

    public String getDisplayLabel() {
        return displayLabel;
    }
}
