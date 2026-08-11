package com.xytang.system.monitor.controller;

import cn.dev33.satoken.annotation.SaCheckRole;
import com.xytang.common.core.response.PageResult;
import com.xytang.common.core.response.R;
import com.xytang.system.enums.AlertStatus;
import com.xytang.system.monitor.dto.AlertRuleCreateDTO;
import com.xytang.system.monitor.dto.AlertRuleUpdateDTO;
import com.xytang.system.monitor.service.MonitorService;
import com.xytang.system.monitor.vo.AlertRuleVO;
import com.xytang.system.monitor.vo.AlertVO;
import com.xytang.system.monitor.vo.MetricPointVO;
import com.xytang.system.monitor.vo.MonitorSnapshotVO;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/**
 * 服务器监控控制器（仅 admin 及以上等级角色可访问）。
 *
 * <p>路径前缀 /monitor，经网关 /api/system/monitor/** 转发（StripPrefix=2 剥离 /api/system）。</p>
 */
@Tag(name = "服务器监控", description = "主机/应用指标、历史曲线、告警与规则管理（仅 admin 及以上）")
@RestController
@RequestMapping("/monitor")
@RequiredArgsConstructor
@Validated
public class MonitorController {

    private final MonitorService monitorService;

    /**
     * 实时监控快照（主机 + 应用指标）。
     *
     * @return 实时快照
     */
    @SaCheckRole("admin")
    @Operation(summary = "实时监控快照")
    @GetMapping("/servers")
    public R<MonitorSnapshotVO> servers() {
        return R.ok(monitorService.snapshot());
    }

    /**
     * 历史曲线查询（降采样）。
     *
     * @param range      范围（1h/24h/7d）
     * @param metricKey  指标名
     * @param nodeKey    节点标识（可空）
     * @return 数据点序列
     */
    @SaCheckRole("admin")
    @Operation(summary = "历史曲线查询")
    @GetMapping("/metrics")
    public R<List<MetricPointVO>> metrics(
            @Parameter(description = "范围：1h/24h/7d") @RequestParam String range,
            @Parameter(description = "指标名") @RequestParam String metricKey,
            @Parameter(description = "节点标识（可空）") @RequestParam(required = false) String nodeKey) {
        return R.ok(monitorService.queryMetrics(range, metricKey, nodeKey));
    }

    /**
     * 告警记录分页查询。
     *
     * @param page   页码
     * @param size   每页条数
     * @param status 状态过滤（ACTIVE=告警中 RECOVERED=已恢复，可空）
     * @return 告警分页
     */
    @SaCheckRole("admin")
    @Operation(summary = "告警记录分页")
    @GetMapping("/alerts")
    public R<PageResult<AlertVO>> alerts(
            @Parameter(description = "页码") @RequestParam(defaultValue = "1") int page,
            @Parameter(description = "每页条数") @RequestParam(defaultValue = "10") int size,
            @Parameter(description = "状态过滤：ACTIVE/RECOVERED") @RequestParam(required = false) AlertStatus status) {
        return R.ok(monitorService.pageAlerts(page, size, status));
    }

    /**
     * 告警规则列表。
     *
     * @return 规则列表
     */
    @SaCheckRole("admin")
    @Operation(summary = "告警规则列表")
    @GetMapping("/alert-rules")
    public R<List<AlertRuleVO>> alertRules() {
        return R.ok(monitorService.listAlertRules());
    }

    /**
     * 新增告警规则。
     *
     * @param dto 新增入参
     * @return 新规则 ID
     */
    @SaCheckRole("admin")
    @Operation(summary = "新增告警规则")
    @PostMapping("/alert-rules")
    public R<Long> createAlertRule(@Valid @RequestBody AlertRuleCreateDTO dto) {
        return R.ok(monitorService.createAlertRule(dto));
    }

    /**
     * 更新告警规则（PUT 全量更新）。
     *
     * @param id  规则 ID
     * @param dto 更新入参
     * @return 统一成功响应
     */
    @SaCheckRole("admin")
    @Operation(summary = "更新告警规则")
    @PutMapping("/alert-rules/{id}")
    public R<Void> updateAlertRule(@PathVariable Long id, @Valid @RequestBody AlertRuleUpdateDTO dto) {
        monitorService.updateAlertRule(id, dto);
        return R.ok();
    }

    /**
     * 删除告警规则。
     *
     * @param id 规则 ID
     * @return 统一成功响应
     */
    @SaCheckRole("admin")
    @Operation(summary = "删除告警规则")
    @DeleteMapping("/alert-rules/{id}")
    public R<Void> deleteAlertRule(@PathVariable Long id) {
        monitorService.deleteAlertRule(id);
        return R.ok();
    }
}