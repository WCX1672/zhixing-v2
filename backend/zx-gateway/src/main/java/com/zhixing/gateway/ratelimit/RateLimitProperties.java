package com.zhixing.gateway.ratelimit;

import org.springframework.boot.context.properties.ConfigurationProperties;

import java.util.List;

/**
 * 限流配置。默认值按「一个用户正常刷页面不会被误伤」设置：
 * 突发 120 次、稳态 20 次/秒，网关是所有流量的入口，阈值过紧会放大故障。
 * <p>
 * backend=memory 为单机令牌桶；backend=redis 时令牌桶存在 Redis，多实例共享配额。
 */
@ConfigurationProperties(prefix = "zx.gateway.rate-limit")
public record RateLimitProperties(
        Boolean enabled,
        String backend,
        Integer capacity,
        Double refillPerSecond,
        List<String> excludePaths) {

    public RateLimitProperties {
        enabled = enabled == null || enabled;
        backend = backend == null || backend.isBlank() ? "memory" : backend.trim().toLowerCase();
        capacity = capacity == null || capacity <= 0 ? 120 : capacity;
        refillPerSecond = refillPerSecond == null || refillPerSecond <= 0 ? 20.0 : refillPerSecond;
        excludePaths = excludePaths == null ? List.of("/actuator") : List.copyOf(excludePaths);
    }
}