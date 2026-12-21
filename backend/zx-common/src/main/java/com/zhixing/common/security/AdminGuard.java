package com.zhixing.common.security;

import com.zhixing.common.exception.BizException;

/**
 * 管理端权限校验。约定 TEACHER 与 ADMIN 视为管理员（演示项目不引入独立权限模型）。
 * <p>
 * 管理端接口在服务侧也调用本类做二次校验：网关与 BFF 只是入口，
 * 真正兜底权限的必须是提供数据的那一方。
 */
public final class AdminGuard {

    private static final String ROLE_ADMIN = "ADMIN";
    private static final String ROLE_TEACHER = "TEACHER";

    private AdminGuard() {
    }

    public static void requireAdmin() {
        UserPrincipal principal = UserContext.require();
        String role = principal.role();
        if (role == null || (!ROLE_ADMIN.equals(role) && !ROLE_TEACHER.equals(role))) {
            throw BizException.forbidden("需要管理员权限");
        }
    }
}