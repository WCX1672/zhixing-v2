package com.zhixing.trade.mq;

import com.zhixing.mq.MqNames;
import com.zhixing.mq.event.OrderPaidEvent;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

/**
 * RabbitMQ 实现：支付成功后只投递事件，三个下游各自消费。
 */
@Component
@ConditionalOnProperty(prefix = "zx.mq", name = "enabled", havingValue = "true")
public class RabbitOrderPaidPublisher implements OrderPaidPublisher {

    private final RabbitTemplate rabbitTemplate;

    public RabbitOrderPaidPublisher(RabbitTemplate rabbitTemplate) {
        this.rabbitTemplate = rabbitTemplate;
    }

    @Override
    public void orderPaid(OrderPaidEvent event) {
        rabbitTemplate.convertAndSend(MqNames.ORDER_EXCHANGE, MqNames.ORDER_PAID_KEY, event);
    }
}