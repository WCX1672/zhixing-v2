package com.zhixing.interaction.mq;

import com.zhixing.interaction.service.PointsService;
import com.zhixing.interaction.web.dto.GrantPointsRequest;
import com.zhixing.mq.MqNames;
import com.zhixing.mq.event.LessonFinishedEvent;
import com.zhixing.mq.event.OrderPaidEvent;
import org.springframework.amqp.rabbit.annotation.RabbitListener;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

/**
 * 积分事件消费者：学完课时 +5、支付成功 +100。
 * <p>
 * 业务单号沿用 {@code LESSON:{id}} / {@code ORDER:{orderNo}}，
 * 重复投递、消费重试都只加一次分，不需要额外的去重表。
 */
@Component
@ConditionalOnProperty(prefix = "zx.mq", name = "enabled", havingValue = "true")
public class PointsEventListener {

    private static final int LESSON_POINTS = 5;
    private static final int ORDER_POINTS = 100;

    private final PointsService pointsService;

    public PointsEventListener(PointsService pointsService) {
        this.pointsService = pointsService;
    }

    @RabbitListener(queues = MqNames.LESSON_FINISHED_QUEUE)
    public void onLessonFinished(LessonFinishedEvent event) {
        pointsService.grant(event.userId(), null, new GrantPointsRequest("LESSON:" + event.lessonId(),
                "学完《" + event.lessonName() + "》", LESSON_POINTS));
    }

    @RabbitListener(queues = MqNames.ORDER_PAID_INTERACTION_QUEUE)
    public void onOrderPaid(OrderPaidEvent event) {
        pointsService.grant(event.userId(), null, new GrantPointsRequest("ORDER:" + event.orderNo(),
                "购买《" + event.courseName() + "》", ORDER_POINTS));
    }
}