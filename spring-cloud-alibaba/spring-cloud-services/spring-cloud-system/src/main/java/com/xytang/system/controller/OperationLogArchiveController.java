package com.xytang.system.controller;

import cn.dev33.satoken.annotation.SaCheckLogin;
import cn.dev33.satoken.annotation.SaCheckRole;
import com.xytang.common.core.response.PageResult;
import com.xytang.common.core.response.R;
import com.xytang.system.service.OperationLogArchiveService;
import com.xytang.system.vo.OperationLogArchiveVO;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * 操作日志冷表查询控制器（审计/审核消费方）。
 *
 * <p>按月分页查询归档冷表 {@code system_operation_log_YYYYMM}，证明日志归档有实际消费方。
 * 仅登录用户可访问；管理员角色可查全部历史。</p>
 */
@Tag(name = "操作日志归档", description = "按月查询归档的操作日志冷表（审计消费方）")
@RestController
@RequestMapping("/operation-logs/archived")
@RequiredArgsConstructor
@Validated
public class OperationLogArchiveController {

    private final OperationLogArchiveService operationLogArchiveService;

    /**
     * 分页查询指定月份冷表。
     *
     * @param month 月份（yyyyMM，默认当月）
     * @param page  页码（从 1 开始）
     * @param size  每页条数
     * @return 冷表操作日志分页结果
     */
    @SaCheckLogin
    @SaCheckRole("admin")
    @Operation(summary = "操作日志冷表分页查询")
    @GetMapping
    public R<PageResult<OperationLogArchiveVO>> page(
            @Parameter(description = "月份 yyyyMM，默认当月") @RequestParam(required = false) String month,
            @Parameter(description = "页码") @RequestParam(defaultValue = "1") int page,
            @Parameter(description = "每页条数") @RequestParam(defaultValue = "10") int size) {
        return R.ok(operationLogArchiveService.page(month, page, size));
    }
}