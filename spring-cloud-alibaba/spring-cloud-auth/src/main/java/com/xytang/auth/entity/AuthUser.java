package com.xytang.auth.entity;

import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableLogic;
import com.baomidou.mybatisplus.annotation.TableName;
import com.baomidou.mybatisplus.annotation.Version;
import com.xytang.auth.enums.UserStatus;
import lombok.Data;

import java.io.Serial;
import java.io.Serializable;
import java.time.LocalDateTime;

/**
 * 认证用用户实体（只读 system_user，仅查询认证需要的字段）
 *
 * <p>用户的 CRUD 操作在 spring-cloud-system 服务中；本模块仅做登录校验与密码修改。</p>
 */
@Data
@TableName("system_user")
public class AuthUser implements Serializable {

    @Serial
    private static final long serialVersionUID = 1L;

    @TableId
    private Long id;

    /** 登录账号（唯一） */
    private String username;
    /** Argon2id 密码哈希（含盐与参数，禁止明文） */
    private String password;
    /** 昵称 */
    private String nickname;
    /** 邮箱 */
    private String email;
    /** 手机号 */
    private String phone;
    /** 头像 URL */
    private String avatar;
    /** 角色 ID（单角色，逻辑引用 system_role.id） */
    private Long roleId;
    /** 状态（UserStatus 枚举：NORMAL 允许登录，其余拒绝；存 VARCHAR 字符码） */
    private UserStatus status;
    /** 登录失败累计次数 */
    private Integer failCount;
    /** 锁定截止时间（登录风控用） */
    private LocalDateTime lockUntil;
    /** 最后登录时间 */
    private LocalDateTime lastLoginTime;
    /** 最后登录 IP */
    private String lastLoginIp;

    @Version
    private Integer version;

    @TableLogic
    private Integer deleted;
}
