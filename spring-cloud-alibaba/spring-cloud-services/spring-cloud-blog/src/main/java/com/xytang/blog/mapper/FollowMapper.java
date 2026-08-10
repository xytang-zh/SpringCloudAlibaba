package com.xytang.blog.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.xytang.blog.entity.Follow;
import org.apache.ibatis.annotations.Mapper;

/**
 * 关注关系 Mapper（blog_follow，blog master 数据源）。
 */
@Mapper
public interface FollowMapper extends BaseMapper<Follow> {
}