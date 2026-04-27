package com.lms.gateway.filter;

import com.lms.common.constant.Constants;
import com.lms.common.trace.RequestTraceContext;
import lombok.extern.slf4j.Slf4j;
import org.springframework.cloud.gateway.filter.GatewayFilterChain;
import org.springframework.cloud.gateway.filter.GlobalFilter;
import org.springframework.core.Ordered;
import org.springframework.http.server.reactive.ServerHttpRequest;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ServerWebExchange;
import reactor.core.publisher.Mono;

@Slf4j
@Component
public class RequestIdFilter implements GlobalFilter, Ordered {

    @Override
    public Mono<Void> filter(ServerWebExchange exchange, GatewayFilterChain chain) {
        ServerHttpRequest request = exchange.getRequest();
        String requestId = RequestTraceContext.normalizeOrCreate(
                request.getHeaders().getFirst(Constants.Trace.REQUEST_ID_HEADER)
        );

        ServerHttpRequest mutatedRequest = request.mutate()
                .headers(headers -> headers.set(Constants.Trace.REQUEST_ID_HEADER, requestId))
                .build();

        exchange.getResponse().getHeaders().set(Constants.Trace.REQUEST_ID_HEADER, requestId);
        log.debug("Gateway request {} {} requestId={}", request.getMethod(), request.getURI().getPath(), requestId);

        return chain.filter(exchange.mutate().request(mutatedRequest).build());
    }

    @Override
    public int getOrder() {
        return Ordered.HIGHEST_PRECEDENCE;
    }
}
