package com.zhixing.mq.event;

/**
 * 订单支付成功事件。
 * <p>
 * 一次支付需要三个下游动作：优惠券核销、课程加入我的学习、发放积分。
 * 走消息而不是串行 HTTP，交易主链路不会因为下游抖动变慢或失败；
 * 每个消费者各自重试，用 {@code ORDER:{orderNo}} 与券核销幂等兜住重复投递。
 */
public record OrderPaidEvent(long userId, String orderNo, long courseId, String courseName, Long couponId) {
}