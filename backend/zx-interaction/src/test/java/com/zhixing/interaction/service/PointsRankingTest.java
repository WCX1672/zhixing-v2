package com.zhixing.interaction.service;

import com.zhixing.common.exception.BizException;
import com.zhixing.interaction.domain.UserPoints;
import com.zhixing.interaction.repo.PointsRecordRepository;
import com.zhixing.interaction.repo.UserPointsRepository;
import com.zhixing.interaction.web.dto.GrantPointsRequest;
import com.zhixing.interaction.web.dto.PointAccountVO;
import com.zhixing.interaction.web.dto.RankingVO;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.context.ApplicationEventPublisher;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class PointsRankingTest {

    private UserPointsRepository pointsRepository;
    private PointsRecordRepository recordRepository;
    private PointsWriter writer;
    private PointsService pointsService;
    private RankingService rankingService;

    @BeforeEach
    void setUp() {
        pointsRepository = mock(UserPointsRepository.class);
        recordRepository = mock(PointsRecordRepository.class);
        writer = mock(PointsWriter.class);
        pointsService = new PointsService(pointsRepository, recordRepository, writer,
                mock(ApplicationEventPublisher.class));
        rankingService = new RankingService(recordRepository, pointsRepository);
    }

    @Test
    void grantIsIdempotentByBizNo() {
        when(recordRepository.existsByUserIdAndBizNo(1L, "LESSON:8")).thenReturn(true);
        UserPoints account = account(1L, "阿涛", 15, 15);
        when(pointsRepository.findByUserId(1L)).thenReturn(Optional.of(account));

        PointAccountVO vo = pointsService.grant(1L, "阿涛",
                new GrantPointsRequest("LESSON:8", "学完一节课", 5));

        assertEquals(15, vo.balance());
        verify(writer, never()).apply(anyLong(), anyString(), any());
    }

    @Test
    void grantWritesOnceForNewBizNo() {
        when(recordRepository.existsByUserIdAndBizNo(1L, "LESSON:8")).thenReturn(false);
        when(pointsRepository.findByUserId(1L)).thenReturn(Optional.of(account(1L, "阿涛", 10, 10)));

        pointsService.grant(1L, "阿涛", new GrantPointsRequest("LESSON:8", "学完一节课", 5));

        verify(writer).apply(1L, "阿涛", new GrantPointsRequest("LESSON:8", "学完一节课", 5));
    }

    @Test
    void grantRejectsIllegalChange() {
        when(pointsRepository.findByUserId(1L)).thenReturn(Optional.empty());
        assertThrows(BizException.class,
                () -> pointsService.grant(1L, "阿涛", new GrantPointsRequest("", "无单号", 5)));
        assertThrows(BizException.class,
                () -> pointsService.grant(1L, "阿涛", new GrantPointsRequest("X:1", "零分", 0)));
    }

    @Test
    void rankingRanksByPointsDescWithNicknameFallback() {
        when(recordRepository.sumSince(any(LocalDateTime.class))).thenReturn(List.of(
                sum(7L, 120), sum(9L, 60)));
        UserPoints named = account(7L, "阿涛", 120, 120);
        when(pointsRepository.findByUserIdIn(List.of(7L, 9L))).thenReturn(List.of(named));

        RankingVO vo = rankingService.ranking("week", 10);

        assertEquals("WEEK", vo.period());
        assertEquals(2, vo.items().size());
        assertEquals(1, vo.items().get(0).rank());
        assertEquals("阿涛", vo.items().get(0).nickname());
        assertEquals("学员9", vo.items().get(1).nickname(), "没有昵称时要有兜底展示");
    }

    @Test
    void rankingCachesWithinTtl() {
        when(recordRepository.sumAll()).thenReturn(List.of(sum(7L, 120)));
        when(pointsRepository.findByUserIdIn(any())).thenReturn(List.of());

        rankingService.ranking("ALL", 10);
        rankingService.ranking("ALL", 10);

        verify(recordRepository).sumAll();
    }

    @Test
    void rankingRejectsUnknownPeriod() {
        assertThrows(BizException.class, () -> rankingService.ranking("YEAR", 10));
    }

    private static PointsRecordRepository.UserPointSum sum(long userId, long points) {
        return new PointsRecordRepository.UserPointSum() {
            @Override
            public long getUserId() {
                return userId;
            }

            @Override
            public long getPoints() {
                return points;
            }
        };
    }

    private static UserPoints account(long userId, String nickname, int balance, int total) {
        UserPoints account = new UserPoints();
        account.setUserId(userId);
        account.setNickname(nickname);
        account.setBalance(balance);
        account.setTotal(total);
        return account;
    }
}