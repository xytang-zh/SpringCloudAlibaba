package com.xytang.blog.mapper;

import com.baomidou.dynamic.datasource.annotation.DS;
import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.xytang.blog.entity.Comment;
import org.apache.ibatis.annotations.Mapper;

/**
 * 评论 Mapper（数据源：PostgreSQL spring-cloud-comment）。
 *
 * <p>合并后 blog 双数据源：评论表在 PG comment 数据源，@DS("comment") 将该接口全部方法切到 PG；
 * 文章相关 Mapper 不标 @DS，默认走 master=MySQL。</p>
 */
@Mapper
@DS("comment")
public interface CommentMapper extends BaseMapper<Comment> {
}