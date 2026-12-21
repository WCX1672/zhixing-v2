package com.zhixing.interaction.service;

import com.zhixing.interaction.repo.LikeCountRepository;
import com.zhixing.interaction.repo.UserLikeRepository;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Component;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * 进程内计数缓存：未命中时回源（优先 like_counter 表，没有则按点赞关系重新统计）。
 * 冷启动不需要预热，读路径也不会因为缓存缺失而算错。
 */
@Component
@Profile("!docker")
public class InMemoryLikeCounter implements LikeCounter {

    private final Map<String, Long> counts = new ConcurrentHashMap<>();
    private final LikeCountRepository likeCountRepository;
    private final UserLikeRepository userLikeRepository;

    public InMemoryLikeCounter(LikeCountRepository likeCountRepository,
                               UserLikeRepository userLikeRepository) {
        this.likeCountRepository = likeCountRepository;
        this.userLikeRepository = userLikeRepository;
    }

    @Override
    public long count(String targetType, long targetId) {
        return counts.computeIfAbsent(key(targetType, targetId), key -> load(targetType, targetId));
    }

    @Override
    public void reset(String targetType, long targetId, long count) {
        counts.put(key(targetType, targetId), Math.max(count, 0));
    }

    private long load(String targetType, long targetId) {
        return likeCountRepository.findByTargetTypeAndTargetId(targetType, targetId)
                .map(row -> row.getCount())
                .orElseGet(() -> userLikeRepository.countByTargetTypeAndTargetId(targetType, targetId));
    }

    private static String key(String targetType, long targetId) {
        return targetType + ":" + targetId;
    }
}