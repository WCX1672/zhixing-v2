package com.zhixing.learning.mq;

import com.zhixing.learning.service.LearningService;
import com.zhixing.learning.web.dto.EnrollRequest;
import com.zhixing.mq.MqNames;
import com.zhixing.mq.event.OrderPaidEvent;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.amqp.rabbit.annotation.RabbitListener;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

/**
 * 支付成功事件消费者：把课程加入「我的学习」。
 * <p>
 * 加课本身是幂等的（已加过直接返回），重复投递没有副作用。
 */
@Component
@ConditionalOnProperty(prefix = "zx.mq", name = "enabled", havingValue = "true")
public class OrderPaidListener {

    private static final Logger log = LoggerFactory.getLogger(OrderPaidListener.class);

    private final LearningService learningService;

    public OrderPaidListener(LearningService learningService) {
        this.learningService = learningService;
    }

    @RabbitListener(queues = MqNames.ORDER_PAID_LEARNING_QUEUE)
    public void onOrderPaid(OrderPaidEvent event) {
        learningService.enroll(event.userId(), new EnrollRequest(event.courseId(), event.courseName()));
        log.info("订单支付事件已加课 order={} user={} course={}",
                event.orderNo(), event.userId(), event.courseId());
    }
}