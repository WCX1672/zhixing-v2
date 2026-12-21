package com.zhixing.trade.mq;

import com.zhixing.mq.event.OrderPaidEvent;
import com.zhixing.trade.client.CouponClient;
import com.zhixing.trade.client.InteractionClient;
import com.zhixing.trade.client.LearningClient;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

/**
 * 同步实现（默认）：保持本地零依赖时的原链路行为——
 * 券核销失败不回滚支付，加课与积分失败只记日志。
 */
@Component
@ConditionalOnProperty(prefix = "zx.mq", name = "enabled", havingValue = "false", matchIfMissing = true)
public class HttpOrderPaidPublisher implements OrderPaidPublisher {

    private final CouponClient couponClient;
    private final LearningClient learningClient;
    private final InteractionClient interactionClient;

    public HttpOrderPaidPublisher(CouponClient couponClient, LearningClient learningClient,
                                  InteractionClient interactionClient) {
        this.couponClient = couponClient;
        this.learningClient = learningClient;
        this.interactionClient = interactionClient;
    }

    @Override
    public void orderPaid(OrderPaidEvent event) {
        if (event.couponId() != null) {
            couponClient.use(event.couponId());
        }
        learningClient.enroll(event.courseId(), event.courseName());
        interactionClient.grantOrderPoints(event.orderNo(), event.courseName());
    }
}