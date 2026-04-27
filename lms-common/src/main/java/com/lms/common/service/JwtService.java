package com.lms.common.service;

import com.auth0.jwt.JWT;
import com.auth0.jwt.algorithms.Algorithm;
import com.auth0.jwt.exceptions.JWTVerificationException;
import com.auth0.jwt.interfaces.DecodedJWT;
import com.auth0.jwt.interfaces.JWTVerifier;
import com.lms.common.config.JwtProperties;

import java.time.Duration;
import java.util.Date;
import java.util.UUID;

public class JwtService {

    private final JwtProperties properties;

    public JwtService(JwtProperties properties) {
        this.properties = properties;
    }

    public String generateToken(Long userId, String username, String role) {
        Duration expiration = properties.getExpiration();
        long expireMillis = expiration == null ? 7200000L : expiration.toMillis();
        return generateToken(userId, username, role, expireMillis);
    }

    public String generateToken(Long userId, String username, String role, long expireMillis) {
        Date expireAt = new Date(System.currentTimeMillis() + expireMillis);
        String jti = UUID.randomUUID().toString();

        var builder = JWT.create()
                .withJWTId(jti)
                .withClaim("userId", userId)
                .withClaim("username", username)
                .withClaim("role", role)
                .withExpiresAt(expireAt);

        String issuer = properties.getIssuer();
        if (issuer != null && !issuer.isBlank()) {
            builder.withIssuer(issuer);
        }

        return builder.sign(algorithm());
    }

    public DecodedJWT verify(String token) throws JWTVerificationException {
        return verifier().verify(token);
    }

    public boolean validateToken(String token) {
        try {
            verify(token);
            return true;
        } catch (Exception e) {
            return false;
        }
    }

    public Long getUserId(String token) {
        try {
            return verify(token).getClaim("userId").asLong();
        } catch (Exception e) {
            return null;
        }
    }

    public String getUsername(String token) {
        try {
            return verify(token).getClaim("username").asString();
        } catch (Exception e) {
            return null;
        }
    }

    public String getRole(String token) {
        try {
            return verify(token).getClaim("role").asString();
        } catch (Exception e) {
            return null;
        }
    }

    public String getJti(String token) {
        try {
            return verify(token).getId();
        } catch (Exception e) {
            return null;
        }
    }

    private Algorithm algorithm() {
        return Algorithm.HMAC256(properties.getSecret());
    }

    private JWTVerifier verifier() {
        var builder = JWT.require(algorithm());
        String issuer = properties.getIssuer();
        if (issuer != null && !issuer.isBlank()) {
            builder.withIssuer(issuer);
        }
        return builder.build();
    }
}
