package com.xytang.system.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.xytang.system.entity.ChatConversation;
import org.apache.ibatis.annotations.Mapper;

/**
 * 私信会话 Mapper（t_chat_conversation）。
 */
@Mapper
public interface ChatConversationMapper extends BaseMapper<ChatConversation> {
}