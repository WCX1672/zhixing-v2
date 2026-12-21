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
 * 互动域客户端：支付成功发放积分（ORDER:{订单号} 幂等）。
 * 发积分是激励，不是交易主链路的一部分，失败只记日志。
 */
@Component
public class InteractionClient {

    private static final Logger log = LoggerFactory.getLogger(InteractionClient.class);
    private static final int ORDER_POINTS = 100;

    private final RestClient client;

    public InteractionClient(RestClient.Builder builder,
                             @Value("${zx.trade.interaction-url:http://localhost:8087}") String baseUrl) {
        this.client = builder.baseUrl(baseUrl).build();
    }

    public void grantOrderPoints(String orderNo, String courseName) {
        try {
            client.post()
                    .uri("/points/grant")
                    .header(HttpHeaders.AUTHORIZATION, "Bearer " + UserContext.token())
                    .body(Map.of("bizNo", "ORDER:" + orderNo,
                            "reason", "购买《" + courseName + "》",
                            "points", ORDER_POINTS))
                    .retrieve()
                    .toBodilessEntity();
        } catch (Exception ex) {
            log.warn("下单积分发放失败 order={}: {}", orderNo, ex.getMessage());
        }
    }
}