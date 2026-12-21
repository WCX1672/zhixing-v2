package com.zhixing.common.web;

/**
 * 统一响应体。data 为 null 时表示无返回内容。
 */
public record Result<T>(int code, String message, T data) {

    public static final int OK = 200;

    public static <T> Result<T> ok(T data) {
        return new Result<>(OK, "ok", data);
    }

    public static Result<Void> ok() {
        return new Result<>(OK, "ok", null);
    }

    public static <T> Result<T> fail(int code, String message) {
        return new Result<>(code, message, null);
    }
}