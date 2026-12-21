package com.zhixing.trade.client;

import com.zhixing.common.exception.BizException;
import com.zhixing.common.security.UserContext;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.ParameterizedTypeReference;
import org.springframework.http.HttpHeaders;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;

import java.math.BigDecimal;

/**
 * 课程服务只读客户端：下单前取课程名与价格，避免订单价格被前端篡改。
 */
@Component
public class CourseClient {

    private static final Logger log = LoggerFactory.getLogger(CourseClient.class);

    private final RestClient client;

    public CourseClient(RestClient.Builder builder,
                        @Value("${zx.trade.course-url:http://localhost:8082}") String baseUrl) {
        this.client = builder.baseUrl(baseUrl).build();
    }

    public CourseInfo detail(long courseId) {
        try {
            Envelope<CourseInfo> body = client.get()
                    .uri("/courses/{id}", courseId)
                    .header(HttpHeaders.AUTHORIZATION, "Bearer " + UserContext.token())
                    .retrieve()
                    .body(new ParameterizedTypeReference<Envelope<CourseInfo>>() {
                    });
            if (body == null || body.data() == null) {
                throw BizException.notFound("课程不存在: " + courseId);
            }
            return body.data();
        } catch (BizException ex) {
            throw ex;
        } catch (Exception ex) {
            log.warn("课程服务调用失败: {}", ex.getMessage());
            throw BizException.internal("课程服务暂时不可用");
        }
    }

    public record CourseInfo(long id, String name, String summary, BigDecimal price, Integer lessonCount) {
    }

    public record Envelope<T>(int code, String message, T data) {
    }
}