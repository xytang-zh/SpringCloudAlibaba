package com.xytang.system.service;

import com.baomidou.mybatisplus.extension.service.IService;
import com.xytang.system.entity.Menu;
import com.xytang.system.vo.MenuVO;

import java.util.List;

/**
 * 菜单服务。
 */
public interface MenuService extends IService<Menu> {

    /**
     * 查询菜单列表（当前返回全量平铺数据，树形组装待实现）。
     *
     * @return 菜单列表
     */
    List<Menu> tree();

    /**
     * 查询首页公开菜单树（menu_scope=1，游客无需登录可见）。
     *
     * @return 公开菜单树（平铺叶子）
     */
    List<MenuVO> listPublicMenus();

    /**
     * 查询指定用户可见的个人主页菜单树（menu_scope=2，经角色过滤）。
     *
     * @param userId 当前登录用户 ID
     * @return 个人主页菜单树（目录→菜单两级）
     */
    List<MenuVO> listMenusByUserId(Long userId);
}