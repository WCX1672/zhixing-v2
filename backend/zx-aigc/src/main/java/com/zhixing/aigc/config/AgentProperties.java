package com.zhixing.aigc.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * AI 中台接入配置。appKey/appSecret 来自环境变量，不落库。
 */
@ConfigurationProperties(prefix = "zx.agent")
public record AgentProperties(String baseUrl, String appKey, String appSecret) {
}