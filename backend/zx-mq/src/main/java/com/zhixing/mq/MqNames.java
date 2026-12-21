package com.zhixing.mq;

/**
 * 领域事件的交换机、队列与路由键命名。
 * <p>
 * 约定：交换机用 {@code <域>.topic}，队列用 {@code <消费方>.<事件>}，
 * 死信统一进 {@link #DLX}，路由键等于「原队列名 + .dlq」，便于排查时一眼看出消息来源。
 */
public final class MqNames {

    /** 学习域事件：学完课时。 */
    public static final String LEARNING_EXCHANGE = "zx.learning.topic";
    public static final String LESSON_FINISHED_KEY = "lesson.finished";
    public static final String LESSON_FINISHED_QUEUE = "zx.interaction.lesson-finished";

    /** 交易域事件：订单支付成功。 */
    public static final String ORDER_EXCHANGE = "zx.order.topic";
    public static final String ORDER_PAID_KEY = "order.paid";
    public static final String ORDER_PAID_INTERACTION_QUEUE = "zx.interaction.order-paid";
    public static final String ORDER_PAID_LEARNING_QUEUE = "zx.learning.order-paid";
    public static final String ORDER_PAID_COUPON_QUEUE = "zx.coupon.order-paid";

    /** 统一死信交换机。 */
    public static final String DLX = "zx.dlx.topic";

    private MqNames() {
    }

    /** 某个队列对应的死信队列名。 */
    public static String deadLetterQueue(String queue) {
        return queue + ".dlq";
    }
}