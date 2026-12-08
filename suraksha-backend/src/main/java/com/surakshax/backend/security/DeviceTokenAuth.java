package com.surakshax.backend.security;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;

@Component
public class DeviceTokenAuth {

    public static final String HEADER = "X-Device-Token";

    private static final Logger log = LoggerFactory.getLogger(DeviceTokenAuth.class);

    private final byte[] expectedHash;

    public DeviceTokenAuth(@Value("${suraksha.device.token:}") String configuredToken) {
        boolean configured = isUsable(configuredToken);
        this.expectedHash = configured ? sha256(configuredToken.trim()) : null;
        if (!configured) {
            log.warn("SURAKSHA_DEVICE_TOKEN is missing, too short, or a placeholder; "
                    + "device ingestion and command polling are disabled.");
        }
    }

    private static boolean isUsable(String token) {
        if (token == null || token.isBlank()) {
            return false;
        }
        String value = token.trim();
        return value.length() >= 32
                && !value.startsWith("change_me")
                && !value.startsWith("PASTE_");
    }

    public boolean isAuthorized(String presentedToken) {
        if (expectedHash == null || presentedToken == null || presentedToken.isBlank()) {
            return false;
        }
        return MessageDigest.isEqual(expectedHash, sha256(presentedToken.trim()));
    }

    public boolean isConfigured() {
        return expectedHash != null;
    }

    private static byte[] sha256(String value) {
        try {
            return MessageDigest.getInstance("SHA-256").digest(value.getBytes(StandardCharsets.UTF_8));
        } catch (NoSuchAlgorithmException ex) {
            throw new IllegalStateException("SHA-256 unavailable", ex);
        }
    }
}
