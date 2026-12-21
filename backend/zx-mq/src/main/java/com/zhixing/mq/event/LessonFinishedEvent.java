package com.zhixing.mq.event;

/**
 * 学完课时事件。
 * <p>
 * 消费者用 {@code LESSON:{lessonId}} 作为积分业务单号，天然幂等：
 * 重复上报、重复投递都只会加一次分。
 */
public record LessonFinishedEvent(long userId, long lessonId, String lessonName) {
}