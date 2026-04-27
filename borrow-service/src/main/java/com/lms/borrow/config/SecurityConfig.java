package com.lms.borrow.config;

import com.lms.borrow.security.JwtAuthenticationFilter;
import com.lms.common.security.InternalRequestAuthenticationFilter;
import com.lms.common.service.InternalAuthService;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.UsernamePasswordAuthenticationFilter;

/**
 * Security configuration for borrow service
 */
@Configuration
@EnableWebSecurity
@EnableMethodSecurity
public class SecurityConfig {

    @Bean
    public SecurityFilterChain filterChain(HttpSecurity http,
                                           JwtAuthenticationFilter jwtAuthenticationFilter,
                                           InternalAuthService internalAuthService) throws Exception {
        http
                .csrf(AbstractHttpConfigurer::disable)
                .httpBasic(AbstractHttpConfigurer::disable)
                .formLogin(AbstractHttpConfigurer::disable)
                .sessionManagement(session -> session.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                .authorizeHttpRequests(auth -> auth
                        // Allow public endpoints
                        .requestMatchers("/swagger-ui/**", "/v3/api-docs/**", "/doc.html",
                                "/actuator/health", "/actuator/health/**", "/actuator/info").permitAll()
                        // Allow internal endpoints (authenticated via InternalRequestAuthenticationFilter)
                        .requestMatchers("/internal/**").permitAll()
                        // All other requests require authentication
                        .anyRequest().authenticated()
                );

        http.addFilterBefore(jwtAuthenticationFilter, UsernamePasswordAuthenticationFilter.class);
        http.addFilterAfter(new InternalRequestAuthenticationFilter(internalAuthService), JwtAuthenticationFilter.class);

        return http.build();
    }
}
