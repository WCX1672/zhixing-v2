package com.zhixing.learning.client;

import com.zhixing.common.security.UserContext;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpHeaders;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;

import java.util.Map;

/**
 * 互动域客户端：学完一节课发放积分。
 * 用业务单号（LESSON:课时 ID）幂等，重复上报不会重复加分；
 * 发放失败只记日志，不影响学习进度这条主链路。
 */
@Component
public class InteractionClient {

    private static final Logger log = LoggerFactory.getLogger(InteractionClient.class);

    private final RestClient client;

    public InteractionClient(RestClient.Builder builder,
                             @Value("${zx.learning.interaction-url:http://localhost:8087}") String baseUrl) {
        this.client = builder.baseUrl(baseUrl).build();
    }

    public void grantLessonPoints(long lessonId, String lessonName) {
        try {
            client.post()
                    .uri("/points/grant")
                    .header(HttpHeaders.AUTHORIZATION, "Bearer " + UserContext.token())
                    .body(Map.of("bizNo", "LESSON:" + lessonId,
                            "reason", "学完《" + lessonName + "》",
                            "points", 5))
                    .retrieve()
                    .toBodilessEntity();
        } catch (Exception ex) {
            log.warn("学完课时积分发放失败 lesson={}: {}", lessonId, ex.getMessage());
        }
    }
}