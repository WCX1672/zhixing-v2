package com.zhixing.gateway.ratelimit;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.cloud.gateway.filter.GatewayFilterChain;
import org.springframework.cloud.gateway.filter.GlobalFilter;
import org.springframework.core.Ordered;
import org.springframework.core.io.buffer.DataBuffer;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.server.reactive.ServerHttpRequest;
import org.springframework.http.server.reactive.ServerHttpResponse;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ServerWebExchange;
import reactor.core.publisher.Mono;

import java.nio.charset.StandardCharsets;

/**
 * 网关级限流：按客户端 IP 分桶，早于路由执行，避免把过载流量放大到下游服务。
 * 令牌桶的存储由 {@link RateLimitStore} 决定：单机内存或 Redis 共享。
 */
@Component
public class RateLimitFilter implements GlobalFilter, Ordered {

    private static final Logger log = LoggerFactory.getLogger(RateLimitFilter.class);
    private static final byte[] BODY = """
            {"code":429,"message":"请求过于频繁，请稍后再试","data":null}"""
            .getBytes(StandardCharsets.UTF_8);

    private final RateLimitProperties properties;
    private final RateLimitStore store;

    public RateLimitFilter(RateLimitProperties properties, RateLimitStore store) {
        this.properties = properties;
        this.store = store;
    }

    @Override
    public Mono<Void> filter(ServerWebExchange exchange, GatewayFilterChain chain) {
        ServerHttpRequest request = exchange.getRequest();
        String path = request.getPath().value();
        if (!properties.enabled() || excluded(path)) {
            return chain.filter(exchange);
        }
        String key = clientKey(request);
        return store.tryAcquire(key).flatMap(allowed -> {
            if (Boolean.TRUE.equals(allowed)) {
                return chain.filter(exchange);
            }
            log.warn("触发限流 key={} path={}", key, path);
            return tooManyRequests(exchange.getResponse());
        });
    }

    @Override
    public int getOrder() {
        return Ordered.HIGHEST_PRECEDENCE + 10;
    }

    private boolean excluded(String path) {
        return properties.excludePaths().stream().anyMatch(path::startsWith);
    }

    private static String clientKey(ServerHttpRequest request) {
        String forwarded = request.getHeaders().getFirst("X-Forwarded-For");
        if (forwarded != null && !forwarded.isBlank()) {
            return forwarded.split(",")[0].trim();
        }
        var remote = request.getRemoteAddress();
        return remote == null ? "unknown" : remote.getAddress().getHostAddress();
    }

    private static Mono<Void> tooManyRequests(ServerHttpResponse response) {
        response.setStatusCode(HttpStatus.TOO_MANY_REQUESTS);
        response.getHeaders().setContentType(MediaType.APPLICATION_JSON);
        response.getHeaders().set(HttpHeaders.CONTENT_LENGTH, String.valueOf(BODY.length));
        DataBuffer buffer = response.bufferFactory().wrap(BODY);
        return response.writeWith(Mono.just(buffer));
    }
}