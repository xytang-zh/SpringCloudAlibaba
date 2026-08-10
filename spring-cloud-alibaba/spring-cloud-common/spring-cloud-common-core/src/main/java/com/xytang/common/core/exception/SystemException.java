package com.xytang.common.core.exception;

import com.xytang.common.core.response.BizCode;

import java.io.Serial;

/**
 * 系统不可恢复异常（HTTP 500 + bizCode 5xxxx）：数据库故障、中间件不可用等非业务性错误。
 */
public class SystemException extends BusinessException {

    @Serial
    private static final long serialVersionUID = 1L;

    public SystemException(BizCode bizCode) {
        super(bizCode);
    }

    public SystemException(BizCode bizCode, String message) {
        super(bizCode, message);
    }

    public SystemException(BizCode bizCode, String message, String devMessage) {
        super(bizCode, message, devMessage);
    }

    public SystemException(BizCode bizCode, Throwable cause) {
        super(bizCode, cause);
    }
}
