package com.xytang.auth.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.xytang.auth.entity.AuthUser;
import org.apache.ibatis.annotations.Mapper;

/**
 * 认证用用户查询 Mapper（CRUD 在 system 服务维护，本模块仅认证场景读写 auth_user 字段子集）。
 *
 * <p>跨库 system_role/system_user 查询已解耦到 UserRpcService Dubbo 调用，本 Mapper 不再持有任何跨库 SQL。
 */
@Mapper
public interface AuthUserMapper extends BaseMapper<AuthUser> {
}
