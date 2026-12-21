package com.zhixing.interaction.web.dto;

/** 内部接口：学习/交易域完成业务后发放积分。bizNo 为幂等键。 */
public record GrantPointsRequest(String bizNo, String reason, int points) {
}