package com.zhixing.common.security;

/**
 * 当前登录用户。由网关注入 Token、各服务自行校验后写入上下文。
 */
public record UserPrincipal(long userId, String name, String role) {
}