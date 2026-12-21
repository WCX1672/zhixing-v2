package com.zhixing.trade.mq;

import com.zhixing.mq.event.OrderPaidEvent;

/**
 * 支付成功后的下游动作：核销优惠券、加入我的学习、发放积分。
 * <p>
 * 本地默认串行调用（零依赖）；容器内发布一条 {@code order.paid} 事件，
 * 三个消费方各自消费与重试，交易主链路不再被下游拖慢。
 */
public interface OrderPaidPublisher {

    void orderPaid(OrderPaidEvent event);
}