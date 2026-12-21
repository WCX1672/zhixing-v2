package com.zhixing.trade.client;

import com.zhixing.common.security.UserContext;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpHeaders;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;

import java.util.Map;

/**
 * 学习域客户端：下单成功后把课程加入「我的学习」。
 * 这里不做强一致：加课失败只告警，订单状态不回滚（真实系统应由补偿任务兜底）。
 */
@Component
public class LearningClient {

    private static final Logger log = LoggerFactory.getLogger(LearningClient.class);

    private final RestClient client;

    public LearningClient(RestClient.Builder builder,
                          @Value("${zx.trade.learning-url:http://localhost:8084}") String baseUrl) {
        this.client = builder.baseUrl(baseUrl).build();
    }

    public void enroll(long courseId, String courseName) {
        try {
            client.post()
                    .uri("/enroll")
                    .header(HttpHeaders.AUTHORIZATION, "Bearer " + UserContext.token())
                    .body(Map.of("courseId", courseId, "courseName", courseName))
                    .retrieve()
                    .body(String.class);
        } catch (Exception ex) {
            log.warn("加课失败 courseId={}: {}", courseId, ex.getMessage());
        }
    }
}