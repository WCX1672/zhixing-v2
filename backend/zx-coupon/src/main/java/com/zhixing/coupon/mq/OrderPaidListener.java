package com.zhixing.coupon.mq;

import com.zhixing.coupon.service.CouponService;
import com.zhixing.mq.MqNames;
import com.zhixing.mq.event.OrderPaidEvent;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.amqp.rabbit.annotation.RabbitListener;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

/**
 * 支付成功事件消费者：核销订单使用的优惠券。
 * <p>
 * 没带券的订单直接跳过；核销本身幂等（已核销直接返回），重复投递无副作用。
 */
@Component
@ConditionalOnProperty(prefix = "zx.mq", name = "enabled", havingValue = "true")
public class OrderPaidListener {

    private static final Logger log = LoggerFactory.getLogger(OrderPaidListener.class);

    private final CouponService couponService;

    public OrderPaidListener(CouponService couponService) {
        this.couponService = couponService;
    }

    @RabbitListener(queues = MqNames.ORDER_PAID_COUPON_QUEUE)
    public void onOrderPaid(OrderPaidEvent event) {
        if (event.couponId() == null) {
            return;
        }
        couponService.use(event.userId(), event.couponId());
        log.info("订单支付事件已核销优惠券 order={} coupon={}", event.orderNo(), event.couponId());
    }
}