package com.xytang.blog.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.xytang.blog.entity.ChatMessage;
import org.apache.ibatis.annotations.Mapper;

/**
 * 私信消息 Mapper（blog_chat_message）。
 */
@Mapper
public interface ChatMessageMapper extends BaseMapper<ChatMessage> {
}