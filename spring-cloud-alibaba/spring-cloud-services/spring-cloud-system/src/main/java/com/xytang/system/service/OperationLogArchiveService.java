package com.xytang.system.service;

import com.xytang.common.core.response.PageResult;
import com.xytang.system.vo.OperationLogArchiveVO;

/**
 * 操作日志冷表查询服务。
 *
 * <p>提供按月冷表 {@code system_operation_log_YYYYMM} 的分页查询，作为日志归档的消费方
 * （避免"无消费方死代码"）。月份默认当月，表不存在时返回空页。</p>
 */
public interface OperationLogArchiveService {

    /**
     * 分页查询指定月份冷表。
     *
     * @param month 月份（yyyyMM，默认当月）
     * @param page  页码（从 1 开始）
     * @param size  每页条数
     * @return 冷表数据分页结果
     */
    PageResult<OperationLogArchiveVO> page(String month, int page, int size);
}