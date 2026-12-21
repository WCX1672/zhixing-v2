package com.zhixing.interaction.service;

import com.zhixing.interaction.domain.UserPoints;
import com.zhixing.interaction.repo.PointsRecordRepository;
import com.zhixing.interaction.repo.UserPointsRepository;
import com.zhixing.interaction.web.dto.RankingVO;
import org.springframework.context.annotation.Profile;
import org.springframework.context.event.EventListener;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.ZSetOperations;
import org.springframework.stereotype.Component;

import java.time.DayOfWeek;
import java.time.Duration;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.time.temporal.TemporalAdjusters;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Redis 排行榜：周/月/总三个 ZSet，积分为分数。
 * <p>
 * 读排行榜是 ZREVRANGE，O(log N + k)，不再对流水表做全量聚合；
 * 写入时对已存在的键做 ZINCRBY，键不存在（新周期/缓存被清）则从流水表回填，
 * 保证任何时刻榜单都能自愈，不会因为一次删除就长期空榜。
 */
@Component
@Profile("docker")
public class RedisRankingService implements RankingQuery {

    private static final int MAX_SIZE = 50;
    private static final DateTimeFormatter WEEK_FORMAT = DateTimeFormatter.ofPattern("yyyy-MM-dd");
    private static final DateTimeFormatter MONTH_FORMAT = DateTimeFormatter.ofPattern("yyyy-MM");

    private final StringRedisTemplate redis;
    private final PointsRecordRepository recordRepository;
    private final UserPointsRepository pointsRepository;

    public RedisRankingService(StringRedisTemplate redis, PointsRecordRepository recordRepository,
                               UserPointsRepository pointsRepository) {
        this.redis = redis;
        this.recordRepository = recordRepository;
        this.pointsRepository = pointsRepository;
    }

    @Override
    public RankingVO ranking(String period, int size) {
        String normalized = RankingQuery.normalize(period);
        int limit = Math.min(Math.max(size, 1), MAX_SIZE);
        String key = keyOf(normalized);
        warmUpIfAbsent(key, normalized);

        Set<ZSetOperations.TypedTuple<String>> tuples =
                redis.opsForZSet().reverseRangeWithScores(key, 0, limit - 1L);
        List<RankingVO.RankingItemVO> items = new ArrayList<>();
        if (tuples != null && !tuples.isEmpty()) {
            List<Long> userIds = tuples.stream().map(tuple -> Long.parseLong(tuple.getValue())).toList();
            Map<Long, String> nicknames = nicknames(userIds);
            int rank = 1;
            for (ZSetOperations.TypedTuple<String> tuple : tuples) {
                long userId = Long.parseLong(tuple.getValue());
                long points = tuple.getScore() == null ? 0 : Math.round(tuple.getScore());
                items.add(new RankingVO.RankingItemVO(rank++, userId,
                        nicknames.getOrDefault(userId, "学员" + userId), points));
            }
        }
        return new RankingVO(normalized, LocalDateTime.now(), List.copyOf(items));
    }

    /** 积分入账后增量更新榜单；只更新已存在的键，避免造出「缺历史分数」的残缺榜单。 */
    @EventListener
    public void onPointsGranted(PointsGrantedEvent event) {
        if (event.points() == 0) {
            return;
        }
        for (String key : activeKeys()) {
            if (Boolean.TRUE.equals(redis.hasKey(key))) {
                redis.opsForZSet().incrementScore(key, String.valueOf(event.userId()), event.points());
            }
        }
    }

    private void warmUpIfAbsent(String key, String period) {
        if (Boolean.TRUE.equals(redis.hasKey(key))) {
            return;
        }
        List<PointsRecordRepository.UserPointSum> sums = switch (period) {
            case WEEK -> recordRepository.sumSince(startOfWeek());
            case MONTH -> recordRepository.sumSince(startOfMonth());
            default -> recordRepository.sumAll();
        };
        if (sums == null || sums.isEmpty()) {
            return;
        }
        Set<ZSetOperations.TypedTuple<String>> tuples = new HashSet<>();
        for (PointsRecordRepository.UserPointSum sum : sums.stream().limit(MAX_SIZE).toList()) {
            tuples.add(ZSetOperations.TypedTuple.of(String.valueOf(sum.getUserId()), (double) sum.getPoints()));
        }
        redis.opsForZSet().add(key, tuples);
        if (!ALL.equals(period)) {
            redis.expire(key, ttlOf(period));
        }
    }

    private Map<Long, String> nicknames(List<Long> userIds) {
        Map<Long, String> result = new HashMap<>();
        for (UserPoints account : pointsRepository.findByUserIdIn(userIds)) {
            if (account.getNickname() != null) {
                result.put(account.getUserId(), account.getNickname());
            }
        }
        return result;
    }

    private static List<String> activeKeys() {
        return List.of(keyOf(WEEK), keyOf(MONTH), keyOf(ALL));
    }

    private static String keyOf(String period) {
        return switch (period) {
            case WEEK -> "zx:ranking:week:" + startOfWeek().toLocalDate().format(WEEK_FORMAT);
            case MONTH -> "zx:ranking:month:" + LocalDate.now().format(MONTH_FORMAT);
            default -> "zx:ranking:all";
        };
    }

    /** 周榜留 8 天、月榜留 40 天，过期后首次访问自动从流水表回填。 */
    private static Duration ttlOf(String period) {
        return WEEK.equals(period) ? Duration.ofDays(8) : Duration.ofDays(40);
    }

    private static LocalDateTime startOfWeek() {
        return LocalDate.now().with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY)).atStartOfDay();
    }

    private static LocalDateTime startOfMonth() {
        return LocalDate.now().withDayOfMonth(1).atStartOfDay();
    }
}