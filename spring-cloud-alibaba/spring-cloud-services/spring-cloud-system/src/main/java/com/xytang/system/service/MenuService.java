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
     * 查询指定用户可见的菜单树（经角色过滤）。
     *
     * @param userId 当前登录用户 ID
     * @return 菜单树（DIRECTORY 目录→MENU 叶子两级）
     */
    List<MenuVO> listMenusByUserId(Long userId);
}