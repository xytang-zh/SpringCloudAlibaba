package com.xytang.article.controller;

import cn.dev33.satoken.annotation.SaCheckLogin;
import cn.dev33.satoken.stp.StpUtil;
import com.xytang.article.browsehistory.ArticleBrowseHistory;
import com.xytang.article.service.BrowseHistoryService;
import com.xytang.common.core.response.PageResult;
import com.xytang.common.core.response.R;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import lombok.RequiredArgsConstructor;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * 浏览历史控制器（/api/article/browse-history，需登录）。
 *
 * <p>记录接口由文章详情页打开时调用，失败静默不影响浏览；查询接口返回最近 90 天倒序分页。</p>
 */
@Tag(name = "浏览历史")
@RestController
@RequestMapping("/browse-history")
@RequiredArgsConstructor
@Validated
public class BrowseHistoryController {

    private final BrowseHistoryService browseHistoryService;

    /**
     * 记录一次浏览（同日去重，静默失败）。
     *
     * @param articleId 文章 ID
     * @return 空响应
     */
    @Operation(summary = "记录浏览（需登录，静默失败）")
    @PostMapping
    @SaCheckLogin
    public R<Void> record(@RequestParam @NotNull Long articleId) {
        browseHistoryService.record(StpUtil.getLoginIdAsLong(), articleId);
        return R.ok();
    }

    /**
     * 浏览历史分页查询（最近 90 天，时间倒序）。
     *
     * @param page 页码，从 1 开始
     * @param size 每页条数
     * @return 浏览历史分页结果
     */
    @Operation(summary = "浏览历史分页（90 天内，倒序）")
    @GetMapping
    @SaCheckLogin
    public R<PageResult<ArticleBrowseHistory>> page(@RequestParam(defaultValue = "1") @Min(1) Integer page,
                                                    @RequestParam(defaultValue = "10") @Min(1) Integer size) {
        return R.ok(browseHistoryService.page(StpUtil.getLoginIdAsLong(), page, size));
    }
}