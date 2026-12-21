package com.zhixing.aigc.web;

import com.zhixing.aigc.client.AgentCenterClient;
import com.zhixing.aigc.web.dto.ChatDTO;
import com.zhixing.aigc.web.dto.StopDTO;
import com.zhixing.common.security.UserContext;
import com.zhixing.common.web.Result;
import jakarta.validation.Valid;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.servlet.mvc.method.annotation.StreamingResponseBody;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

import java.nio.charset.StandardCharsets;

@RestController
public class ChatController {

    private final AgentCenterClient agentCenterClient;

    public ChatController(AgentCenterClient agentCenterClient) {
        this.agentCenterClient = agentCenterClient;
    }

    /**
     * SSE 透传：AI 中台返回的 data 帧原样写给浏览器，Java 侧不做解析与重组。
     */
    @PostMapping(value = "/chat", produces = MediaType.TEXT_EVENT_STREAM_VALUE)
    public ResponseEntity<StreamingResponseBody> chat(
            @Valid @RequestBody ChatDTO dto,
            @RequestHeader(value = "X-Trace-Id", required = false) String traceId) {
        Flux<String> frames = agentCenterClient.chat(dto, UserContext.userId(), UserContext.token(), traceId);

        StreamingResponseBody body = outputStream -> {
            for (String frame : frames.toIterable()) {
                outputStream.write(frame.getBytes(StandardCharsets.UTF_8));
                outputStream.flush();
            }
        };
        return ResponseEntity.ok()
                .contentType(MediaType.TEXT_EVENT_STREAM)
                .header(HttpHeaders.CACHE_CONTROL, "no-cache")
                .header("X-Accel-Buffering", "no")
                .body(body);
    }

    @PostMapping("/chat/stop")
    public Mono<Result<Void>> stop(@RequestBody StopDTO dto) {
        int agentId = dto.agentId() == null ? 1001 : dto.agentId();
        return agentCenterClient.stop(dto.sessionId(), agentId).thenReturn(Result.ok());
    }
}