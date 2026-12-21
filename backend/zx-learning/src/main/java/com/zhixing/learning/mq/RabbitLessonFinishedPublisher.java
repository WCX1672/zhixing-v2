package com.zhixing.learning.mq;

import com.zhixing.mq.MqNames;
import com.zhixing.mq.event.LessonFinishedEvent;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

/**
 * RabbitMQ 实现：只投递事件，积分发放由互动域自行消费与重试。
 */
@Component
@ConditionalOnProperty(prefix = "zx.mq", name = "enabled", havingValue = "true")
public class RabbitLessonFinishedPublisher implements LessonFinishedPublisher {

    private final RabbitTemplate rabbitTemplate;

    public RabbitLessonFinishedPublisher(RabbitTemplate rabbitTemplate) {
        this.rabbitTemplate = rabbitTemplate;
    }

    @Override
    public void lessonFinished(LessonFinishedEvent event) {
        rabbitTemplate.convertAndSend(MqNames.LEARNING_EXCHANGE, MqNames.LESSON_FINISHED_KEY, event);
    }
}