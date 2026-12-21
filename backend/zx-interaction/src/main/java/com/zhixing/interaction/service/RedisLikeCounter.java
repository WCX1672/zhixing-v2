package com.zhixing.interaction.service;

import com.zhixing.interaction.repo.LikeCountRepository;
import com.zhixing.interaction.repo.UserLikeRepository;
import org.springframework.context.annotation.Profile;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Component;

/**
 * Redis 版点赞计数：多实例共享同一份计数，避免「A 实例点赞、B 实例显示没变」。
 * <p>
 * 读路径未命中时回源数据库（优先 like_counter，没有则按点赞关系统计），
 * 用 SETNX 初始化，保证并发首次读取不会互相覆盖。
 */
@Component
@Profile("docker")
public class RedisLikeCounter implements LikeCounter {

    private final StringRedisTemplate redis;
    private final LikeCountRepository likeCountRepository;
    private final UserLikeRepository userLikeRepository;

    public RedisLikeCounter(StringRedisTemplate redis, LikeCountRepository likeCountRepository,
                            UserLikeRepository userLikeRepository) {
        this.redis = redis;
        this.likeCountRepository = likeCountRepository;
        this.userLikeRepository = userLikeRepository;
    }

    @Override
    public long count(String targetType, long targetId) {
        String key = key(targetType, targetId);
        String cached = redis.opsForValue().get(key);
        if (cached != null) {
            return Long.parseLong(cached);
        }
        long loaded = load(targetType, targetId);
        Boolean created = redis.opsForValue().setIfAbsent(key, String.valueOf(loaded));
        if (Boolean.TRUE.equals(created)) {
            return loaded;
        }
        String current = redis.opsForValue().get(key);
        return current == null ? loaded : Long.parseLong(current);
    }

    @Override
    public void reset(String targetType, long targetId, long count) {
        redis.opsForValue().set(key(targetType, targetId), String.valueOf(Math.max(count, 0)));
    }

    private long load(String targetType, long targetId) {
        return likeCountRepository.findByTargetTypeAndTargetId(targetType, targetId)
                .map(row -> row.getCount())
                .orElseGet(() -> userLikeRepository.countByTargetTypeAndTargetId(targetType, targetId));
    }

    private static String key(String targetType, long targetId) {
        return "zx:interaction:like:" + targetType + ":" + targetId;
    }
}