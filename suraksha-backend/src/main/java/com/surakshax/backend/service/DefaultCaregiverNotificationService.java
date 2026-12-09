package com.surakshax.backend.service;

import com.surakshax.backend.model.entity.AlertEntity;
import com.surakshax.backend.model.entity.NotificationLogEntity;
import com.surakshax.backend.model.enums.NotificationStatus;
import com.surakshax.backend.repository.NotificationLogRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Service;
import org.springframework.util.LinkedMultiValueMap;
import org.springframework.util.MultiValueMap;
import org.springframework.web.client.RestClient;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

@Service
public class DefaultCaregiverNotificationService implements CaregiverNotificationService {

    private static final Logger log = LoggerFactory.getLogger(DefaultCaregiverNotificationService.class);
    private static final String TWILIO_API_BASE = "https://api.twilio.com/2010-04-01/Accounts/";
    // SMS delivery is restricted to the single approved caregiver number. Any
    // other configured recipient is treated as NOT_CONFIGURED rather than sent.
    private static final String ALLOWED_RECIPIENT_DIGITS = "9498476149";

    private final NotificationLogRepository notificationLogRepository;
    private final String provider;
    private final boolean dryRun;
    private final String webhookUrl;
    private final String recipient;
    private final String twilioAccountSid;
    private final String twilioAuthToken;
    private final String twilioFromNumber;
    private final RestClient restClient;

    public DefaultCaregiverNotificationService(
            NotificationLogRepository notificationLogRepository,
            @Value("${suraksha.notify.provider:NONE}") String provider,
            @Value("${suraksha.notify.dry-run:true}") boolean dryRun,
            @Value("${suraksha.notify.webhook-url:}") String webhookUrl,
            @Value("${suraksha.notify.recipient:}") String recipient,
            @Value("${suraksha.notify.twilio.account-sid:}") String twilioAccountSid,
            @Value("${suraksha.notify.twilio.auth-token:}") String twilioAuthToken,
            @Value("${suraksha.notify.twilio.from-number:}") String twilioFromNumber) {
        this.notificationLogRepository = notificationLogRepository;
        this.provider = provider == null ? "NONE" : provider.trim().toUpperCase();
        this.dryRun = dryRun;
        this.webhookUrl = webhookUrl == null ? "" : webhookUrl.trim();
        this.recipient = recipient == null ? "" : recipient.trim();
        this.twilioAccountSid = twilioAccountSid == null ? "" : twilioAccountSid.trim();
        this.twilioAuthToken = twilioAuthToken == null ? "" : twilioAuthToken.trim();
        this.twilioFromNumber = twilioFromNumber == null ? "" : twilioFromNumber.trim();
        this.restClient = RestClient.create();
    }

    @Override
    public NotificationStatus notifyCaregiver(AlertEntity alert) {
        String summary = String.format("[%s] %s on %s (T=%s, RH=%s, Accel=%s m/s2) at %s",
                alert.getRiskLevel(),
                alert.getAlertCategory(),
                alert.getDeviceId(),
                formatNumber(alert.getTemperatureAtDetection(), "%.1fC"),
                formatNumber(alert.getHumidityAtDetection(), "%.1f%%"),
                formatNumber(alert.getAccelerationMagnitude(), "%.2f"),
                alert.getCreatedAt());

        NotificationLogEntity entry = new NotificationLogEntity();
        entry.setAlertId(alert.getId());
        entry.setDeviceId(alert.getDeviceId());
        entry.setProvider(provider);
        entry.setRecipient(recipient.isEmpty() ? "UNCONFIGURED" : recipient);
        entry.setPayloadSummary(truncate(summary, 500));

        if ("TWILIO".equals(provider)) {
            return sendTwilio(alert, entry);
        }
        if ("NONE".equals(provider) || ("WEBHOOK".equals(provider) && webhookUrl.isEmpty())) {
            return persistNotConfigured(entry, alert,
                    "Caregiver notification provider is not configured.");
        }
        if ("WEBHOOK".equals(provider)) {
            return sendWebhook(alert, entry);
        }

        entry.setStatus(NotificationStatus.PENDING);
        entry.setErrorMessage("Provider " + provider + " queued as PENDING.");
        notificationLogRepository.save(entry);
        return NotificationStatus.PENDING;
    }

    private NotificationStatus sendTwilio(AlertEntity alert, NotificationLogEntity entry) {
        List<String> missing = new ArrayList<>();
        if (twilioAccountSid.isEmpty()) missing.add("SURAKSHA_TWILIO_ACCOUNT_SID");
        if (twilioAuthToken.isEmpty()) missing.add("SURAKSHA_TWILIO_AUTH_TOKEN");
        if (twilioFromNumber.isEmpty()) missing.add("SURAKSHA_TWILIO_FROM_NUMBER");
        if (recipient.isEmpty()) missing.add("SURAKSHA_NOTIFY_RECIPIENT");

        if (!missing.isEmpty()) {
            return persistNotConfigured(entry, alert,
                    "Twilio SMS is not configured. Missing environment variables: " + String.join(", ", missing));
        }

        if (!isAllowedRecipient(recipient)) {
            return persistNotConfigured(entry, alert,
                    "Configured caregiver recipient is not the approved fall-alert number; SMS suppressed.");
        }

        if (dryRun) {
            entry.setStatus(NotificationStatus.DRY_RUN);
            entry.setErrorMessage("Dry-run enabled: no SMS was sent. Set SURAKSHA_NOTIFY_DRY_RUN=false for live delivery.");
            notificationLogRepository.save(entry);
            log.info("Caregiver SMS DRY_RUN for alert {} (recipient ending {})",
                    alert.getId(), lastDigits(recipient));
            return NotificationStatus.DRY_RUN;
        }

        String message = buildSmsBody(alert);
        MultiValueMap<String, String> form = new LinkedMultiValueMap<>();
        form.add("From", twilioFromNumber);
        form.add("To", recipient);
        form.add("Body", message);

        try {
            restClient.post()
                    .uri(TWILIO_API_BASE + twilioAccountSid + "/Messages.json")
                    .headers(headers -> headers.setBasicAuth(twilioAccountSid, twilioAuthToken))
                    .contentType(MediaType.APPLICATION_FORM_URLENCODED)
                    .body(form)
                    .retrieve()
                    .toBodilessEntity();
            entry.setStatus(NotificationStatus.SENT);
            notificationLogRepository.save(entry);
            log.info("Caregiver SMS SENT for alert {} (recipient ending {})", alert.getId(), lastDigits(recipient));
            return NotificationStatus.SENT;
        } catch (Exception ex) {
            entry.setStatus(NotificationStatus.FAILED);
            entry.setErrorMessage(truncate("Twilio SMS failed: " + ex.getMessage(), 500));
            notificationLogRepository.save(entry);
            log.warn("Caregiver SMS FAILED for alert {}: {}", alert.getId(), ex.getMessage());
            return NotificationStatus.FAILED;
        }
    }

    private NotificationStatus sendWebhook(AlertEntity alert, NotificationLogEntity entry) {
        try {
            restClient.post()
                    .uri(webhookUrl)
                    .body(Map.of(
                            "alertId", alert.getId(),
                            "deviceId", alert.getDeviceId(),
                            "category", alert.getAlertCategory().name(),
                            "riskLevel", alert.getRiskLevel().name(),
                            "description", alert.getEventDescription(),
                            "recipient", recipient,
                            "timestamp", alert.getCreatedAt().toString()
                    ))
                    .retrieve()
                    .toBodilessEntity();
            entry.setStatus(NotificationStatus.SENT);
            notificationLogRepository.save(entry);
            return NotificationStatus.SENT;
        } catch (Exception ex) {
            entry.setStatus(NotificationStatus.FAILED);
            entry.setErrorMessage(truncate(ex.getMessage(), 500));
            notificationLogRepository.save(entry);
            log.warn("Caregiver webhook notification failed for alert {}: {}", alert.getId(), ex.getMessage());
            return NotificationStatus.FAILED;
        }
    }

    private NotificationStatus persistNotConfigured(NotificationLogEntity entry, AlertEntity alert, String reason) {
        entry.setStatus(NotificationStatus.NOT_CONFIGURED);
        entry.setErrorMessage(truncate(reason, 500));
        notificationLogRepository.save(entry);
        log.info("Caregiver notification NOT_CONFIGURED for alert {} ({})", alert.getId(), alert.getAlertCategory());
        return NotificationStatus.NOT_CONFIGURED;
    }

    private String buildSmsBody(AlertEntity alert) {
        String temp = formatNumber(alert.getTemperatureAtDetection(), "%.1f C");
        String humidity = formatNumber(alert.getHumidityAtDetection(), "%.0f%% RH");
        String ambient = (temp == null && humidity == null)
                ? "Ambient T/RH unavailable."
                : "Ambient air: " + (temp != null ? temp : "T unavailable")
                  + ", " + (humidity != null ? humidity : "RH unavailable") + ".";
        String body = "SURAKSHA-X: Confirmed fall on " + alert.getDeviceId()
                + " at " + alert.getCreatedAt() + ". " + ambient
                + " Prototype alert, not a certified medical/safety device. Check the wearer now.";
        return truncate(body, 480);
    }

    private String formatNumber(Double value, String format) {
        if (value == null || Double.isNaN(value) || Double.isInfinite(value)) {
            return null;
        }
        return String.format(format, value);
    }

    private boolean isAllowedRecipient(String candidate) {
        String digits = candidate.replaceAll("[^0-9]", "");
        return digits.endsWith(ALLOWED_RECIPIENT_DIGITS);
    }

    private String lastDigits(String number) {
        String digits = number.replaceAll("[^0-9]", "");
        return digits.length() <= 4 ? "****" : digits.substring(digits.length() - 4);
    }

    private String truncate(String value, int max) {
        if (value == null) {
            return null;
        }
        return value.length() > max ? value.substring(0, max) : value;
    }
}
