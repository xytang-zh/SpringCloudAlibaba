package com.xytang.blog.mapper;

import com.baomidou.dynamic.datasource.annotation.DS;
import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.xytang.blog.entity.CommentLike;
import org.apache.ibatis.annotations.Mapper;

/**
 * 评论点赞 Mapper（数据源：PostgreSQL spring-cloud-comment）。
 *
 * <p>与 {@link CommentMapper} 同属评论域，走 PG comment 数据源。</p>
 */
@Mapper
@DS("comment")
public interface CommentLikeMapper extends BaseMapper<CommentLike> {
}