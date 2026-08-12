package com.xytang.blog.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.xytang.blog.entity.Follow;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

import java.util.Collection;
import java.util.List;
import java.util.Map;

/**
 * 关注关系 Mapper（blog_follow，blog master 数据源）。
 */
@Mapper
public interface FollowMapper extends BaseMapper<Follow> {

    /**
     * 批量统计每个用户的**关注数**（即该用户作为 follower 关注了多少人）。
     *
     * <p>对每个 userId，返回其出度数量；没有关注记录的用户不会出现在结果中，调用方需默认 0。</p>
     *
     * @param userIds 待统计用户 ID 集合，不能为空（否则 SQL 语法错误）
     * @return 列表每项 { "user_id": Long, "cnt": Long }，表示用户 user_id 关注 cnt 人
     */
    @Select("<script>"
            + "SELECT follower_id AS user_id, COUNT(*) AS cnt "
            + "FROM blog_follow "
            + "WHERE follower_id IN "
            + "<foreach collection='userIds' item='id' open='(' separator=',' close=')'>#{id}</foreach> "
            + "GROUP BY follower_id"
            + "</script>")
    List<Map<String, Object>> selectFollowCountGroupByUserIds(@Param("userIds") Collection<Long> userIds);

    /**
     * 批量统计每个用户的**粉丝数**（即该用户作为 followee 被多少人关注）。
     *
     * <p>对每个 userId，返回其入度数量；没有粉丝记录的用户不会出现在结果中，调用方需默认 0。</p>
     *
     * @param userIds 待统计用户 ID 集合，不能为空（否则 SQL 语法错误）
     * @return 列表每项 { "user_id": Long, "cnt": Long }，表示用户 user_id 有 cnt 粉丝
     */
    @Select("<script>"
            + "SELECT followee_id AS user_id, COUNT(*) AS cnt "
            + "FROM blog_follow "
            + "WHERE followee_id IN "
            + "<foreach collection='userIds' item='id' open='(' separator=',' close=')'>#{id}</foreach> "
            + "GROUP BY followee_id"
            + "</script>")
    List<Map<String, Object>> selectFollowerCountGroupByUserIds(@Param("userIds") Collection<Long> userIds);
}