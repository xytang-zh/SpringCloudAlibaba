package com.xytang.auth.controller;

import com.xytang.auth.controller.vo.EnumMetaVO;
import com.xytang.auth.enums.LoginTypeEnum;
import com.xytang.auth.enums.UserStatus;
import com.xytang.common.core.response.R;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.ArrayList;
import java.util.List;

/**
 * 枚举元数据接口（公开）：返回 auth 服务登录/注册页所需枚举的 {@code [{type, code, label}]}，
 * 供前端下拉框/筛选器动态渲染，避免前端硬编码状态映射。
 *
 * <p>公开边界：本接口为公开元数据接口，供登录/注册页消费，游客可读
 * （网关白名单 {@code /api/auth/**} 已放行，且本服务 SaTokenConfig 白名单含 /enums），无需登录；
 * 仅暴露枚举字典，不含任何业务数据。</p>
 */
@Tag(name = "枚举元数据", description = "公开枚举元数据（登录/注册页动态渲染用）")
@RestController
@RequestMapping("/enums")
public class EnumController {

    /**
     * 获取登录/注册相关枚举元数据。
     *
     * @return 枚举元数据列表（type=枚举类型 code=枚举 name label=中文文本）
     */
    @Operation(summary = "登录/注册枚举元数据列表")
    @GetMapping
    public R<List<EnumMetaVO>> list() {
        List<EnumMetaVO> list = new ArrayList<>();
        for (UserStatus s : UserStatus.values()) {
            list.add(EnumMetaVO.builder().type("userStatus").code(s.name()).label(s.getDesc()).build());
        }
        for (LoginTypeEnum t : LoginTypeEnum.values()) {
            list.add(EnumMetaVO.builder().type("loginType").code(t.name()).label(loginTypeLabel(t)).build());
        }
        return R.ok(list);
    }

    // 登录类型中文描述：LoginTypeEnum.msg() 为英文标识，中文文案以该类 Javadoc 为唯一来源，此处静态映射
    private static String loginTypeLabel(LoginTypeEnum type) {
        switch (type) {
            case LOGIN:
                return "普通登录";
            case LOGOUT:
                return "登出";
            case KICKOUT:
                return "踢人下线";
            case SSO:
                return "SSO 单点登录";
            case OAUTH2:
                return "OAuth2 授权登录";
            case SMS:
                return "短信验证码登录";
            default:
                return type.name();
        }
    }
}