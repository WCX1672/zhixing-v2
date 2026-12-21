package com.zhixing.mq;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.amqp.core.Binding;
import org.springframework.amqp.core.BindingBuilder;
import org.springframework.amqp.core.Declarable;
import org.springframework.amqp.core.Declarables;
import org.springframework.amqp.core.Queue;
import org.springframework.amqp.core.QueueBuilder;
import org.springframework.amqp.core.TopicExchange;
import org.springframework.amqp.support.converter.Jackson2JavaTypeMapper;
import org.springframework.amqp.support.converter.Jackson2JsonMessageConverter;
import org.springframework.amqp.support.converter.MessageConverter;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.util.ArrayList;
import java.util.List;

/**
 * RabbitMQ 拓扑：所有交换机、队列、死信一次性声明，生产方与消费方都按同一份定义走。
 * <p>
 * 只在 {@code zx.mq.enabled=true} 时装配——本地零依赖启动（默认 profile）完全不会碰 MQ。
 * 队列开启手动确认前的默认重试：失败 3 次后进入死信队列，避免坏消息无限重回队。
 */
@Configuration
@ConditionalOnProperty(prefix = "zx.mq", name = "enabled", havingValue = "true")
public class MqTopology {

    /**
     * 统一 JSON 序列化。反序列化以监听方法的参数类型为准（INFERRED），
     * 不依赖生产方的类名，事件类可以各自演进而不影响已投递的消息。
     */
    @Bean
    public MessageConverter zxJsonMessageConverter(ObjectMapper objectMapper) {
        Jackson2JsonMessageConverter converter = new Jackson2JsonMessageConverter(objectMapper);
        converter.setTypePrecedence(Jackson2JavaTypeMapper.TypePrecedence.INFERRED);
        return converter;
    }

    @Bean
    public Declarables zxMqDeclarables() {
        TopicExchange learningExchange = new TopicExchange(MqNames.LEARNING_EXCHANGE, true, false);
        TopicExchange orderExchange = new TopicExchange(MqNames.ORDER_EXCHANGE, true, false);
        TopicExchange dlx = new TopicExchange(MqNames.DLX, true, false);

        List<Declarable> declarables = new ArrayList<>(List.of(learningExchange, orderExchange, dlx));

        declarables.addAll(queueWithDlq(MqNames.LESSON_FINISHED_QUEUE));
        declarables.addAll(queueWithDlq(MqNames.ORDER_PAID_INTERACTION_QUEUE));
        declarables.addAll(queueWithDlq(MqNames.ORDER_PAID_LEARNING_QUEUE));
        declarables.addAll(queueWithDlq(MqNames.ORDER_PAID_COUPON_QUEUE));

        declarables.add(bind(MqNames.LESSON_FINISHED_QUEUE, learningExchange, MqNames.LESSON_FINISHED_KEY));
        declarables.add(bind(MqNames.ORDER_PAID_INTERACTION_QUEUE, orderExchange, MqNames.ORDER_PAID_KEY));
        declarables.add(bind(MqNames.ORDER_PAID_LEARNING_QUEUE, orderExchange, MqNames.ORDER_PAID_KEY));
        declarables.add(bind(MqNames.ORDER_PAID_COUPON_QUEUE, orderExchange, MqNames.ORDER_PAID_KEY));

        return new Declarables(declarables);
    }

    /** 业务队列 + 对应死信队列 + 死信绑定，三件套一次声明。 */
    private static List<Declarable> queueWithDlq(String queueName) {
        String dlqName = MqNames.deadLetterQueue(queueName);
        Queue queue = QueueBuilder.durable(queueName)
                .deadLetterExchange(MqNames.DLX)
                .deadLetterRoutingKey(dlqName)
                .build();
        Queue dlq = QueueBuilder.durable(dlqName).build();
        Binding dlqBinding = BindingBuilder.bind(dlq)
                .to(new TopicExchange(MqNames.DLX, true, false))
                .with(dlqName);
        return List.of(queue, dlq, dlqBinding);
    }

    private static Binding bind(String queueName, TopicExchange exchange, String routingKey) {
        return BindingBuilder.bind(new Queue(queueName, true)).to(exchange).with(routingKey);
    }
}