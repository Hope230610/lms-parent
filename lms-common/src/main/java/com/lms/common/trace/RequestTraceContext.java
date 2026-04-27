package com.lms.common.trace;

import com.lms.common.constant.Constants;
import org.slf4j.MDC;
import org.springframework.util.StringUtils;

import java.util.UUID;

public final class RequestTraceContext {

    public static final String REQUEST_ID_ATTRIBUTE = RequestTraceContext.class.getName() + ".REQUEST_ID";

    private RequestTraceContext() {
    }

    public static String normalizeOrCreate(String candidateRequestId) {
        if (StringUtils.hasText(candidateRequestId)) {
            return candidateRequestId.trim();
        }

        String currentRequestId = getCurrentRequestId();
        if (StringUtils.hasText(currentRequestId)) {
            return currentRequestId;
        }

        return UUID.randomUUID().toString();
    }

    public static void bind(String requestId) {
        MDC.put(Constants.Trace.MDC_REQUEST_ID, requestId);
    }

    public static String getCurrentRequestId() {
        return MDC.get(Constants.Trace.MDC_REQUEST_ID);
    }

    public static void clear() {
        MDC.remove(Constants.Trace.MDC_REQUEST_ID);
    }
}
