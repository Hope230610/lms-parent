package com.lms.common.util;

import com.auth0.jwt.JWT;
import com.auth0.jwt.algorithms.Algorithm;
import com.auth0.jwt.exceptions.JWTVerificationException;
import com.auth0.jwt.interfaces.DecodedJWT;
import com.auth0.jwt.interfaces.JWTVerifier;
import com.lms.common.service.JwtService;

import java.util.Date;

/**
 * JWT utility class
 */
public class JwtUtil {

    private static final long DEFAULT_EXPIRE_TIME = 7200000L;

    private static volatile JwtService jwtService;

    public static void setJwtService(JwtService jwtService) {
        JwtUtil.jwtService = jwtService;
    }

    /**
     * Generate JWT token
     *
     * @param userId   User ID
     * @param username Username
     * @param role     User role
     * @return JWT token string
     */
    public static String generateToken(Long userId, String username, String role) {
        return generateToken(userId, username, role, DEFAULT_EXPIRE_TIME);
    }

    /**
     * Generate JWT token with custom expiration
     *
     * @param userId      User ID
     * @param username    Username
     * @param role        User role
     * @param expireTime  Expiration time in milliseconds
     * @return JWT token string
     */
    public static String generateToken(Long userId, String username, String role, long expireTime) {
        JwtService service = jwtService;
        if (service != null) {
            return service.generateToken(userId, username, role, expireTime);
        }
        Date expireDate = new Date(System.currentTimeMillis() + expireTime);

        return JWT.create()
                .withClaim("userId", userId)
                .withClaim("username", username)
                .withClaim("role", role)
                .withExpiresAt(expireDate)
                .sign(Algorithm.HMAC256(resolveSecret()));
    }

    /**
     * Verify and decode JWT token
     *
     * @param token JWT token string
     * @return DecodedJWT
     * @throws JWTVerificationException if token is invalid
     */
    public static DecodedJWT verify(String token) throws JWTVerificationException {
        JwtService service = jwtService;
        if (service != null) {
            return service.verify(token);
        }
        JWTVerifier verifier = JWT.require(Algorithm.HMAC256(resolveSecret())).build();
        return verifier.verify(token);
    }

    /**
     * Get user ID from token
     *
     * @param token JWT token string
     * @return User ID
     */
    public static Long getUserId(String token) {
        try {
            JwtService service = jwtService;
            if (service != null) {
                return service.getUserId(token);
            }
            return verify(token).getClaim("userId").asLong();
        } catch (Exception e) {
            return null;
        }
    }

    /**
     * Get username from token
     *
     * @param token JWT token string
     * @return Username
     */
    public static String getUsername(String token) {
        try {
            JwtService service = jwtService;
            if (service != null) {
                return service.getUsername(token);
            }
            return verify(token).getClaim("username").asString();
        } catch (Exception e) {
            return null;
        }
    }

    /**
     * Get role from token
     *
     * @param token JWT token string
     * @return User role
     */
    public static String getRole(String token) {
        try {
            JwtService service = jwtService;
            if (service != null) {
                return service.getRole(token);
            }
            return verify(token).getClaim("role").asString();
        } catch (Exception e) {
            return null;
        }
    }

    /**
     * Check if token is expired
     *
     * @param token JWT token string
     * @return true if expired, false otherwise
     */
    public static boolean isTokenExpired(String token) {
        try {
            return verify(token).getExpiresAt().before(new Date());
        } catch (Exception e) {
            return true;
        }
    }

    /**
     * Validate token
     *
     * @param token JWT token string
     * @return true if valid, false otherwise
     */
    public static boolean validateToken(String token) {
        try {
            verify(token);
            return true;
        } catch (Exception e) {
            return false;
        }
    }

    private static String resolveSecret() {
        String secret = System.getProperty("jwt.secret");
        if (secret == null || secret.isBlank()) {
            secret = System.getenv("JWT_SECRET");
        }
        if (secret == null || secret.isBlank()) {
            throw new IllegalStateException("JWT secret is not configured");
        }
        return secret;
    }
}
