package com.xytang.blog.controller;

import cn.dev33.satoken.annotation.SaCheckLogin;
import cn.dev33.satoken.annotation.SaCheckRole;
import cn.dev33.satoken.stp.StpUtil;
import com.xytang.blog.dto.CommentCreateDTO;
import com.xytang.blog.dto.CommentReplyDTO;
import com.xytang.blog.es.CommentEsSyncService;
import com.xytang.blog.es.CommentSearchService;
import com.xytang.blog.service.CommentService;
import com.xytang.blog.vo.CommentMyVO;
import com.xytang.blog.vo.CommentSearchVO;
import com.xytang.blog.vo.CommentVO;
import com.xytang.common.core.response.PageResult;
import com.xytang.common.core.response.R;
import com.xytang.common.web.log.annotation.OperationLog;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Min;
import lombok.RequiredArgsConstructor;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * 博客评论控制器：列表游客可读，发表/回复/点赞/删除需登录，管理列表需管理员。
 */
@Tag(name = "博客评论")
@RestController
@RequiredArgsConstructor
@Validated
public class CommentController {

    private final CommentService commentService;
    private final CommentEsSyncService commentEsSyncService;
    private final CommentSearchService commentSearchService;

    /**
     * 分页查询文章对外评论（游客可访问；登录则额外标注当前用户点赞态与本人标记）。
     *
     * <p>路径采用 RESTful 子资源风格 {@code /articles/{articleId}/comments}，
     * 避免与文章详情 {@code GET /articles/{id}}（ArticleController）在合并后映射冲突；
     * 前端经网关 {@code GET /api/comments/articles/{articleId}/comments} 调用。</p>
     *
     * @param articleId 文章 ID
     * @param page      页码，从 1 开始
     * @param size      每页条数
     * @return 评论分页结果
     */
    @Operation(summary = "文章评论分页（游客可访问，仅对外可见）")
    @GetMapping("/articles/{articleId}/comments")
    public R<PageResult<CommentVO>> page(@PathVariable Long articleId,
                                     @RequestParam(defaultValue = "1") @Min(1) Integer page,
                                     @RequestParam(defaultValue = "10") @Min(1) Integer size) {
        // 游客可访问，未登录时 currentUserId 传 null，服务层据此跳过点赞态/本人标注
        Long currentUserId = StpUtil.isLogin() ? StpUtil.getLoginIdAsLong() : null;
        return R.ok(commentService.pageByArticle(articleId, page, size, currentUserId));
    }

    /**
     * 发表一级评论（需登录，创建即对外可见；记录 IP/UA 用于反垃圾溯源）。
     *
     * @param dto     评论入参（文章 ID/内容/昵称/头像）
     * @param request 请求对象（解析客户端真实 IP 与 UA）
     * @return 评论 VO
     */
    @Operation(summary = "发表评论（需登录，创建即生效）")
    @PostMapping
    @SaCheckLogin
    public R<CommentVO> create(@RequestBody @Valid CommentCreateDTO dto, HttpServletRequest request) {
        return R.ok(commentService.create(dto, StpUtil.getLoginIdAsLong(),
                resolveIp(request), request.getHeader("User-Agent")));
    }

    /**
     * 回复评论（需登录，二级嵌套，创建即对外可见）。
     *
     * @param id      被回复的评论 ID（指向一级评论）
     * @param dto     回复入参（文章 ID/父评论/被回复者昵称/内容）
     * @param request 请求对象（解析客户端真实 IP 与 UA）
     * @return 评论 VO
     */
    @Operation(summary = "回复评论（需登录，二级嵌套）")
    @PostMapping("/{id}/reply")
    @SaCheckLogin
    public R<CommentVO> reply(@PathVariable Long id, @RequestBody @Valid CommentReplyDTO dto,
                              HttpServletRequest request) {
        return R.ok(commentService.reply(id, dto, StpUtil.getLoginIdAsLong(),
                resolveIp(request), request.getHeader("User-Agent")));
    }

    /**
     * 评论点赞/取消（需登录，幂等）。
     *
     * @param id 评论 ID
     * @return true=已点赞 false=已取消
     */
    @Operation(summary = "评论点赞/取消（需登录，幂等）")
    @PostMapping("/{id}/like")
    @SaCheckLogin
    public R<Boolean> like(@PathVariable Long id) {
        return R.ok(commentService.toggleLike(id, StpUtil.getLoginIdAsLong()));
    }

    /**
     * 删除评论（本人或管理员，软删并级联子回复）。
     *
     * @param id 评论 ID
     * @return 统一成功响应（无数据）
     */
    @Operation(summary = "删除评论（本人或管理员，软删并级联子回复）")
    @DeleteMapping("/{id}")
    @SaCheckLogin
    // 删除审计：操作人/时间/IP/目标评论 ID 经 OperationLogAspect 异步落 MongoDB common_operation_log（级联范围由 Service 结构化日志补充）
    @OperationLog(module = "blog/comment", operation = "DELETE_COMMENT")
    public R<Void> delete(@PathVariable Long id) {
        commentService.deleteComment(id, StpUtil.getLoginIdAsLong());
        return R.ok();
    }

    /**
     * 分页查询当前用户的评论（按用户隔离，含所属文章标题）。
     *
     * @param page 页码，从 1 开始
     * @param size 每页条数
     * @return 我的评论分页结果
     */
    @Operation(summary = "我的评论（需登录，按用户隔离）")
    @GetMapping("/my")
    @SaCheckLogin
    public R<PageResult<CommentMyVO>> my(@RequestParam(defaultValue = "1") @Min(1) Integer page,
                                     @RequestParam(defaultValue = "10") @Min(1) Integer size) {
        return R.ok(commentService.pageMyComments(StpUtil.getLoginIdAsLong(), page, size));
    }

    /**
     * 全量评论分页（管理员运营处置，含一级/二级，按时间倒序）。
     *
     * @param page 页码，从 1 开始
     * @param size 每页条数
     * @return 评论分页结果
     */
    @Operation(summary = "全量评论列表（管理员）")
    @GetMapping("/manage")
    @SaCheckRole("ADMIN")
    public R<PageResult<CommentVO>> manage(@RequestParam(defaultValue = "1") @Min(1) Integer page,
                                        @RequestParam(defaultValue = "10") @Min(1) Integer size) {
        return R.ok(commentService.pageAll(page, size));
    }

    /**
     * 全文搜索评论（游客可访问，基于 ES ik 分词，返回高亮片段）。
     *
     * <p>仅检索已入索引的对外评论；keyword 为空返回空结果。
     * 前端调用路径：{@code GET /api/comments/search}。</p>
     *
     * @param keyword 搜索关键字
     * @param page    页码（从 1 开始）
     * @param size    每页条数
     * @return 搜索结果分页（含高亮）
     */
    @Operation(summary = "全文搜索评论（游客可访问，ES 高亮）")
    @GetMapping("/search")
    public R<PageResult<CommentSearchVO>> search(@RequestParam(required = false) String keyword,
                                             @RequestParam(defaultValue = "1") @Min(1) Integer page,
                                             @RequestParam(defaultValue = "10") @Min(1) Integer size) {
        return R.ok(commentSearchService.search(keyword, page, size));
    }

    /**
     * 手动触发评论全量索引同步（需登录）。
     *
     * <p>运维用：blog_es_sync_task 兜底补偿由 TASK-02 的 XXL-JOB 任务承接，本端点用于
     * 首次部署后主动重建或数据修复时全量重灌。</p>
     *
     * @return 统一成功响应（无数据）
     */
    @Operation(summary = "手动全量同步评论索引（需登录）")
    @PostMapping("/es-sync")
    @SaCheckLogin
    public R<Void> esSync() {
        commentEsSyncService.fullSync();
        return R.ok();
    }

    // 解析客户端真实 IP：优先取代理透传的 X-Forwarded-For，其次 X-Real-IP，最后回退到请求的远程地址
    // （评论服务记录 IP 用于反垃圾溯源，网关层已剥离 /api/comments 前缀）
    private String resolveIp(HttpServletRequest request) {
        String ip = request.getHeader("X-Forwarded-For");
        if (ip == null || ip.isBlank() || "unknown".equalsIgnoreCase(ip)) {
            ip = request.getHeader("X-Real-IP");
        }
        if (ip == null || ip.isBlank() || "unknown".equalsIgnoreCase(ip)) {
            ip = request.getRemoteAddr();
        } else if (ip.contains(",")) {
            // 多级代理时 X-Forwarded-For 形如 "client, proxy1, proxy2"，取最左侧的原始客户端 IP
            ip = ip.split(",")[0].trim();
        }
        return ip;
    }
}