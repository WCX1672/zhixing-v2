package com.zhixing.admin.client;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.zhixing.admin.web.dto.AdminViews;
import com.zhixing.common.exception.BizException;
import com.zhixing.common.security.UserContext;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.ParameterizedTypeReference;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientResponseException;

import java.util.List;
import java.util.Map;

/**
 * 各业务域管理接口的调用封装。
 * 统一透传当前管理员 Token：下游服务会再校验一次角色，BFF 不是唯一防线。
 */
@Component
public class AdminClient {

    private static final Logger log = LoggerFactory.getLogger(AdminClient.class);

    private final RestClient course;
    private final RestClient coupon;
    private final RestClient trade;
    private final RestClient learning;
    private final RestClient user;
    private final ObjectMapper objectMapper;

    public AdminClient(RestClient.Builder builder, ObjectMapper objectMapper,
                       @Value("${zx.admin.course-url:http://localhost:8082}") String courseUrl,
                       @Value("${zx.admin.coupon-url:http://localhost:8086}") String couponUrl,
                       @Value("${zx.admin.trade-url:http://localhost:8085}") String tradeUrl,
                       @Value("${zx.admin.learning-url:http://localhost:8084}") String learningUrl,
                       @Value("${zx.admin.user-url:http://localhost:8081}") String userUrl) {
        this.course = builder.baseUrl(courseUrl).build();
        this.coupon = builder.baseUrl(couponUrl).build();
        this.trade = builder.baseUrl(tradeUrl).build();
        this.learning = builder.baseUrl(learningUrl).build();
        this.user = builder.baseUrl(userUrl).build();
        this.objectMapper = objectMapper;
    }

    public List<AdminViews.Course> courses() {
        return get(course, "/courses/admin/all",
                new ParameterizedTypeReference<Envelope<List<AdminViews.Course>>>() {
                });
    }

    public AdminViews.Course createCourse(Map<String, Object> body) {
        return send(HttpMethod.POST, course, "/courses/admin", body,
                new ParameterizedTypeReference<Envelope<AdminViews.Course>>() {
                });
    }

    public AdminViews.Course updateCourse(long id, Map<String, Object> body) {
        return send(HttpMethod.PUT, course, "/courses/admin/" + id, body,
                new ParameterizedTypeReference<Envelope<AdminViews.Course>>() {
                });
    }

    public AdminViews.Course changeCourseStatus(long id, String status) {
        return send(HttpMethod.POST, course, "/courses/admin/" + id + "/status?status=" + status, null,
                new ParameterizedTypeReference<Envelope<AdminViews.Course>>() {
                });
    }

    public List<AdminViews.CouponTemplate> coupons() {
        return get(coupon, "/coupons/admin/templates",
                new ParameterizedTypeReference<Envelope<List<AdminViews.CouponTemplate>>>() {
                });
    }

    public AdminViews.CouponTemplate createCoupon(Map<String, Object> body) {
        return send(HttpMethod.POST, coupon, "/coupons/admin/templates", body,
                new ParameterizedTypeReference<Envelope<AdminViews.CouponTemplate>>() {
                });
    }

    public AdminViews.CouponTemplate updateCoupon(long id, Map<String, Object> body) {
        return send(HttpMethod.PUT, coupon, "/coupons/admin/templates/" + id, body,
                new ParameterizedTypeReference<Envelope<AdminViews.CouponTemplate>>() {
                });
    }

    public AdminViews.UserCoupon grantCoupon(long userId, long templateId) {
        return send(HttpMethod.POST, coupon, "/coupons/admin/grant",
                Map.of("userId", userId, "templateId", templateId),
                new ParameterizedTypeReference<Envelope<AdminViews.UserCoupon>>() {
                });
    }

    public List<AdminViews.User> users() {
        return get(user, "/users/admin/list",
                new ParameterizedTypeReference<Envelope<List<AdminViews.User>>>() {
                });
    }

    public AdminViews.OrderSummary orderSummary() {
        return get(trade, "/orders/admin/summary",
                new ParameterizedTypeReference<Envelope<AdminViews.OrderSummary>>() {
                });
    }

    public List<AdminViews.Order> recentOrders() {
        return get(trade, "/orders/admin/recent",
                new ParameterizedTypeReference<Envelope<List<AdminViews.Order>>>() {
                });
    }

    public AdminViews.LearningSummary learningSummary() {
        return get(learning, "/progress/admin/summary",
                new ParameterizedTypeReference<Envelope<AdminViews.LearningSummary>>() {
                });
    }

    private <T> T get(RestClient client, String path, ParameterizedTypeReference<Envelope<T>> type) {
        try {
            Envelope<T> body = client.get()
                    .uri(path)
                    .header(HttpHeaders.AUTHORIZATION, "Bearer " + UserContext.token())
                    .retrieve()
                    .body(type);
            return body == null ? null : body.data();
        } catch (RestClientResponseException ex) {
            throw translate(ex, path);
        } catch (BizException ex) {
            throw ex;
        } catch (Exception ex) {
            log.warn("管理接口调用失败 {}: {}", path, ex.getMessage());
            throw BizException.internal("下游服务暂时不可用：" + path);
        }
    }

    private <T> T send(HttpMethod method, RestClient client, String path, Object body,
                       ParameterizedTypeReference<Envelope<T>> type) {
        try {
            RestClient.RequestBodySpec spec = client.method(method)
                    .uri(path)
                    .header(HttpHeaders.AUTHORIZATION, "Bearer " + UserContext.token());
            if (body != null) {
                spec = spec.body(body);
            }
            Envelope<T> result = spec.retrieve().body(type);
            return result == null ? null : result.data();
        } catch (RestClientResponseException ex) {
            throw translate(ex, path);
        } catch (BizException ex) {
            throw ex;
        } catch (Exception ex) {
            log.warn("管理接口调用失败 {}: {}", path, ex.getMessage());
            throw BizException.internal("下游服务暂时不可用：" + path);
        }
    }

    /** 下游返回的 4xx 原样透出提示（例如「课程名称不能为空」），避免前端只看到 500。 */
    private BizException translate(RestClientResponseException ex, String path) {
        int status = ex.getStatusCode().value();
        String message = null;
        try {
            JsonNode node = objectMapper.readTree(ex.getResponseBodyAsString());
            message = node.path("message").asText(null);
        } catch (Exception ignored) {
            // 下游不是标准响应体时退回默认提示
        }
        log.warn("管理接口 {} 返回 {}: {}", path, status, message);
        if (status == 401 || status == 403) {
            return BizException.forbidden(message == null ? "需要管理员权限" : message);
        }
        if (status == 404) {
            return BizException.notFound(message == null ? "资源不存在" : message);
        }
        return BizException.badRequest(message == null ? "操作失败" : message);
    }

    public record Envelope<T>(int code, String message, T data) {
    }
}