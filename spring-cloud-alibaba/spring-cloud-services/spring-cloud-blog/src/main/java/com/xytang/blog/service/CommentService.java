package com.xytang.blog.service;

import com.xytang.blog.dto.CommentCreateDTO;
import com.xytang.blog.dto.CommentReplyDTO;
import com.xytang.blog.vo.CommentMyVO;
import com.xytang.blog.vo.CommentVO;
import com.xytang.common.core.response.PageResult;

/**
 * 博客评论服务：游客读列表，登录发表/回复/点赞/删除，管理员可查全量并删除。
 */
public interface CommentService {

    /**
     * 文章评论分页（游客可访问，仅对外可见评论，按 parent_id 分组）。
     *
     * @param articleId     文章 ID
     * @param page          页码
     * @param size          每页条数
     * @param currentUserId 当前登录用户 ID（可空，用于标注是否已点赞/是否本人）
     * @return 分页结果
     */
    PageResult<CommentVO> pageByArticle(Long articleId, int page, int size, Long currentUserId);

    /**
     * 发表评论（登录用户，创建即对外可见）。
     *
     * @param dto    评论内容
     * @param userId 当前登录用户
     * @param ip     IP
     * @param ua     User-Agent
     * @return 评论 VO
     */
    CommentVO create(CommentCreateDTO dto, Long userId, String ip, String ua);

    /**
     * 回复评论（登录用户，二级嵌套回复，创建即对外可见）。
     *
     * @param commentId 被回复的评论 ID
     * @param dto       回复内容
     * @param userId    当前登录用户
     * @param ip        IP
     * @param ua        User-Agent
     * @return 评论 VO
     */
    CommentVO reply(Long commentId, CommentReplyDTO dto, Long userId, String ip, String ua);

    /**
     * 评论点赞/取消（幂等）。
     *
     * @param commentId 评论 ID
     * @param userId    当前登录用户
     * @return true=本次已点赞，false=本次已取消
     */
    boolean toggleLike(Long commentId, Long userId);

    /**
     * 删除评论（本人或管理员）：软删并级联删除其全部二级回复，同步评论数与 ES 索引。
     *
     * @param commentId 评论 ID
     * @param userId    当前登录用户 ID
     */
    void deleteComment(Long commentId, Long userId);

    /**
     * 我的评论（登录用户，含所属文章，按用户隔离）。
     *
     * @param userId 当前登录用户
     * @param page   页码
     * @param size   每页条数
     * @return 分页结果
     */
    PageResult<CommentMyVO> pageMyComments(Long userId, int page, int size);

    /**
     * 全量评论分页（管理员，含一级/二级，按时间倒序，便于运营处置不当评论）。
     *
     * @param page 页码
     * @param size 每页条数
     * @return 分页结果
     */
    PageResult<CommentVO> pageAll(int page, int size);
}