package com.zhixing.interaction.web.dto;

import java.time.LocalDateTime;
import java.util.List;

public record RankingVO(String period, LocalDateTime updatedAt, List<RankingItemVO> items) {

    public record RankingItemVO(int rank, long userId, String nickname, long points) {
    }
}