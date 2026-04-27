package com.lms.common.trace;

import com.lms.common.constant.Constants;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;

public class RequestTracingFilter extends OncePerRequestFilter {

    @Override
    protected void doFilterInternal(HttpServletRequest request,
                                    HttpServletResponse response,
                                    FilterChain filterChain) throws ServletException, IOException {
        String requestId = RequestTraceContext.normalizeOrCreate(request.getHeader(Constants.Trace.REQUEST_ID_HEADER));
        request.setAttribute(RequestTraceContext.REQUEST_ID_ATTRIBUTE, requestId);
        response.setHeader(Constants.Trace.REQUEST_ID_HEADER, requestId);

        try {
            RequestTraceContext.bind(requestId);
            filterChain.doFilter(request, response);
        } finally {
            response.setHeader(Constants.Trace.REQUEST_ID_HEADER, requestId);
            RequestTraceContext.clear();
        }
    }
}
