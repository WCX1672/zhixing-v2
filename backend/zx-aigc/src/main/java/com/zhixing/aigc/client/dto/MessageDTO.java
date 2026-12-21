package com.zhixing.aigc.client.dto;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;

import java.util.Map;

@JsonIgnoreProperties(ignoreUnknown = true)
public record MessageDTO(String type, String content, Map<String, Object> params) {
}