package com.zhixing.user.web.dto;

public record LoginVO(String token, long userId, String name, String role) {
}