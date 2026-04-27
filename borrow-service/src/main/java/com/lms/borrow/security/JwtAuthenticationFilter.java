package com.lms.borrow.security;

import com.auth0.jwt.interfaces.DecodedJWT;
import com.lms.common.service.JwtService;
import com.lms.common.util.LegacyJwtUtil;
import com.lms.common.util.LegacyRedisKeyUtil;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.web.authentication.WebAuthenticationDetailsSource;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.util.List;

@Component
public class JwtAuthenticationFilter extends OncePerRequestFilter {

    @Value("${legacy.jwt.secret:star-user}")
    private String legacyJwtSecret;

    private final JwtService jwtService;
    private final StringRedisTemplate redisTemplate;

    public JwtAuthenticationFilter(JwtService jwtService, StringRedisTemplate redisTemplate) {
        this.jwtService = jwtService;
        this.redisTemplate = redisTemplate;
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain filterChain)
            throws ServletException, IOException {
        String token = resolveToken(request);
        if (token != null && SecurityContextHolder.getContext().getAuthentication() == null) {
            try {
                if (!authenticateNewToken(token, request)) {
                    authenticateLegacyToken(token, request);
                }
            } catch (Exception ignored) {
            }
        }
        filterChain.doFilter(request, response);
    }

    private boolean authenticateNewToken(String token, HttpServletRequest request) {
        try {
            DecodedJWT jwt = jwtService.verify(token);
            String jti = jwt.getId();
            if (jti == null || jti.isBlank() || !Boolean.TRUE.equals(redisTemplate.hasKey(sessionKey(jti)))) {
                return false;
            }

            Long userId = jwt.getClaim("userId").asLong();
            String role = jwt.getClaim("role").asString();
            if (userId == null) {
                return false;
            }

            setAuthentication(userId, role, request);
            return true;
        } catch (Exception ignored) {
            return false;
        }
    }

    private boolean authenticateLegacyToken(String token, HttpServletRequest request) {
        try {
            if (Boolean.TRUE.equals(redisTemplate.hasKey(LegacyRedisKeyUtil.tokenBlacklistKey(token)))) {
                return false;
            }

            LegacyJwtUtil.LegacyJwtClaims claims = LegacyJwtUtil.parseClaims(token, legacyJwtSecret);
            if (claims == null || claims.userId() == null) {
                return false;
            }

            String storedToken = redisTemplate.opsForValue().get(LegacyRedisKeyUtil.loginTokenKey(claims.userId()));
            if (!token.equals(storedToken)) {
                return false;
            }

            setAuthentication(claims.userId(), claims.role(), request);
            return true;
        } catch (Exception ignored) {
            return false;
        }
    }

    private void setAuthentication(Long userId, String role, HttpServletRequest request) {
        List<SimpleGrantedAuthority> authorities = role == null
                ? List.of()
                : List.of(new SimpleGrantedAuthority(role.startsWith("ROLE_") ? role : "ROLE_" + role));
        var authentication = new UsernamePasswordAuthenticationToken(userId, null, authorities);
        authentication.setDetails(new WebAuthenticationDetailsSource().buildDetails(request));
        SecurityContextHolder.getContext().setAuthentication(authentication);
    }

    private String resolveToken(HttpServletRequest request) {
        String bearerToken = request.getHeader("Authorization");
        if (bearerToken != null && bearerToken.startsWith("Bearer ")) {
            return bearerToken.substring(7);
        }
        return null;
    }

    private String sessionKey(String jti) {
        return "jwt:session:" + jti;
    }
}
