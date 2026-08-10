package com.xytang.blog.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.baomidou.mybatisplus.core.metadata.IPage;
import com.xytang.blog.entity.Article;
import com.xytang.blog.vo.ArticleVO;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

import java.util.List;

/**
 * 文章 Mapper：分页查询支持时间/热度排序（热度权重参数化，防 SQL 注入）。
 */
@Mapper
public interface ArticleMapper extends BaseMapper<Article> {

    /**
     * 分页查询已发布文章（游客可访问）。
     *
     * @param page     分页参数
     * @param sort     time=发布时间倒序，hot=热度降序
     * @param wViews   阅读量权重
     * @param wLikes   点赞数权重
     * @param wFav       收藏数权重
     * @param wComm      评论数权重
     * @param authorIds  作者 ID 过滤（可空，用于关注 Feed）
     * @return 文章列表分页
     */
    IPage<ArticleVO> selectPublishedPage(IPage<ArticleVO> page,
                                         @Param("sort") String sort,
                                         @Param("wViews") double wViews,
                                         @Param("wLikes") double wLikes,
                                         @Param("wFav") double wFav,
                                         @Param("wComm") double wComm,
                                         @Param("authorIds") List<Long> authorIds);

    /**
     * 点赞/收藏后同步计数 +1（原子更新）。
     *
     * @param id      文章 ID
     * @param column  计数字段（likes/favorites）
     * @return 影响行数
     */
    int incrCount(@Param("id") Long id, @Param("column") String column);

    /**
     * 取消点赞/收藏后同步计数 -1（下限 0）。
     *
     * @param id     文章 ID
     * @param column 计数字段（likes/favorites）
     * @return 影响行数
     */
    int decrCount(@Param("id") Long id, @Param("column") String column);

    /**
     * 阅读量回写：views 增加 Redis 缓冲增量 delta（参数化，防 SQL 注入）。
     *
     * @param id    文章 ID
     * @param delta Redis 缓冲增量
     * @return 影响行数
     */
    int addViews(@Param("id") Long id, @Param("delta") long delta);

    /**
     * 评论数回写：comments 覆盖为 Redis 缓存绝对值。
     *
     * <p>合并后评论在 PG、文章在 MySQL 无法本地事务，评论数经 Redis 计数
     * （存量绝对值 + 评论创建/删除 INCR/DECR），由 XXL-JOB 定期回写覆盖 MySQL。</p>
     *
     * @param id    文章 ID
     * @param count Redis 缓存评论数绝对值
     * @return 影响行数
     */
    int updateCommentsCount(@Param("id") Long id, @Param("count") long count);

    /**
     * 统计某作者所有未删除文章被点赞的总数（获赞数）。
     *
     * <p>直接聚合冗余计数列 {@code blog_article.likes}（与 ArticleVO 点赞数同源），
     * 避免 join 点赞明细表；需显式过滤逻辑删除（deleted=0），自定义 SQL 不经过
     * MyBatis-Plus 的逻辑删除自动注入。</p>
     *
     * @param authorId 作者用户 ID
     * @return 获赞总数（无文章时返回 0）
     */
    @Select("SELECT COALESCE(SUM(likes), 0) FROM blog_article WHERE author_id = #{authorId} AND deleted = 0")
    Long selectLikeCountSum(@Param("authorId") Long authorId);
}
