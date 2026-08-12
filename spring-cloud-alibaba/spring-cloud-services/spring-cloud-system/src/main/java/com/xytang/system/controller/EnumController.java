package com.xytang.system.controller;

import com.xytang.common.core.response.R;
import com.xytang.system.enums.AlertStatus;
import com.xytang.system.enums.CommonStatus;
import com.xytang.system.enums.MenuVisible;
import com.xytang.system.enums.UserStatus;
import com.xytang.system.vo.EnumMetaVO;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.ArrayList;
import java.util.List;

/**
 * 枚举元数据接口：返回 system 服务全部业务枚举的 {@code [{type, code, label}]}，
 * 供前端下拉框/筛选器动态渲染，避免前端硬编码状态映射。
 *
 * <p>公开边界：本接口为公开元数据接口，游客可读（网关白名单 {@code /api/system/enums/**} 已放行），
 * 无需登录；仅暴露枚举字典，不含任何业务数据。</p>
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
        for (UserStatus s : UserStatus.values()) {
            list.add(EnumMetaVO.builder().type("UserStatus").code(s.getCode()).label(s.getDesc()).build());
        }
        for (CommonStatus s : CommonStatus.values()) {
            list.add(EnumMetaVO.builder().type("CommonStatus").code(s.getCode()).label(s.getDesc()).build());
        }
        for (MenuVisible s : MenuVisible.values()) {
            list.add(EnumMetaVO.builder().type("MenuVisible").code(s.getCode()).label(s.getDesc()).build());
        }
        for (AlertStatus s : AlertStatus.values()) {
            list.add(EnumMetaVO.builder().type("AlertStatus").code(s.getCode()).label(s.getDesc()).build());
        }
        return R.ok(list);
    }
}