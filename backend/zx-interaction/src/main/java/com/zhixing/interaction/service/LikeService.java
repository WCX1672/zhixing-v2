package com.zhixing.interaction.service;

import com.zhixing.common.exception.BizException;
import com.zhixing.interaction.domain.LikeCount;
import com.zhixing.interaction.domain.UserLike;
import com.zhixing.interaction.repo.LikeCountRepository;
import com.zhixing.interaction.repo.UserLikeRepository;
import com.zhixing.interaction.web.dto.LikeVO;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;

/**
 * 点赞服务。
 * <p>
 * 写路径：先落点赞关系（唯一约束兜底并发重复点赞），再同步累加 like_counter，最后覆盖内存计数。
 * 读路径：只读内存计数，未命中才回源，避免热门课程的点赞数把数据库打穿。
 */
@Service
public class LikeService {

    private static final Logger log = LoggerFactory.getLogger(LikeService.class);

    private final UserLikeRepository likeRepository;
    private final LikeCountRepository countRepository;
    private final LikeCounter counter;

    public LikeService(UserLikeRepository likeRepository, LikeCountRepository countRepository,
                       LikeCounter counter) {
        this.likeRepository = likeRepository;
        this.countRepository = countRepository;
        this.counter = counter;
    }

    public LikeVO like(long userId, String targetType, long targetId) {
        String type = normalize(targetType);
        requireTarget(targetId);
        if (!likeRepository.existsByUserIdAndTargetTypeAndTargetId(userId, type, targetId)) {
            try {
                UserLike like = new UserLike();
                like.setUserId(userId);
                like.setTargetType(type);
                like.setTargetId(targetId);
                likeRepository.save(like);
                counter.reset(type, targetId, addCount(type, targetId, 1));
            } catch (DataIntegrityViolationException duplicate) {
                // 并发重复点赞：关系已存在，计数不再累加
                log.info("重复点赞已忽略 user={} {}:{}", userId, type, targetId);
            }
        }
        return new LikeVO(type, targetId, counter.count(type, targetId), true);
    }

    public LikeVO unlike(long userId, String targetType, long targetId) {
        String type = normalize(targetType);
        requireTarget(targetId);
        if (likeRepository.deleteLike(userId, type, targetId) > 0) {
            counter.reset(type, targetId, addCount(type, targetId, -1));
        }
        return new LikeVO(type, targetId, counter.count(type, targetId), false);
    }

    public LikeVO status(long userId, String targetType, long targetId) {
        String type = normalize(targetType);
        requireTarget(targetId);
        boolean liked = likeRepository.existsByUserIdAndTargetTypeAndTargetId(userId, type, targetId);
        return new LikeVO(type, targetId, counter.count(type, targetId), liked);
    }

    /** 计数表的增减；没有计数行时按当前点赞关系初始化，保证首次点赞不会算错。 */
    private long addCount(String targetType, long targetId, int delta) {
        return countRepository.findByTargetTypeAndTargetId(targetType, targetId)
                .map(row -> {
                    row.setCount(Math.max(row.getCount() + delta, 0));
                    countRepository.save(row);
                    return row.getCount();
                })
                .orElseGet(() -> {
                    long initial = Math.max(likeRepository.countByTargetTypeAndTargetId(targetType, targetId) + 0, 0);
                    LikeCount row = new LikeCount();
                    row.setTargetType(targetType);
                    row.setTargetId(targetId);
                    row.setCount(initial);
                    countRepository.save(row);
                    return initial;
                });
    }

    private static String normalize(String targetType) {
        if (targetType == null || targetType.isBlank()) {
            throw BizException.badRequest("点赞对象类型不能为空");
        }
        String type = targetType.trim().toUpperCase();
        if (type.length() > 16) {
            throw BizException.badRequest("点赞对象类型不合法");
        }
        return type;
    }

    private static void requireTarget(long targetId) {
        if (targetId <= 0) {
            throw BizException.badRequest("点赞对象 ID 不能为空");
        }
    }
}