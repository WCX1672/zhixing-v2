package com.zhixing.learning.mq;

import com.zhixing.learning.client.InteractionClient;
import com.zhixing.mq.event.LessonFinishedEvent;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

/**
 * 同步 HTTP 实现（默认）：直接调互动域发放积分，失败只记日志。
 */
@Component
@ConditionalOnProperty(prefix = "zx.mq", name = "enabled", havingValue = "false", matchIfMissing = true)
public class HttpLessonFinishedPublisher implements LessonFinishedPublisher {

    private final InteractionClient interactionClient;

    public HttpLessonFinishedPublisher(InteractionClient interactionClient) {
        this.interactionClient = interactionClient;
    }

    @Override
    public void lessonFinished(LessonFinishedEvent event) {
        interactionClient.grantLessonPoints(event.lessonId(), event.lessonName());
    }
}