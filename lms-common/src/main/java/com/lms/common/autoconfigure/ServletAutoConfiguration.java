package com.lms.common.autoconfigure;

import com.lms.common.trace.RequestTracingFilter;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnWebApplication;
import org.springframework.boot.web.servlet.FilterRegistrationBean;
import org.springframework.context.annotation.Bean;
import org.springframework.core.Ordered;

import static org.springframework.boot.autoconfigure.condition.ConditionalOnWebApplication.Type.SERVLET;

@AutoConfiguration
@ConditionalOnWebApplication(type = SERVLET)
public class ServletAutoConfiguration {

    @Bean
    @ConditionalOnMissingBean(RequestTracingFilter.class)
    public FilterRegistrationBean<RequestTracingFilter> requestTracingFilterRegistration() {
        FilterRegistrationBean<RequestTracingFilter> registration = new FilterRegistrationBean<>(new RequestTracingFilter());
        registration.setName("requestTracingFilter");
        registration.setOrder(Ordered.HIGHEST_PRECEDENCE);
        return registration;
    }
}
