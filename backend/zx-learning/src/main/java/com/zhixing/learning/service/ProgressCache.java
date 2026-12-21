package com.zhixing.learning.service;

import java.util.List;

/**
 * 播放进度缓存。上报走缓存、异步落库，避免高频心跳打满数据库。
 * <p>
 * P2 为进程内实现；接入 Redis 时新增实现类即可，调用方无需改动。
 */
public interface ProgressCache {

    /** 写入最新进度（同一课时覆盖）。 */
    void update(ProgressPoint point);

    /** 读取某课时尚未落库的进度。 */
    ProgressPoint get(long userId, long lessonId);

    /** 某用户全部未落库进度。 */
    List<ProgressPoint> pendingOf(long userId);

    /** 待落库条目数，供健康检查/监控使用。 */
    int pendingCount();

    /** 请求停机时同步落库。 */
    void flushAll();
}