package com.tp.common;

import lombok.Getter;

/**
 * 业务异常。由 GlobalExceptionHandler 统一转换为 R.fail。
 * 错误码分段：1xxx 通用 / 2xxx 档案 / 3xxx 梯队 / 4xxx 培训 / 5xxx 晋升 / 6xxx 分析 / 7xxx Agent
 */
@Getter
public class BizException extends RuntimeException {

    private final int code;

    public BizException(int code, String msg) {
        super(msg);
        this.code = code;
    }

    public static BizException of(String msg) {
        return new BizException(1000, msg);
    }
}
