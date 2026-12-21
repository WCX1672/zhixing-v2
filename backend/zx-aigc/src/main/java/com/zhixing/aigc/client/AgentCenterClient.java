package com.zhixing.aigc.client;

import com.zhixing.aigc.client.dto.AuthResponse;
import com.zhixing.aigc.client.dto.MessageDTO;
import com.zhixing.aigc.client.dto.SessionDTO;
import com.zhixing.aigc.config.AgentProperties;
import com.zhixing.aigc.web.dto.ChatDTO;
import com.zhixing.common.exception.BizException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.core.ParameterizedTypeReference;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.web.reactive.function.client.WebClient;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

import java.time.Duration;
import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * AI 中台客户端：租户 Token 缓存 + SSE 透传 + 运维接口。
 */
@Component
public class AgentCenterClient {

    private static final Logger log = LoggerFactory.getLogger(AgentCenterClient.class);
    private static final String TRACE_HEADER = "X-Trace-Id";

    private final WebClient webClient;
    private final AgentProperties properties;
    private volatile TokenCache tokenCache;

    public AgentCenterClient(AgentProperties properties, WebClient.Builder builder) {
        this.properties = properties;
        this.webClient = builder.baseUrl(properties.baseUrl()).build();
    }

    public Flux<String> chat(ChatDTO dto, long userId, String userToken, String traceId) {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("question", dto.question());
        body.put("sessionId", dto.sessionId());
        body.put("agentId", dto.agentId() == null ? 1001 : dto.agentId());
        body.put("userId", userId);
        body.put("userToken", userToken == null ? "" : userToken);

        return auth(webClient.post()
                .uri("/chat")
                .header(TRACE_HEADER, traceId == null ? "" : traceId)
                .contentType(MediaType.APPLICATION_JSON)
                .accept(MediaType.TEXT_EVENT_STREAM)
                .bodyValue(body))
                .retrieve()
                .bodyToFlux(String.class)
                .map(payload -> "data: " + payload + "\n\n")
                .onErrorResume(ex -> {
                    log.warn("AI 中台调用失败: {}", ex.getMessage());
                    return Flux.just(errorFrame(traceId, "AI 服务暂不可用，请稍后再试"));
                });
    }

    public Mono<List<SessionDTO>> listSessions(long userId, int agentId) {
        return auth(webClient.get()
                .uri(uri -> uri.path("/session/history")
                        .queryParam("agentId", agentId)
                        .queryParam("userId", userId)
                        .build()))
                .retrieve()
                .bodyToMono(new ParameterizedTypeReference<List<SessionDTO>>() {
                })
                .onErrorMap(ex -> BizException.internal("AI 中台不可用: " + ex.getMessage()));
    }

    public Mono<SessionDTO> createSession(long userId, int agentId) {
        Map<String, Object> body = Map.of("agentId", agentId, "userId", userId);
        return auth(webClient.post()
                .uri("/session")
                .contentType(MediaType.APPLICATION_JSON)
                .bodyValue(body))
                .retrieve()
                .bodyToMono(SessionDTO.class)
                .onErrorMap(ex -> BizException.internal("AI 中台不可用: " + ex.getMessage()));
    }

    public Mono<List<MessageDTO>> messages(String sessionId, long userId) {
        return auth(webClient.get()
                .uri(uri -> uri.path("/session/{id}").queryParam("userId", userId).build(sessionId)))
                .retrieve()
                .bodyToMono(new ParameterizedTypeReference<List<MessageDTO>>() {
                })
                .onErrorMap(ex -> BizException.internal("AI 中台不可用: " + ex.getMessage()));
    }

    public Mono<Void> deleteSession(String sessionId, long userId) {
        return auth(webClient.delete()
                .uri(uri -> uri.path("/session/{id}").queryParam("userId", userId).build(sessionId)))
                .retrieve()
                .bodyToMono(Void.class)
                .onErrorMap(ex -> BizException.internal("AI 中台不可用: " + ex.getMessage()));
    }

    public Mono<Void> stop(String sessionId, int agentId) {
        Map<String, Object> body = Map.of("sessionId", sessionId, "agentId", agentId);
        return auth(webClient.post()
                .uri("/chat/stop")
                .contentType(MediaType.APPLICATION_JSON)
                .bodyValue(body))
                .retrieve()
                .bodyToMono(Void.class)
                .onErrorMap(ex -> BizException.internal("AI 中台不可用: " + ex.getMessage()));
    }

    private WebClient.RequestHeadersSpec<?> auth(WebClient.RequestHeadersSpec<?> spec) {
        return spec.header(HttpHeaders.AUTHORIZATION, "Bearer " + token());
    }

    private String token() {
        TokenCache current = tokenCache;
        if (current != null && current.expiresAt().isAfter(Instant.now().plusSeconds(120))) {
            return current.token();
        }
        AuthResponse response = webClient.post()
                .uri("/auth/token")
                .contentType(MediaType.APPLICATION_JSON)
                .bodyValue(Map.of("app_key", properties.appKey(), "app_secret", properties.appSecret()))
                .retrieve()
                .bodyToMono(AuthResponse.class)
                .block(Duration.ofSeconds(5));
        if (response == null || response.token() == null) {
            throw BizException.internal("AI 中台鉴权失败");
        }
        tokenCache = new TokenCache(response.token(),
                Instant.now().plus(Duration.ofHours(Math.max(1, response.expireHours() - 1))));
        return response.token();
    }

    private String errorFrame(String traceId, String message) {
        String envelope = """
                {"traceId":"%s","seq":1,"event":"error","data":{"code":"AGENT_ERROR","message":"%s"}}"""
                .formatted(traceId == null || traceId.isBlank() ? "-" : traceId, message);
        return "data: " + envelope + "\n\n";
    }

    private record TokenCache(String token, Instant expiresAt) {
    }
}