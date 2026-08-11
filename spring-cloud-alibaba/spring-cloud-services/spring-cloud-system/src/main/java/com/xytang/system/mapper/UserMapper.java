package com.xytang.system.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.xytang.system.entity.User;
import org.apache.ibatis.annotations.Select;
import org.apache.ibatis.annotations.Update;

/**
 * 用户 Mapper。
 */
public interface UserMapper extends BaseMapper<User> {

    /**
     * 按用户名查询最新一条用户记录（原生 SQL，绕过 {@code @TableLogic} 的 deleted=0 过滤，
     * 用于启动兜底恢复可能被逻辑删除的 root；username 唯一索引保证至多一条）。
     *
     * @param username 登录账号
     * @return 用户实体（含已逻辑删除记录）；不存在返回 null
     */
    @Select("SELECT * FROM system_user WHERE username = #{username} ORDER BY id DESC LIMIT 1")
    User selectLatestByUsername(String username);

    /**
     * 物理恢复被逻辑删除的用户记录（原生 SQL 绕过 {@code @TableLogic} 对 update 追加的 deleted=0 条件，
     * 否则更新已删除记录会因 where deleted=0 不匹配而更新 0 行）。
     *
     * @param username 登录账号
     * @return 受影响行数
     */
    @Update("UPDATE system_user SET deleted = 0 WHERE username = #{username} AND deleted = 1")
    int restoreDeletedByUsername(String username);
}
