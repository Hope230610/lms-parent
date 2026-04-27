package com.lms.common.autoconfigure;

import com.lms.common.config.InternalAuthProperties;
import com.lms.common.config.JwtProperties;
import com.lms.common.exception.GlobalExceptionHandler;
import com.lms.common.service.InternalAuthService;
import com.lms.common.service.JwtService;
import com.lms.common.util.JwtUtil;
import org.springframework.beans.factory.InitializingBean;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;

@AutoConfiguration
@EnableConfigurationProperties({JwtProperties.class, InternalAuthProperties.class})
public class CommonAutoConfiguration {

    @Bean
    public JwtService jwtService(JwtProperties properties) {
        return new JwtService(properties);
    }

    @Bean
    public InitializingBean jwtUtilInitializer(JwtService jwtService) {
        return () -> JwtUtil.setJwtService(jwtService);
    }

    @Bean
    public InternalAuthService internalAuthService(InternalAuthProperties properties) {
        return new InternalAuthService(properties);
    }

    @Bean
    public GlobalExceptionHandler globalExceptionHandler() {
        return new GlobalExceptionHandler();
    }
}
