package com.zhixing.interaction.web.dto;

import java.time.LocalDateTime;

public record PointsRecordVO(long id, String bizNo, String reason, int change, int balanceAfter,
                             LocalDateTime createTime) {
}