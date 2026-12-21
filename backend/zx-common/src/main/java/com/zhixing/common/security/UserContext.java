package com.zhixing.common.security;

import com.zhixing.common.exception.BizException;

/**
 * 请求级用户上下文。注意：异步线程（如 @Async）不会自动传递，需要显式设置。
 */
public final class UserContext {

    private static final ThreadLocal<UserPrincipal> USER = new ThreadLocal<>();
    private static final ThreadLocal<String> TOKEN = new ThreadLocal<>();

    private UserContext() {
    }

    public static void set(UserPrincipal principal, String token) {
        USER.set(principal);
        TOKEN.set(token);
    }

    public static UserPrincipal get() {
        return USER.get();
    }

    public static UserPrincipal require() {
        UserPrincipal principal = USER.get();
        if (principal == null) {
            throw BizException.unauthorized("未登录");
        }
        return principal;
    }

    public static long userId() {
        return require().userId();
    }

    public static String token() {
        return TOKEN.get();
    }

    public static void clear() {
        USER.remove();
        TOKEN.remove();
    }
}