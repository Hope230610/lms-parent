package com.lms.borrow.config;

import com.lms.common.constant.Constants;
import com.lms.common.config.InternalAuthProperties;
import com.lms.common.service.InternalAuthService;
import feign.RequestInterceptor;
import feign.RequestTemplate;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpHeaders;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;

import java.util.Collection;

import static org.assertj.core.api.Assertions.assertThat;

class FeignForwardingConfigTest {

    private final FeignForwardingConfig config = new FeignForwardingConfig();

    @AfterEach
    void clearRequestContext() {
        RequestContextHolder.resetRequestAttributes();
    }

    @Test
    void forwardsAuthorizationAndSignsInternalRequest() {
        InternalAuthProperties properties = internalAuthProperties();
        InternalAuthService internalAuthService = new InternalAuthService(properties);

        MockHttpServletRequest request = new MockHttpServletRequest();
        request.addHeader(HttpHeaders.AUTHORIZATION, "Bearer user-token");
        request.addHeader(Constants.Trace.REQUEST_ID_HEADER, "request-123");
        RequestContextHolder.setRequestAttributes(new ServletRequestAttributes(request));

        RequestTemplate template = new RequestTemplate();
        template.method("GET");
        template.uri("/internal/users/7/borrow-profile");

        RequestInterceptor interceptor = config.authForwardingRequestInterceptor(internalAuthService, properties);
        interceptor.apply(template);

        assertThat(singleHeader(template, HttpHeaders.AUTHORIZATION)).isEqualTo("Bearer user-token");
        assertThat(singleHeader(template, Constants.Trace.REQUEST_ID_HEADER)).isEqualTo("request-123");
        assertThat(singleHeader(template, InternalAuthService.HEADER_SERVICE)).isEqualTo("borrow-service");
        assertThat(singleHeader(template, InternalAuthService.HEADER_TIMESTAMP)).isNotBlank();
        assertThat(singleHeader(template, InternalAuthService.HEADER_SIGNATURE)).isNotBlank();
        assertThat(internalAuthService.verify(
                singleHeader(template, InternalAuthService.HEADER_SERVICE),
                template.method(),
                template.path(),
                singleHeader(template, InternalAuthService.HEADER_TIMESTAMP),
                singleHeader(template, InternalAuthService.HEADER_SIGNATURE)
        )).isTrue();
    }

    @Test
    void signsInternalRequestWithoutServletRequestContext() {
        InternalAuthProperties properties = internalAuthProperties();
        InternalAuthService internalAuthService = new InternalAuthService(properties);

        RequestTemplate template = new RequestTemplate();
        template.method("POST");
        template.uri("/internal/inventory/borrow/reserve");

        RequestInterceptor interceptor = config.authForwardingRequestInterceptor(internalAuthService, properties);
        interceptor.apply(template);

        assertThat(template.headers()).doesNotContainKey(HttpHeaders.AUTHORIZATION);
        assertThat(singleHeader(template, Constants.Trace.REQUEST_ID_HEADER)).isNotBlank();
        assertThat(singleHeader(template, InternalAuthService.HEADER_SERVICE)).isEqualTo("borrow-service");
        assertThat(internalAuthService.verify(
                singleHeader(template, InternalAuthService.HEADER_SERVICE),
                template.method(),
                template.path(),
                singleHeader(template, InternalAuthService.HEADER_TIMESTAMP),
                singleHeader(template, InternalAuthService.HEADER_SIGNATURE)
        )).isTrue();
    }

    private InternalAuthProperties internalAuthProperties() {
        InternalAuthProperties properties = new InternalAuthProperties();
        properties.setServiceName("borrow-service");
        properties.setSecret("internal-test-secret");
        properties.setMaxSkewSeconds(300);
        return properties;
    }

    private String singleHeader(RequestTemplate template, String name) {
        Collection<String> values = template.headers().get(name);
        assertThat(values).isNotNull();
        assertThat(values).hasSize(1);
        return values.iterator().next();
    }
}
