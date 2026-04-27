package com.lms.common.util;

/**
 * Transitional Redis key helpers for legacy LibraryMS compatibility.
 */
public final class LegacyRedisKeyUtil {

    private static final String LOGIN_TOKEN_PREFIX = "login:token:";
    private static final String TOKEN_BLACKLIST_PREFIX = "token:blacklist:";

    private LegacyRedisKeyUtil() {
    }

    public static String loginTokenKey(Long userId) {
        return LOGIN_TOKEN_PREFIX + userId;
    }

    public static String tokenBlacklistKey(String token) {
        return TOKEN_BLACKLIST_PREFIX + token;
    }
}
