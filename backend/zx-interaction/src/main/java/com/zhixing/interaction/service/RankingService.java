package com.zhixing.interaction.service;

import com.zhixing.interaction.domain.UserPoints;
import com.zhixing.interaction.repo.PointsRecordRepository;
import com.zhixing.interaction.repo.UserPointsRepository;
import com.zhixing.interaction.web.dto.RankingVO;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Service;

import java.time.DayOfWeek;
import java.time.Duration;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.temporal.TemporalAdjusters;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * 排行榜：按积分流水聚合，周期支持 WEEK / MONTH / ALL。
 * <p>
 * 聚合结果按周期缓存 30 秒（写多读少的场景足够），过期后惰性重算，
 * 不引入定时任务，单机也不需要额外的调度依赖。
 */
@Service
@Profile("!docker")
public class RankingService implements RankingQuery {

    private static final Duration TTL = Duration.ofSeconds(30);
    private static final int MAX_SIZE = 50;

    private final PointsRecordRepository recordRepository;
    private final UserPointsRepository pointsRepository;
    private final Map<String, Snapshot> cache = new ConcurrentHashMap<>();

    public RankingService(PointsRecordRepository recordRepository, UserPointsRepository pointsRepository) {
        this.recordRepository = recordRepository;
        this.pointsRepository = pointsRepository;
    }

    public RankingVO ranking(String period, int size) {
        String key = RankingQuery.normalize(period);
        Snapshot snapshot = cache.get(key);
        if (snapshot == null || snapshot.expired()) {
            snapshot = compute(key);
            cache.put(key, snapshot);
        }
        int limit = Math.min(Math.max(size, 1), MAX_SIZE);
        List<RankingVO.RankingItemVO> items = snapshot.items().size() > limit
                ? snapshot.items().subList(0, limit)
                : snapshot.items();
        return new RankingVO(key, snapshot.updatedAt(), List.copyOf(items));
    }

    private Snapshot compute(String period) {
        List<PointsRecordRepository.UserPointSum> sums = switch (period) {
            case WEEK -> recordRepository.sumSince(startOfWeek());
            case MONTH -> recordRepository.sumSince(startOfMonth());
            default -> recordRepository.sumAll();
        };
        List<PointsRecordRepository.UserPointSum> top = sums.size() > MAX_SIZE ? sums.subList(0, MAX_SIZE) : sums;
        Map<Long, String> nicknames = nicknames(top.stream().map(PointsRecordRepository.UserPointSum::getUserId).toList());
        List<RankingVO.RankingItemVO> items = new ArrayList<>();
        int rank = 1;
        for (PointsRecordRepository.UserPointSum sum : top) {
            items.add(new RankingVO.RankingItemVO(rank++, sum.getUserId(),
                    nicknames.getOrDefault(sum.getUserId(), "学员" + sum.getUserId()), sum.getPoints()));
        }
        return new Snapshot(items, LocalDateTime.now(), System.currentTimeMillis());
    }

    private Map<Long, String> nicknames(List<Long> userIds) {
        Map<Long, String> result = new HashMap<>();
        if (userIds.isEmpty()) {
            return result;
        }
        for (UserPoints account : pointsRepository.findByUserIdIn(userIds)) {
            if (account.getNickname() != null) {
                result.put(account.getUserId(), account.getNickname());
            }
        }
        return result;
    }

    private static LocalDateTime startOfWeek() {
        return LocalDate.now().with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY)).atStartOfDay();
    }

    private static LocalDateTime startOfMonth() {
        return LocalDate.now().withDayOfMonth(1).atStartOfDay();
    }

    private record Snapshot(List<RankingVO.RankingItemVO> items, LocalDateTime updatedAt, long buildAt) {

        private boolean expired() {
            return System.currentTimeMillis() - buildAt > TTL.toMillis();
        }
    }
}