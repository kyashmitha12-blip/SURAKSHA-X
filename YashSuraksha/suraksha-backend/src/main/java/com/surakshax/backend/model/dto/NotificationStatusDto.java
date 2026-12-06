package com.surakshax.backend.model.dto;

import com.surakshax.backend.model.entity.NotificationLogEntity;
import java.time.Instant;

public class NotificationStatusDto {

    private Long id;
    private Long alertId;
    private String deviceId;
    private String provider;
    private String recipientMasked;
    private String status;
    private String payloadSummary;
    private String errorMessage;
    private Instant createdAt;

    public static NotificationStatusDto from(NotificationLogEntity e) {
        NotificationStatusDto dto = new NotificationStatusDto();
        dto.id = e.getId();
        dto.alertId = e.getAlertId();
        dto.deviceId = e.getDeviceId();
        dto.provider = e.getProvider();
        dto.recipientMasked = mask(e.getRecipient());
        dto.status = e.getStatus() != null ? e.getStatus().name() : null;
        dto.payloadSummary = e.getPayloadSummary();
        dto.errorMessage = e.getErrorMessage();
        dto.createdAt = e.getCreatedAt();
        return dto;
    }

    private static String mask(String recipient) {
        if (recipient == null || recipient.isBlank()) {
            return "UNCONFIGURED";
        }
        String digits = recipient.replaceAll("[^0-9]", "");
        if (digits.length() < 4) {
            return "****";
        }
        return "****" + digits.substring(digits.length() - 4);
    }

    public Long getId() { return id; }
    public Long getAlertId() { return alertId; }
    public String getDeviceId() { return deviceId; }
    public String getProvider() { return provider; }
    public String getRecipientMasked() { return recipientMasked; }
    public String getStatus() { return status; }
    public String getPayloadSummary() { return payloadSummary; }
    public String getErrorMessage() { return errorMessage; }
    public Instant getCreatedAt() { return createdAt; }
}
