package com.xytang.blog.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.xytang.blog.entity.Favorite;
import org.apache.ibatis.annotations.Mapper;

/**
 * 文章收藏记录 Mapper。
 */
@Mapper
public interface FavoriteMapper extends BaseMapper<Favorite> {
}
