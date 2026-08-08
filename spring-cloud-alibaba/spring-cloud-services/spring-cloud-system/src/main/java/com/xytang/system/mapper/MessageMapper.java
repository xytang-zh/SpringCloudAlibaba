package com.xytang.system.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.xytang.system.entity.Message;
import org.apache.ibatis.annotations.Mapper;

/**
 * 站内消息通知 Mapper（t_message）。
 */
@Mapper
public interface MessageMapper extends BaseMapper<Message> {
}