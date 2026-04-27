package com.lms.common.service;

import com.lms.common.config.InternalAuthProperties;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.Instant;
import java.util.Base64;

public class InternalAuthService {

    public static final String HEADER_SERVICE = "X-Internal-Service";
    public static final String HEADER_TIMESTAMP = "X-Internal-Timestamp";
    public static final String HEADER_SIGNATURE = "X-Internal-Signature";
    public static final String INTERNAL_ROLE = "ROLE_INTERNAL";
    public static final long SYSTEM_OPERATOR_ID = 0L;

    private final InternalAuthProperties properties;

    public InternalAuthService(InternalAuthProperties properties) {
        this.properties = properties;
    }

    public boolean isEnabled() {
        return properties.isEnabled()
                && hasText(properties.getSecret());
    }

    public boolean canSign() {
        return isEnabled() && hasText(properties.getServiceName());
    }

    public String createTimestamp() {
        return String.valueOf(Instant.now().getEpochSecond());
    }

    public String sign(String callerService, String method, String path, String timestamp) {
        if (!isEnabled()) {
            throw new IllegalStateException("Internal auth is not enabled");
        }
        return hmacSha256(canonicalPayload(callerService, method, path, timestamp));
    }

    public boolean verify(String callerService, String method, String path, String timestamp, String signature) {
        if (!isEnabled() || !hasText(callerService) || !hasText(timestamp) || !hasText(signature)) {
            return false;
        }
        long issuedAt;
        try {
            issuedAt = Long.parseLong(timestamp);
        } catch (NumberFormatException ex) {
            return false;
        }

        long now = Instant.now().getEpochSecond();
        if (Math.abs(now - issuedAt) > Math.max(0, properties.getMaxSkewSeconds())) {
            return false;
        }

        String expected = sign(callerService, method, path, timestamp);
        return MessageDigest.isEqual(
                expected.getBytes(StandardCharsets.UTF_8),
                signature.getBytes(StandardCharsets.UTF_8)
        );
    }

    private String canonicalPayload(String callerService, String method, String path, String timestamp) {
        return safe(callerService) + "\n"
                + safe(method).toUpperCase() + "\n"
                + canonicalPath(path) + "\n"
                + safe(timestamp);
    }

    private String canonicalPath(String path) {
        if (!hasText(path)) {
            return "/";
        }
        int queryIndex = path.indexOf('?');
        String normalized = queryIndex >= 0 ? path.substring(0, queryIndex) : path;
        return normalized.isBlank() ? "/" : normalized;
    }

    private String hmacSha256(String payload) {
        try {
            Mac mac = Mac.getInstance("HmacSHA256");
            mac.init(new SecretKeySpec(properties.getSecret().getBytes(StandardCharsets.UTF_8), "HmacSHA256"));
            return Base64.getEncoder().encodeToString(mac.doFinal(payload.getBytes(StandardCharsets.UTF_8)));
        } catch (Exception ex) {
            throw new IllegalStateException("Failed to sign internal request", ex);
        }
    }

    private boolean hasText(String value) {
        return value != null && !value.isBlank();
    }

    private String safe(String value) {
        return value == null ? "" : value.trim();
    }
}
