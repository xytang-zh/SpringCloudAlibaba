package com.xytang.blog.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.xytang.blog.entity.Message;
import org.apache.ibatis.annotations.Mapper;

/**
 * 站内消息通知 Mapper（blog_message，blog master 数据源）。
 */
@Mapper
public interface MessageMapper extends BaseMapper<Message> {
}