package com.zhixing.aigc.client.dto;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;

@JsonIgnoreProperties(ignoreUnknown = true)
public record SessionDTO(String sessionId, String title, int agentId, String updateTime) {
}