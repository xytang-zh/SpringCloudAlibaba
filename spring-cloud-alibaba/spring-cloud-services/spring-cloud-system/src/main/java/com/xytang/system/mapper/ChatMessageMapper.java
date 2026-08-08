package com.xytang.system.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.xytang.system.entity.ChatMessage;
import org.apache.ibatis.annotations.Mapper;

/**
 * 私信消息 Mapper（t_chat_message）。
 */
@Mapper
public interface ChatMessageMapper extends BaseMapper<ChatMessage> {
}