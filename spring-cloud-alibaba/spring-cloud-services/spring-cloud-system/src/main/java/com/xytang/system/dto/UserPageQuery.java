package com.xytang.system.dto;

import com.xytang.common.core.response.PageQuery;
import lombok.Data;
import lombok.EqualsAndHashCode;

/**
 * 用户分页查询条件。
 */
@Data
@EqualsAndHashCode(callSuper = true)
public class UserPageQuery extends PageQuery {

    /** 登录账号模糊匹配（独立查询，与 keyword 可并存） */
    private String username;

    /** 显示昵称模糊匹配（独立查询，与 keyword 可并存） */
    private String nickname;

    /** 角色 ID 过滤条件 */
    private Long roleId;

    /** 状态过滤条件（2=正常 3=禁用） */
    private Integer status;
}
