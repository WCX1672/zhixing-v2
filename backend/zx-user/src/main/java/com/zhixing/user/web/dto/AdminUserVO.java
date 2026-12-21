package com.zhixing.user.web.dto;

import java.time.LocalDateTime;

/** 管理端用户视图：手机号脱敏，不暴露密码与完整联系方式。 */
public record AdminUserVO(long id, String phone, String name, String role, LocalDateTime createTime) {
}