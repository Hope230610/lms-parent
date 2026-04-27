package com.lms.gateway.filter;

import com.auth0.jwt.exceptions.JWTVerificationException;
import com.auth0.jwt.interfaces.DecodedJWT;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.lms.common.constant.Constants;
import com.lms.common.service.JwtService;
import com.lms.gateway.config.JwtProperties;
import lombok.extern.slf4j.Slf4j;
import org.springframework.cloud.gateway.filter.GatewayFilterChain;
import org.springframework.cloud.gateway.filter.GlobalFilter;
import org.springframework.core.Ordered;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.server.reactive.ServerHttpRequest;
import org.springframework.http.server.reactive.ServerHttpResponse;
import org.springframework.stereotype.Component;
import org.springframework.util.AntPathMatcher;
import org.springframework.util.PathMatcher;
import org.springframework.web.server.ServerWebExchange;
import org.springframework.data.redis.core.ReactiveStringRedisTemplate;
import reactor.core.publisher.Mono;

import java.util.List;

/**
 * JWT authentication filter
 * Validates token and adds user info headers for downstream services
 */
@Slf4j
@Component
public class JwtAuthenticationFilter implements GlobalFilter, Ordered {

    private final PathMatcher pathMatcher = new AntPathMatcher();

    private final JwtService jwtService;
    private final ReactiveStringRedisTemplate redisTemplate;
    private final ObjectMapper objectMapper;
    private final JwtProperties jwtProperties;

    public JwtAuthenticationFilter(JwtService jwtService, ReactiveStringRedisTemplate redisTemplate,
                                   ObjectMapper objectMapper, JwtProperties jwtProperties) {
        this.jwtService = jwtService;
        this.redisTemplate = redisTemplate;
        this.objectMapper = objectMapper;
        this.jwtProperties = jwtProperties;
    }

    @Override
    public Mono<Void> filter(ServerWebExchange exchange, GatewayFilterChain chain) {
        ServerHttpRequest request = exchange.getRequest();
        String path = request.getURI().getPath();
        String requestId = request.getHeaders().getFirst(Constants.Trace.REQUEST_ID_HEADER);

        log.debug("JWT filter processing path: {}, requestId={}", path, requestId);
        log.debug("publicPaths: {}, bypassPaths: {}",
                jwtProperties.getPublicPaths(), jwtProperties.getBypassPaths());

        // Check if path is public
        if (isPublicPath(path)) {
            log.debug("Path {} is public, skipping JWT validation", path);
            return chain.filter(exchange);
        }

        // Legacy fallback routes are still authenticated by LibraryMS itself.
        if (isBypassPath(path)) {
            log.debug("Skipping gateway JWT validation for legacy path: {}", path);
            return chain.filter(exchange);
        }

        // Get token from Authorization header
        String token = getToken(request);
        if (token == null || token.isEmpty()) {
            log.warn("No token found for path: {}, requestId={}", path, requestId);
            return unauthorized(exchange.getResponse(), "Missing authentication token");
        }

        // Validate token
        try {
            DecodedJWT jwt = jwtService.verify(token);

            // Check if token is expired
            if (jwt.getExpiresAt() != null && jwt.getExpiresAt().before(new java.util.Date())) {
                log.warn("Token expired for path: {}, requestId={}", path, requestId);
                return unauthorized(exchange.getResponse(), "Unauthorized");
            }

            // Extract user info
            Long userId = jwt.getClaim("userId").asLong();
            String username = jwt.getClaim("username").asString();
            String role = jwt.getClaim("role").asString();
            String jti = jwt.getId();

            if (userId == null || jti == null || jti.isBlank()) {
                log.warn("Invalid token - missing userId for path: {}, requestId={}", path, requestId);
                return unauthorized(exchange.getResponse(), "Unauthorized");
            }

            return redisTemplate.hasKey(sessionKey(jti))
                    .flatMap(hasSession -> {
                        if (!Boolean.TRUE.equals(hasSession)) {
                            log.warn("Token session revoked for path: {}, requestId={}", path, requestId);
                            return unauthorized(exchange.getResponse(), "Unauthorized");
                        }

                        ServerHttpRequest.Builder builder = request.mutate();
                        builder.headers(headers -> {
                            headers.remove("X-User-Id");
                            headers.remove("X-Username");
                            headers.remove("X-User-Role");
                        });
                        builder.header("X-User-Id", userId.toString());
                        if (username != null) {
                            builder.header("X-Username", username);
                        }
                        if (role != null) {
                            builder.header("X-User-Role", role);
                        }

                        log.debug("Token validated for user: {}, role: {}, requestId={}", username, role, requestId);
                        return chain.filter(exchange.mutate().request(builder.build()).build());
                    });

        } catch (JWTVerificationException e) {
            log.warn("Token verification failed for path: {}, requestId={}", path, requestId);
            return unauthorized(exchange.getResponse(), "Unauthorized");
        } catch (Exception e) {
            log.error("Unexpected error during token validation for path: {}, requestId={}", path, requestId, e);
            return unauthorized(exchange.getResponse(), "Unauthorized");
        }
    }

    private boolean isPublicPath(String path) {
        List<String> publicPaths = jwtProperties.getPublicPaths();
        if (publicPaths == null || publicPaths.isEmpty()) {
            return false;
        }
        return publicPaths.stream()
                .anyMatch(publicPath -> pathMatcher.match(publicPath, path));
    }

    private boolean isBypassPath(String path) {
        List<String> bypassPaths = jwtProperties.getBypassPaths();
        if (bypassPaths == null || bypassPaths.isEmpty()) {
            return false;
        }
        return bypassPaths.stream()
                .anyMatch(bypassPath -> pathMatcher.match(bypassPath, path));
    }

    private String getToken(ServerHttpRequest request) {
        String bearerToken = request.getHeaders().getFirst("Authorization");
        if (bearerToken != null && bearerToken.startsWith("Bearer ")) {
            return bearerToken.substring(7);
        }
        return null;
    }

    private Mono<Void> unauthorized(ServerHttpResponse response, String message) {
        response.setStatusCode(HttpStatus.UNAUTHORIZED);
        response.getHeaders().setContentType(MediaType.APPLICATION_JSON);
        byte[] bodyBytes;
        try {
            bodyBytes = objectMapper.writeValueAsBytes(java.util.Map.of("code", 401, "msg", message));
        } catch (Exception e) {
            bodyBytes = "{\"code\":401,\"msg\":\"Unauthorized\"}".getBytes(java.nio.charset.StandardCharsets.UTF_8);
        }
        return response.writeWith(Mono.just(response.bufferFactory().wrap(bodyBytes)));
    }

    private String sessionKey(String jti) {
        return "jwt:session:" + jti;
    }

    @Override
    public int getOrder() {
        return 2;
    }
}
