package com.lms.borrow.config;

import com.lms.common.constant.Constants;
import com.lms.common.config.InternalAuthProperties;
import com.lms.common.service.InternalAuthService;
import com.lms.common.trace.RequestTraceContext;
import feign.RequestInterceptor;
import feign.RequestTemplate;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpHeaders;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;

@Configuration
public class FeignForwardingConfig {

    private static final String INTERNAL_PATH_PREFIX = "/internal/";

    @Bean
    public RequestInterceptor authForwardingRequestInterceptor(InternalAuthService internalAuthService,
                                                               InternalAuthProperties internalAuthProperties) {
        return template -> {
            String requestId = null;
            var requestAttributes = RequestContextHolder.getRequestAttributes();
            if (requestAttributes instanceof ServletRequestAttributes servletAttributes) {
                String authorization = servletAttributes.getRequest().getHeader(HttpHeaders.AUTHORIZATION);
                if (authorization != null && !authorization.isBlank()) {
                    template.header(HttpHeaders.AUTHORIZATION, authorization);
                }

                requestId = servletAttributes.getRequest().getHeader(Constants.Trace.REQUEST_ID_HEADER);
            }

            if (requestId == null || requestId.isBlank()) {
                requestId = RequestTraceContext.normalizeOrCreate(null);
            }
            template.header(Constants.Trace.REQUEST_ID_HEADER, requestId);

            if (internalAuthService.canSign() && isInternalRequest(template)) {
                String timestamp = internalAuthService.createTimestamp();
                String path = template.path();
                template.header(InternalAuthService.HEADER_SERVICE, internalAuthProperties.getServiceName());
                template.header(InternalAuthService.HEADER_TIMESTAMP, timestamp);
                template.header(InternalAuthService.HEADER_SIGNATURE,
                        internalAuthService.sign(internalAuthProperties.getServiceName(), template.method(), path, timestamp));
            }
        };
    }

    private boolean isInternalRequest(RequestTemplate template) {
        String path = template.path();
        return path != null && path.startsWith(INTERNAL_PATH_PREFIX);
    }
}
