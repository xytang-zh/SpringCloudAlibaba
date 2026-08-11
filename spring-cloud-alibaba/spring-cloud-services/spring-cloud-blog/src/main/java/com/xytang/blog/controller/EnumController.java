package com.xytang.blog.controller;

import com.xytang.blog.enums.ArticleStatus;
import com.xytang.blog.enums.CommentStatus;
import com.xytang.blog.enums.SyncStatus;
import com.xytang.blog.vo.EnumMetaVO;
import com.xytang.common.core.response.R;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.ArrayList;
import java.util.List;

/**
 * 枚举元数据接口：返回 blog 服务全部业务枚举的 {@code [{type, code, label}]}，
 * 供前端下拉框/筛选器动态渲染，避免前端硬编码状态映射。
 */
@Tag(name = "枚举元数据", description = "业务枚举元数据（下拉框/筛选动态渲染用）")
@RestController
@RequestMapping("/enums")
public class EnumController {

    /**
     * 获取全部业务枚举元数据。
     *
     * @return 枚举元数据列表（type=枚举类型 code=存库字符码 label=中文文本）
     */
    @Operation(summary = "业务枚举元数据列表")
    @GetMapping
    public R<List<EnumMetaVO>> list() {
        List<EnumMetaVO> list = new ArrayList<>();
        for (ArticleStatus s : ArticleStatus.values()) {
            list.add(EnumMetaVO.builder().type("ArticleStatus").code(s.getCode()).label(s.getDesc()).build());
        }
        for (CommentStatus s : CommentStatus.values()) {
            list.add(EnumMetaVO.builder().type("CommentStatus").code(s.getCode()).label(s.getDesc()).build());
        }
        for (SyncStatus s : SyncStatus.values()) {
            list.add(EnumMetaVO.builder().type("SyncStatus").code(s.getCode()).label(s.getDesc()).build());
        }
        return R.ok(list);
    }
}