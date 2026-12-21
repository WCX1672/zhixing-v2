package com.zhixing.aigc.web;

import com.zhixing.aigc.client.AgentCenterClient;
import com.zhixing.aigc.client.dto.MessageDTO;
import com.zhixing.aigc.client.dto.SessionDTO;
import com.zhixing.common.security.UserContext;
import com.zhixing.common.web.Result;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import reactor.core.publisher.Mono;

import java.util.List;

@RestController
@RequestMapping("/sessions")
public class SessionController {

    private final AgentCenterClient agentCenterClient;

    public SessionController(AgentCenterClient agentCenterClient) {
        this.agentCenterClient = agentCenterClient;
    }

    @GetMapping
    public Mono<Result<List<SessionDTO>>> list(@RequestParam(defaultValue = "1001") int agentId) {
        return agentCenterClient.listSessions(UserContext.userId(), agentId).map(Result::ok);
    }

    @PostMapping
    public Mono<Result<SessionDTO>> create(@RequestParam(defaultValue = "1001") int agentId) {
        return agentCenterClient.createSession(UserContext.userId(), agentId).map(Result::ok);
    }

    @GetMapping("/{sessionId}")
    public Mono<Result<List<MessageDTO>>> messages(@PathVariable String sessionId) {
        return agentCenterClient.messages(sessionId, UserContext.userId()).map(Result::ok);
    }

    @DeleteMapping("/{sessionId}")
    public Mono<Result<Void>> delete(@PathVariable String sessionId) {
        return agentCenterClient.deleteSession(sessionId, UserContext.userId()).thenReturn(Result.ok());
    }
}