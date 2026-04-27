package com.lms.common.security;

import com.lms.common.service.InternalAuthService;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;

public class InternalRequestAuthenticationFilter extends OncePerRequestFilter {

    private static final String INTERNAL_PATH_PREFIX = "/internal/";

    private final InternalAuthService internalAuthService;

    public InternalRequestAuthenticationFilter(InternalAuthService internalAuthService) {
        this.internalAuthService = internalAuthService;
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain filterChain)
            throws ServletException, IOException {
        if (!internalAuthService.isEnabled() || !isInternalPath(request.getRequestURI())) {
            filterChain.doFilter(request, response);
            return;
        }

        String callerService = request.getHeader(InternalAuthService.HEADER_SERVICE);
        String timestamp = request.getHeader(InternalAuthService.HEADER_TIMESTAMP);
        String signature = request.getHeader(InternalAuthService.HEADER_SIGNATURE);

        if (internalAuthService.verify(callerService, request.getMethod(), request.getRequestURI(), timestamp, signature)) {
            Authentication current = SecurityContextHolder.getContext().getAuthentication();
            if (current == null) {
                UsernamePasswordAuthenticationToken authentication = new UsernamePasswordAuthenticationToken(
                        InternalAuthService.SYSTEM_OPERATOR_ID,
                        null,
                        List.of(new SimpleGrantedAuthority(InternalAuthService.INTERNAL_ROLE))
                );
                authentication.setDetails(callerService);
                SecurityContextHolder.getContext().setAuthentication(authentication);
            } else if (current.getAuthorities().stream().noneMatch(a -> InternalAuthService.INTERNAL_ROLE.equals(a.getAuthority()))) {
                List<SimpleGrantedAuthority> authorities = new ArrayList<>();
                current.getAuthorities().forEach(a -> authorities.add(new SimpleGrantedAuthority(a.getAuthority())));
                authorities.add(new SimpleGrantedAuthority(InternalAuthService.INTERNAL_ROLE));

                UsernamePasswordAuthenticationToken authentication = new UsernamePasswordAuthenticationToken(
                        current.getPrincipal(),
                        current.getCredentials(),
                        authorities
                );
                authentication.setDetails(callerService);
                SecurityContextHolder.getContext().setAuthentication(authentication);
            }
        }

        filterChain.doFilter(request, response);
    }

    private boolean isInternalPath(String path) {
        return path != null && path.startsWith(INTERNAL_PATH_PREFIX);
    }
}
