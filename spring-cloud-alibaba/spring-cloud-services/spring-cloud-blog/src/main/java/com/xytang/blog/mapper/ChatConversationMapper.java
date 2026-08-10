package com.xytang.blog.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.xytang.blog.entity.ChatConversation;
import org.apache.ibatis.annotations.Mapper;

/**
 * 私信会话 Mapper（blog_chat_conversation）。
 */
@Mapper
public interface ChatConversationMapper extends BaseMapper<ChatConversation> {
}