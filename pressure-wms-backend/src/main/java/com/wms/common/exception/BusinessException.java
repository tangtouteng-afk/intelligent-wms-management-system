package com.wms.common.exception;

import lombok.Getter;

/**
 * 业务异常类
 * 用于抛出业务逻辑层面的异常（如：参数校验失败、数据不存在等）
 */
@Getter
public class BusinessException extends RuntimeException {

    private static final long serialVersionUID = 1L;

    /** 错误码 */
    private final Integer code;

    /**
     * 默认错误码 500
     */
    public BusinessException(String message) {
        super(message);
        this.code = 500;
    }

    /**
     * 自定义错误码
     */
    public BusinessException(Integer code, String message) {
        super(message);
        this.code = code;
    }

    /**
     * 自定义错误码 + 异常原因
     */
    public BusinessException(Integer code, String message, Throwable cause) {
        super(message, cause);
        this.code = code;
    }
}