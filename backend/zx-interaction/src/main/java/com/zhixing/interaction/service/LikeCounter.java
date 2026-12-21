package com.zhixing.interaction.service;

/**
 * 点赞计数视图。读取走内存，写入后由 {@link LikeService} 用数据库真值回填。
 * <p>
 * 单机实现（{@link InMemoryLikeCounter}）够用；多实例部署时换成 Redis HINCRBY，
 * 再定时批量刷回 like_counter 表即可，接口不变。
 */
public interface LikeCounter {

    long count(String targetType, long targetId);

    /** 用数据库真值覆盖缓存。 */
    void reset(String targetType, long targetId, long count);
}