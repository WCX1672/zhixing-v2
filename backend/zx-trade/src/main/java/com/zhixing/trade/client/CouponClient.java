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
 * 优惠券服务客户端：预下单时试算优惠，支付成功后核销。
 * 优惠金额一律以券服务返回为准，避免前端篡改。
 */
@Component
public class CouponClient {

    private static final Logger log = LoggerFactory.getLogger(CouponClient.class);

    private final RestClient client;

    public CouponClient(RestClient.Builder builder,
                        @Value("${zx.trade.coupon-url:http://localhost:8086}") String baseUrl) {
        this.client = builder.baseUrl(baseUrl).build();
    }

    /** 试算：不核销，只返回优惠金额与应付金额。 */
    public Preview preview(long couponId, BigDecimal amount) {
        try {
            Envelope<Preview> body = client.post()
                    .uri("/coupons/{id}/preview", couponId)
                    .header(HttpHeaders.AUTHORIZATION, "Bearer " + UserContext.token())
                    .body(java.util.Map.of("amount", amount))
                    .retrieve()
                    .body(new ParameterizedTypeReference<Envelope<Preview>>() {
                    });
            if (body == null || body.data() == null) {
                throw BizException.badRequest("优惠券不可用");
            }
            return body.data();
        } catch (BizException ex) {
            throw ex;
        } catch (Exception ex) {
            log.warn("优惠券试算失败: {}", ex.getMessage());
            throw BizException.badRequest("优惠券服务暂时不可用，请稍后重试");
        }
    }

    /** 核销。失败只记录日志，不影响已完成的支付。 */
    public void use(long couponId) {
        try {
            client.post()
                    .uri("/coupons/{id}/use", couponId)
                    .header(HttpHeaders.AUTHORIZATION, "Bearer " + UserContext.token())
                    .retrieve()
                    .toBodilessEntity();
        } catch (Exception ex) {
            log.error("优惠券核销失败，需人工补偿 coupon={} user={}: {}", couponId,
                    UserContext.get() == null ? 0 : UserContext.get().userId(), ex.getMessage());
        }
    }

    public record Preview(long couponId, String title, BigDecimal amount, BigDecimal discount,
                          BigDecimal payable) {
    }

    public record Envelope<T>(int code, String message, T data) {
    }
}