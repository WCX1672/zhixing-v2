package com.zhixing.interaction.web.dto;

public record LikeVO(String targetType, long targetId, long count, boolean liked) {
}