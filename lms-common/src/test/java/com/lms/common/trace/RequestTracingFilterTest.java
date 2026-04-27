package com.lms.common.trace;

import com.lms.common.constant.Constants;
import jakarta.servlet.FilterChain;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;

import java.io.IOException;
import java.util.concurrent.atomic.AtomicReference;

import static org.assertj.core.api.Assertions.assertThat;

class RequestTracingFilterTest {

    private final RequestTracingFilter filter = new RequestTracingFilter();

    @AfterEach
    void clearTraceContext() {
        RequestTraceContext.clear();
    }

    @Test
    void generatesRequestIdAndCleansUpMdc() throws Exception {
        MockHttpServletRequest request = new MockHttpServletRequest("GET", "/books/list");
        MockHttpServletResponse response = new MockHttpServletResponse();
        AtomicReference<String> requestIdSeenInChain = new AtomicReference<>();

        filter.doFilter(request, response, captureRequestId(requestIdSeenInChain));

        assertThat(requestIdSeenInChain.get()).isNotBlank();
        assertThat(request.getAttribute(RequestTraceContext.REQUEST_ID_ATTRIBUTE)).isEqualTo(requestIdSeenInChain.get());
        assertThat(response.getHeader(Constants.Trace.REQUEST_ID_HEADER)).isEqualTo(requestIdSeenInChain.get());
        assertThat(RequestTraceContext.getCurrentRequestId()).isNull();
    }

    @Test
    void preservesIncomingRequestId() throws Exception {
        MockHttpServletRequest request = new MockHttpServletRequest("GET", "/borrow/apply");
        request.addHeader(Constants.Trace.REQUEST_ID_HEADER, "request-123");
        MockHttpServletResponse response = new MockHttpServletResponse();
        AtomicReference<String> requestIdSeenInChain = new AtomicReference<>();

        filter.doFilter(request, response, captureRequestId(requestIdSeenInChain));

        assertThat(requestIdSeenInChain.get()).isEqualTo("request-123");
        assertThat(response.getHeader(Constants.Trace.REQUEST_ID_HEADER)).isEqualTo("request-123");
    }

    private FilterChain captureRequestId(AtomicReference<String> requestIdSeenInChain) {
        return (request, response) -> requestIdSeenInChain.set(RequestTraceContext.getCurrentRequestId());
    }
}
