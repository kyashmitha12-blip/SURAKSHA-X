package com.surakshax.backend.model.dto;

public class AcknowledgeAlertRequest {
    private String acknowledgedBy = "Operator";

    public String getAcknowledgedBy() { return acknowledgedBy; }
    public void setAcknowledgedBy(String acknowledgedBy) { this.acknowledgedBy = acknowledgedBy; }
}
