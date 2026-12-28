package com.tp.common;

import lombok.Data;

import java.util.UUID;

/**
 * 统一响应体。所有对外接口必须返回 R，禁止直接返回裸对象。
 * code=0 成功，非 0 为业务错误码（见 ErrorCode）。
 */
@Data
public class R<T> {

    private int code;
    private String msg;
    private T data;
    private String traceId;

    public static <T> R<T> ok(T data) {
        R<T> r = new R<>();
        r.code = 0;
        r.msg = "ok";
        r.data = data;
        r.traceId = UUID.randomUUID().toString().replace("-", "").substring(0, 12);
        return r;
    }

    public static <T> R<T> ok() {
        return ok(null);
    }

    public static <T> R<T> fail(int code, String msg) {
        R<T> r = new R<>();
        r.code = code;
        r.msg = msg;
        r.traceId = UUID.randomUUID().toString().replace("-", "").substring(0, 12);
        return r;
    }
}
