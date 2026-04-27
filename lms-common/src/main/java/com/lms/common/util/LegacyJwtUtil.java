package com.lms.common.util;

import com.auth0.jwt.JWT;
import com.auth0.jwt.algorithms.Algorithm;

import java.util.Map;

/**
 * Transitional helper for validating legacy LibraryMS JWT tokens.
 */
public final class LegacyJwtUtil {

    private LegacyJwtUtil() {
    }

    public static LegacyJwtClaims parseClaims(String token, String secret) {
        Map<String, Object> claims = JWT.require(Algorithm.HMAC256(secret))
                .build()
                .verify(token)
                .getClaim("claims")
                .asMap();

        if (claims == null || claims.isEmpty()) {
            return null;
        }

        return new LegacyJwtClaims(
                asLong(claims.get("userId")),
                asString(claims.get("username")),
                asString(claims.get("role"))
        );
    }

    private static Long asLong(Object value) {
        if (value instanceof Integer integer) {
            return integer.longValue();
        }
        if (value instanceof Long longValue) {
            return longValue;
        }
        if (value instanceof String stringValue && !stringValue.isBlank()) {
            try {
                return Long.parseLong(stringValue);
            } catch (NumberFormatException ignored) {
                return null;
            }
        }
        return null;
    }

    private static String asString(Object value) {
        return value == null ? null : String.valueOf(value);
    }

    public record LegacyJwtClaims(Long userId, String username, String role) {
    }
}
