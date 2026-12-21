package com.zhixing.interaction.service;

import com.zhixing.common.exception.BizException;
import com.zhixing.interaction.domain.LikeCount;
import com.zhixing.interaction.repo.LikeCountRepository;
import com.zhixing.interaction.repo.UserLikeRepository;
import com.zhixing.interaction.web.dto.LikeVO;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.dao.DataIntegrityViolationException;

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

class LikeServiceTest {

    private UserLikeRepository likeRepository;
    private LikeCountRepository countRepository;
    private LikeCounter counter;
    private LikeService service;

    @BeforeEach
    void setUp() {
        likeRepository = mock(UserLikeRepository.class);
        countRepository = mock(LikeCountRepository.class);
        counter = mock(LikeCounter.class);
        service = new LikeService(likeRepository, countRepository, counter);
        when(counter.count(anyString(), anyLong())).thenReturn(3L);
        LikeCount row = new LikeCount();
        row.setTargetType("COURSE");
        row.setTargetId(9L);
        row.setCount(2);
        when(countRepository.findByTargetTypeAndTargetId("COURSE", 9L)).thenReturn(Optional.of(row));
    }

    @Test
    void likeCreatesRelationAndRefreshesCounter() {
        when(likeRepository.existsByUserIdAndTargetTypeAndTargetId(1L, "COURSE", 9L)).thenReturn(false);

        LikeVO vo = service.like(1L, "course", 9L);

        assertEquals("COURSE", vo.targetType(), "类型统一转大写，避免大小写造成重复点赞");
        assertEquals(3L, vo.count());
        verify(likeRepository).save(any());
        verify(counter).reset("COURSE", 9L, 3L);
    }

    @Test
    void likeIsIdempotentWhenRelationExists() {
        when(likeRepository.existsByUserIdAndTargetTypeAndTargetId(1L, "COURSE", 9L)).thenReturn(true);

        service.like(1L, "COURSE", 9L);

        verify(likeRepository, never()).save(any());
        verify(counter, never()).reset(anyString(), anyLong(), anyLong());
    }

    @Test
    void concurrentDuplicateIsSwallowed() {
        when(likeRepository.existsByUserIdAndTargetTypeAndTargetId(1L, "COURSE", 9L)).thenReturn(false);
        when(likeRepository.save(any())).thenThrow(new DataIntegrityViolationException("duplicate"));

        LikeVO vo = service.like(1L, "COURSE", 9L);

        assertEquals(3L, vo.count(), "并发重复点赞不应把计数加两次");
        verify(counter, never()).reset(anyString(), anyLong(), anyLong());
    }

    @Test
    void unlikeOnlyDecrementsWhenRelationRemoved() {
        when(likeRepository.deleteLike(1L, "COURSE", 9L)).thenReturn(0);
        service.unlike(1L, "COURSE", 9L);
        verify(counter, never()).reset(anyString(), anyLong(), anyLong());

        when(likeRepository.deleteLike(1L, "COURSE", 9L)).thenReturn(1);
        service.unlike(1L, "COURSE", 9L);
        // 计数行从 2 减到 1
        verify(counter).reset("COURSE", 9L, 1L);
    }

    @Test
    void rejectsBlankTargetType() {
        assertThrows(BizException.class, () -> service.like(1L, "  ", 9L));
        assertThrows(BizException.class, () -> service.like(1L, "COURSE", 0L));
    }
}