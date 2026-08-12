package com.xytang.common.core.exception;

import com.xytang.common.core.response.BizCode;

import java.io.Serial;

/**
 * 禁止禁用/删除最后一个管理员（HTTP 409 + bizCode "02103"）
 */
public class LastAdminException extends BizException {

    @Serial
    private static final long serialVersionUID = 1L;

    public LastAdminException() {
        super(BizCode.SYS_LAST_ADMIN);
    }

    public LastAdminException(String message) {
        super(BizCode.SYS_LAST_ADMIN, message);
    }

    public LastAdminException(String message, String devMessage) {
        super(BizCode.SYS_LAST_ADMIN, message, devMessage);
    }
}