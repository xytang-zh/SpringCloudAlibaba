package com.xytang.system.controller;

import cn.dev33.satoken.annotation.SaCheckPermission;
import com.xytang.common.core.response.R;
import com.xytang.system.service.StatsService;
import com.xytang.system.vo.StatsSummaryVO;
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
 * 数据统计控制器（/api/system/stats，仅管理员）。
 *
 * <p>为管理统计面板提供用户/在线/新增文章数汇总，前端调用路径
 * {@code GET /api/system/stats/summary}。</p>
 */
@Tag(name = "数据统计", description = "运营统计汇总（仅 system:user:manage 权限）")
@RestController
@RequestMapping("/stats")
@RequiredArgsConstructor
@Validated
public class StatsController {

    private final StatsService statsService;

    /**
     * 数据统计汇总（用户数/在线数/新增文章数）。
     *
     * @param range 统计周期：today=当天 7d=近 7 天 30d=近 30 天
     * @return 统计汇总 VO
     */
    @Operation(summary = "数据统计汇总（管理员）")
    @GetMapping("/summary")
    @SaCheckPermission("system:user:manage")
    public R<StatsSummaryVO> summary(
            @Parameter(description = "统计周期：today/7d/30d") @RequestParam(defaultValue = "today") String range) {
        return R.ok(statsService.summary(range));
    }
}