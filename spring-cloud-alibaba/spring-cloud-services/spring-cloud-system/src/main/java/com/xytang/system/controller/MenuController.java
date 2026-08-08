package com.xytang.system.controller;

import com.xytang.common.core.constant.HeaderConstants;
import com.xytang.common.core.exception.AuthException;
import com.xytang.common.core.response.BizCode;
import com.xytang.common.core.response.R;
import com.xytang.system.entity.Menu;
import com.xytang.system.service.MenuService;
import com.xytang.system.vo.MenuVO;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.servlet.http.HttpServletRequest;
import lombok.RequiredArgsConstructor;
import org.springframework.util.StringUtils;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/**
 * 菜单管理控制器。
 */
@Tag(name = "菜单管理")
@RestController
@RequestMapping("/menus")
@RequiredArgsConstructor
public class MenuController {

    private final MenuService menuService;

    /**
     * 查询菜单树（按父子层级组装，供前端渲染导航/权限配置）。
     *
     * @return 菜单实体树
     */
    @Operation(summary = "菜单树")
    @GetMapping("/tree")
    public R<List<Menu>> tree() {
        return R.ok(menuService.tree());
    }

    /**
     * 首页公开菜单树（menu_scope=1，游客无需登录即可获取）。
     *
     * @return 公开菜单树（首页/订阅/关注/收藏/历史）
     */
    @Operation(summary = "首页公开菜单树")
    @GetMapping("/public")
    public R<List<MenuVO>> publicMenus() {
        return R.ok(menuService.listPublicMenus());
    }

    /**
     * 当前登录用户个人主页菜单树（menu_scope=2，经角色过滤）。
     *
     * <p>从网关透传的 {@code X-Login-Id} 头识别当前用户；缺失时视为未登录。
     *
     * @param request HTTP 请求（读取 X-Login-Id）
     * @return 该用户可见的个人主页菜单树（目录→菜单两级）
     */
    @Operation(summary = "我的个人主页菜单树")
    @GetMapping("/my")
    public R<List<MenuVO>> myMenus(HttpServletRequest request) {
        String loginId = request.getHeader(HeaderConstants.X_LOGIN_ID);
        if (!StringUtils.hasText(loginId)) {
            throw new AuthException(BizCode.AUTH_TOKEN_MISSING);
        }
        return R.ok(menuService.listMenusByUserId(Long.valueOf(loginId)));
    }

    /**
     * 新增菜单。
     *
     * @param menu 菜单实体（父级/路由/权限标识）
     * @return 是否保存成功
     */
    @Operation(summary = "新增菜单")
    @PostMapping
    public R<Boolean> create(@RequestBody Menu menu) {
        return R.ok(menuService.save(menu));
    }

    /**
     * 修改菜单。
     *
     * @param id   菜单 ID
     * @param menu 待更新的菜单字段
     * @return 是否更新成功
     */
    @Operation(summary = "修改菜单")
    @PutMapping("/{id}")
    public R<Boolean> update(@PathVariable Long id, @RequestBody Menu menu) {
        menu.setId(id);
        return R.ok(menuService.updateById(menu));
    }

    /**
     * 删除菜单。
     *
     * @param id 菜单 ID
     * @return 是否删除成功
     */
    @Operation(summary = "删除菜单")
    @DeleteMapping("/{id}")
    public R<Boolean> delete(@PathVariable Long id) {
        return R.ok(menuService.removeById(id));
    }
}
