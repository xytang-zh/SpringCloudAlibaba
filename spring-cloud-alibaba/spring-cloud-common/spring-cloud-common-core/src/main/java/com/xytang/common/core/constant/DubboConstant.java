package com.xytang.common.core.constant;

/**
 * Dubbo RPC 统一常量：版本号、超时、重试策略，避免各处 magic string 重复。
 */
public final class DubboConstant {

    private DubboConstant() {
    }

    /** 全局 Dubbo 版本号（全线 1.0.0，灰度发布时按接口升级） */
    public static final String V1 = "1.0.0";

    /** 默认超时（毫秒）：对齐 Change G 模板，避免默认 1000ms 偶发超时 */
    public static final int DEFAULT_TIMEOUT = 3000;

    /** 写接口重试次数：默认不重试，防重复提交 */
    public static final int DEFAULT_RETRIES_WRITE = 0;

    /** 读接口重试次数：可重试 2 次（幂等查询场景） */
    public static final int DEFAULT_RETRIES_READ = 2;
}
