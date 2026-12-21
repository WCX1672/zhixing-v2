package com.zhixing.learning.mq;

import com.zhixing.mq.event.LessonFinishedEvent;

/**
 * 学完课时的下游通知。
 * <p>
 * 本地默认用同步 HTTP（零依赖、链路直观）；容器内切到 RabbitMQ，
 * 学习主链路不再依赖互动域的可用性。
 */
public interface LessonFinishedPublisher {

    void lessonFinished(LessonFinishedEvent event);
}