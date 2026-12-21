package com.zhixing.interaction.web.dto;

/** 点赞/取消点赞请求。targetType 如 COURSE、LESSON。 */
public record LikeRequest(String targetType, long targetId) {
}