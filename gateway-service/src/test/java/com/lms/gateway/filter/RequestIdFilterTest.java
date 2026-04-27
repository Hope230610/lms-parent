package com.lms.gateway.filter;

import com.lms.common.constant.Constants;
import org.junit.jupiter.api.Test;
import org.springframework.cloud.gateway.filter.GatewayFilterChain;
import org.springframework.mock.http.server.reactive.MockServerHttpRequest;
import org.springframework.mock.web.server.MockServerWebExchange;
import org.springframework.web.server.ServerWebExchange;
import reactor.core.publisher.Mono;

import java.util.concurrent.atomic.AtomicReference;

import static org.assertj.core.api.Assertions.assertThat;

class RequestIdFilterTest {

    private final RequestIdFilter filter = new RequestIdFilter();

    @Test
    void generatesAndPropagatesRequestIdWhenMissing() {
        MockServerWebExchange exchange = MockServerWebExchange.from(MockServerHttpRequest.get("/books/detailBook/1").build());
        AtomicReference<ServerWebExchange> forwardedExchange = new AtomicReference<>();

        filter.filter(exchange, captureExchange(forwardedExchange)).block();

        String requestId = forwardedExchange.get().getRequest().getHeaders().getFirst(Constants.Trace.REQUEST_ID_HEADER);
        assertThat(requestId).isNotBlank();
        assertThat(exchange.getResponse().getHeaders().getFirst(Constants.Trace.REQUEST_ID_HEADER)).isEqualTo(requestId);
    }

    @Test
    void keepsExistingRequestId() {
        MockServerWebExchange exchange = MockServerWebExchange.from(
                MockServerHttpRequest.get("/borrow/apply")
                        .header(Constants.Trace.REQUEST_ID_HEADER, "request-abc")
                        .build()
        );
        AtomicReference<ServerWebExchange> forwardedExchange = new AtomicReference<>();

        filter.filter(exchange, captureExchange(forwardedExchange)).block();

        assertThat(forwardedExchange.get().getRequest().getHeaders().getFirst(Constants.Trace.REQUEST_ID_HEADER))
                .isEqualTo("request-abc");
        assertThat(exchange.getResponse().getHeaders().getFirst(Constants.Trace.REQUEST_ID_HEADER))
                .isEqualTo("request-abc");
    }

    private GatewayFilterChain captureExchange(AtomicReference<ServerWebExchange> forwardedExchange) {
        return exchange -> {
            forwardedExchange.set(exchange);
            return Mono.empty();
        };
    }
}
