package com.xytang.system.service.impl;

import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;
import com.xytang.system.entity.Menu;
import com.xytang.system.mapper.MenuMapper;
import com.xytang.system.service.MenuService;
import com.xytang.system.vo.MenuVO;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * 菜单服务实现：菜单树查询、按用户角色查询个人主页菜单、菜单 CRUD。
 */
@Service
public class MenuServiceImpl extends ServiceImpl<MenuMapper, Menu> implements MenuService {

    /** 顶级菜单的父 ID（system_menu.parent_id=0 表示根） */
    private static final long ROOT_PARENT_ID = 0L;

    /**
     * 查询菜单列表（当前返回全量平铺数据，树形组装待实现）。
     *
     * @return 菜单列表
     */
    @Override
    public List<Menu> tree() {
        return list();
    }

    /**
     * 查询首页公开菜单树（menu_scope=1，游客无需登录可见）。
     *
     * @return 公开菜单树（平铺叶子）
     */
    @Override
    public List<MenuVO> listPublicMenus() {
        return buildTree(baseMapper.selectByScope(1));
    }

    /**
     * 查询指定用户可见的个人主页菜单树（menu_scope=2，经角色过滤）。
     *
     * @param userId 当前登录用户 ID
     * @return 个人主页菜单树（目录→菜单两级）
     */
    @Override
    public List<MenuVO> listMenusByUserId(Long userId) {
        return buildTree(baseMapper.selectByUserId(userId));
    }

    /**
     * 将平铺菜单列表按 parent_id 组装为树。
     *
     * <p>menu_type=1 的目录作为分组父节点，menu_type=2 的菜单作为叶子挂到其父下；
     * parent_id=0 或父节点不在列表中的菜单作为根节点。
     *
     * @param menus 平铺菜单列表（已按 parent_id+sort 排序）
     * @return 菜单树（根节点列表）
     */
    private List<MenuVO> buildTree(List<Menu> menus) {
        Map<Long, MenuVO> voMap = new HashMap<>();
        for (Menu menu : menus) {
            voMap.put(menu.getId(), toMenuVO(menu));
        }
        List<MenuVO> roots = new ArrayList<>();
        for (Menu menu : menus) {
            MenuVO vo = voMap.get(menu.getId());
            Long parentId = menu.getParentId();
            if (parentId != null && parentId != ROOT_PARENT_ID && voMap.containsKey(parentId)) {
                MenuVO parent = voMap.get(parentId);
                if (parent.getChildren() == null) {
                    parent.setChildren(new ArrayList<>());
                }
                parent.getChildren().add(vo);
            } else {
                roots.add(vo);
            }
        }
        return roots;
    }

    /**
     * 菜单实体转树节点 VO（不含 children，由 buildTree 填充）。
     *
     * @param menu 菜单实体
     * @return 菜单 VO
     */
    private MenuVO toMenuVO(Menu menu) {
        return MenuVO.builder()
                .id(menu.getId())
                .parentId(menu.getParentId())
                .menuName(menu.getMenuName())
                .menuType(menu.getMenuType())
                .path(menu.getPath())
                .component(menu.getComponent())
                .perms(menu.getPerms())
                .icon(menu.getIcon())
                .sort(menu.getSort())
                .visible(menu.getVisible())
                .status(menu.getStatus())
                .build();
    }
}