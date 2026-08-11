package com.xytang.system.entity;

import com.baomidou.mybatisplus.annotation.FieldFill;
import com.baomidou.mybatisplus.annotation.FieldStrategy;
import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableLogic;
import com.baomidou.mybatisplus.annotation.TableName;
import com.baomidou.mybatisplus.annotation.Version;
import com.xytang.system.enums.UserStatus;
import lombok.Data;

import java.io.Serial;
import java.io.Serializable;
import java.time.LocalDateTime;

/**
 * 系统用户实体（单角色，roleId 逻辑引用 system_role.id）。
 */
@Data
@TableName("system_user")
public class User implements Serializable {

    @Serial
    private static final long serialVersionUID = 1L;

    /** 用户 ID（雪花 ID） */
    @TableId(type = IdType.ASSIGN_ID)
    private Long id;

    /** 登录账号（唯一） */
    private String username;
    /** 密码（Argon2id 哈希，禁止明文存储） */
    private String password;
    /** 昵称 */
    private String nickname;
    /** 邮箱 */
    private String email;
    /** 手机号 */
    private String phone;
    /** 头像 URL */
    private String avatar;
    /** 角色 ID（逻辑引用 system_role.id，单角色；不加物理外键） */
    private Long roleId;
    /** 个人简介 */
    private String bio;
    /** 状态（UserStatus 枚举：TO_BE_ACTIVATED/NORMAL/DISABLE/LOCK/DELETED，存 VARCHAR 字符码） */
    private UserStatus status;
    /** 登录失败计数（用于触发锁定） */
    private Integer failCount;
    /** 锁定截止时间（null 表示未锁定；ALWAYS 使 update 置 null 生效，MyBatis-Plus 默认忽略 null 字段） */
    @TableField(updateStrategy = FieldStrategy.ALWAYS)
    private LocalDateTime lockUntil;
    /** 最后登录时间 */
    private LocalDateTime lastLoginTime;
    /** 最后登录 IP */
    private String lastLoginIp;

    /** 创建人 ID（MyBatis-Plus 自动填充） */
    @TableField(fill = FieldFill.INSERT)
    private Long creator;

    /** 创建时间（MyBatis-Plus 自动填充） */
    @TableField(fill = FieldFill.INSERT)
    private LocalDateTime createTime;

    /** 更新人 ID（MyBatis-Plus 自动填充） */
    @TableField(fill = FieldFill.INSERT_UPDATE)
    private Long updater;

    /** 更新时间（MyBatis-Plus 自动填充） */
    @TableField(fill = FieldFill.INSERT_UPDATE)
    private LocalDateTime updateTime;

    /** 乐观锁版本号（并发更新冲突检测） */
    @Version
    private Integer version;

    /** 逻辑删除标记（0=未删 1=已删） */
    @TableLogic
    private Integer deleted;
}
