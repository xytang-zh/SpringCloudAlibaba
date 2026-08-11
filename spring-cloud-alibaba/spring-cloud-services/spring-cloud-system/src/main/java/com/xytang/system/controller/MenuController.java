package com.xytang.system.controller;

import cn.dev33.satoken.annotation.SaCheckLogin;
import cn.dev33.satoken.annotation.SaCheckPermission;
import cn.dev33.satoken.stp.StpUtil;
import com.xytang.common.core.response.R;
import com.xytang.common.satoken.cache.PermissionCacheEvictor;
import com.xytang.system.entity.Menu;
import com.xytang.system.service.MenuService;
import com.xytang.system.vo.MenuVO;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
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
    private final PermissionCacheEvictor permissionCacheEvictor;

    /**
     * 查询菜单树（按父子层级组装，供前端渲染导航/权限配置）。
     *
     * @return 菜单实体树
     */
    @Operation(summary = "菜单树")
    @GetMapping("/tree")
    @SaCheckPermission("system:menu:manage")
    public R<List<Menu>> tree() {
        return R.ok(menuService.tree());
    }

    /**
     * 当前登录用户菜单树（经角色过滤）。
     *
     * <p>从 Sa-Token 登录态识别当前用户；未登录时视为未授权。
     *
     * @return 该用户可见的菜单树（DIRECTORY 目录→MENU 叶子两级）
     */
    @Operation(summary = "我的菜单树")
    @GetMapping("/my")
    @SaCheckLogin
    public R<List<MenuVO>> myMenus() {
        long loginId = StpUtil.getLoginIdAsLong();
        return R.ok(menuService.listMenusByUserId(loginId));
    }

    /**
     * 新增菜单。
     *
     * @param menu 菜单实体（父级/路由/权限标识）
     * @return 是否保存成功
     */
    @Operation(summary = "新增菜单")
    @PostMapping
    @SaCheckPermission("system:menu:manage")
    public R<Boolean> create(@RequestBody Menu menu) {
        Boolean result = menuService.save(menu);
        permissionCacheEvictor.evictAllUsers();
        return R.ok(result);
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
    @SaCheckPermission("system:menu:manage")
    public R<Boolean> update(@PathVariable Long id, @RequestBody Menu menu) {
        menu.setId(id);
        Boolean result = menuService.updateById(menu);
        permissionCacheEvictor.evictAllUsers();
        return R.ok(result);
    }

    /**
     * 删除菜单。
     *
     * @param id 菜单 ID
     * @return 是否删除成功
     */
    @Operation(summary = "删除菜单")
    @DeleteMapping("/{id}")
    @SaCheckPermission("system:menu:manage")
    public R<Boolean> delete(@PathVariable Long id) {
        Boolean result = menuService.removeById(id);
        permissionCacheEvictor.evictAllUsers();
        return R.ok(result);
    }
}
