package com.xytang.blog.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import cn.dev33.satoken.stp.StpUtil;
import com.xytang.blog.entity.Article;
import com.xytang.blog.enums.CommentStatus;
import com.xytang.blog.mapper.ArticleMapper;
import com.xytang.blog.dto.CommentCreateDTO;
import com.xytang.blog.dto.CommentReplyDTO;
import com.xytang.blog.entity.Comment;
import com.xytang.blog.entity.CommentLike;
import com.xytang.blog.es.CommentEsSyncService;
import com.xytang.blog.filter.CommentContentFilter;
import com.xytang.blog.mapper.CommentLikeMapper;
import com.xytang.blog.mapper.CommentMapper;
import com.xytang.blog.service.CommentService;
import com.xytang.blog.vo.CommentMyVO;
import com.xytang.blog.vo.CommentVO;
import com.xytang.common.core.exception.BizException;
import com.xytang.common.core.response.BizCode;
import com.xytang.common.core.response.PageResult;
import com.xytang.common.dubbo.NotificationRpcDTO;
import com.xytang.common.redis.util.RedisOperator;
import com.xytang.blog.service.NotificationService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import com.baomidou.dynamic.datasource.annotation.DS;
import org.apache.dubbo.rpc.RpcException;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import java.util.concurrent.TimeUnit;
import java.util.stream.Collectors;

/**
 * 博客评论服务实现：评论创建即对外可见（无审核），支持本人/管理员删除与管理列表。
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class CommentServiceImpl implements CommentService {

    /** 评论数 Redis 计数 Key 前缀（与 ArticleServiceImpl 的 COMMENT_COUNT_KEY_PREFIX 对齐） */
    private static final String COMMENT_COUNT_KEY_PREFIX = "spring-cloud:blog:comment:count:";

    /** 评论数 Redis 计数 TTL 秒数（1h 基础值，加 ±10% 随机防雪崩） */
    private static final long COMMENT_COUNT_TTL_SECONDS = 60L * 60L;

    /** TTL 随机抖动分母：±10% 抖动（防缓存雪崩） */
    private static final int COMMENT_COUNT_TTL_JITTER_DENOMINATOR = 10;

    private final CommentMapper commentMapper;
    private final CommentLikeMapper likeMapper;
    private final CommentEsSyncService commentEsSyncService;
    /** 评论内容过滤器（XSS + 敏感词脱敏，入库前必过） */
    private final CommentContentFilter commentContentFilter;
    /**
     * 文章表 Mapper（本地校验文章存在/查作者/评论数基线回填）。
     * <p>合并后 article 与 comment 同属 blog 服务：文章存在性校验由 Dubbo 远程调用改为本地查询
     * （ArticleMapper 走 master=MySQL 数据源，评论 Mapper 走 comment=PG 数据源，@DS 各自切换互不干扰）。</p>
     */
    private final ArticleMapper articleMapper;
    private final RedisOperator redisOperator;

    /** 站内消息通知（本地服务，社交模块随 blog 承载），评论/回复成功后触发站内信。 */
    private final NotificationService notificationService;

    /**
     * 分页查询文章对外可见（APPROVED）评论，并批量标注当前用户的点赞态与本人标记。
     * 按创建时间倒序（最新在前）：发表后刷新第一页即可见新评论（无审核，创建即 APPROVED），"加载更多"取更早评论。
     *
     * @param articleId     文章 ID
     * @param page          页码（从 1 开始）
     * @param size          每页条数
     * @param currentUserId 当前登录用户 ID（游客为 null）
     * @return 评论分页结果
     */
    @Override
    public PageResult<CommentVO> pageByArticle(Long articleId, int page, int size, Long currentUserId) {
        // 只查询 APPROVED 评论（兼容历史存量 PENDING/REJECTED 数据，新评论创建即 APPROVED）
        Page<Comment> commentPage = new Page<>(page, size);
        IPage<Comment> result = commentMapper.selectPage(commentPage, new LambdaQueryWrapper<Comment>()
                .eq(Comment::getArticleId, articleId)
                .eq(Comment::getStatus, CommentStatus.APPROVED)
                .orderByDesc(Comment::getCreateTime));
        // 批量解析当前用户已点赞的评论 ID，避免逐条判断产生 N+1 查询
        Set<Long> likedIds = resolveLikedIds(result.getRecords(), currentUserId);
        List<CommentVO> list = result.getRecords().stream()
                .map(c -> toVO(c, likedIds, currentUserId))
                .collect(Collectors.toList());
        return PageResult.of(list, result.getTotal(), (int) result.getCurrent(), (int) result.getSize());
    }

    /**
     * 发表一级评论：内容过滤后入库，创建即对外可见（APPROVED），评论数 +1 并同步 ES。
     *
     * @param dto    评论入参（文章、内容、昵称、头像）
     * @param userId 当前登录用户 ID
     * @param ip     客户端真实 IP（反垃圾溯源）
     * @param ua     User-Agent（反垃圾溯源）
     * @return 评论 VO
     */
    @Override
    public CommentVO create(CommentCreateDTO dto, Long userId, String ip, String ua) {
        // 1. 校验所属文章存在，防止评论挂在已删除文章下
        requireArticleExists(dto.getArticleId());
        Comment comment = new Comment();
        comment.setArticleId(dto.getArticleId());
        comment.setArticleTitle(dto.getArticleTitle());
        comment.setUserId(userId);
        comment.setNickname(dto.getNickname());
        comment.setAvatar(dto.getAvatar());
        // 一级评论：父评论与被回复评论均置 0
        comment.setParentId(0L);
        comment.setReplyToId(0L);
        comment.setReplyToNickname("");
        // 安全约束：评论内容先经 XSS + 敏感词过滤，脱敏纯文本落库
        comment.setContent(commentContentFilter.sanitize(dto.getContent()));
        // 评论创建即对外可见（无审核环节），故直接置 APPROVED
        comment.setStatus(CommentStatus.APPROVED);
        comment.setIp(ip);
        comment.setUserAgent(ua);
        comment.setLikes(0L);
        commentMapper.insert(comment);
        // 创建即生效：评论数 +1（Redis 计数，供文章详情读取）+ 同步 ES 入索引
        countAfterCommit(comment.getArticleId(), 1);
        commentEsSyncService.syncComment(comment.getId());
        // 评论落库后通知文章作者（尽力而为，失败仅日志不影响主流程）
        notifyCommentCreated(comment, userId);
        return toVO(comment, Set.of(), userId);
    }

    /**
     * 回复评论：校验父评论与文章存在后写入二级评论，创建即对外可见（APPROVED）。
     *
     * @param commentId 被回复的评论 ID（指向一级评论，形成二级嵌套）
     * @param dto      回复入参（文章、父评论、被回复者昵称、内容）
     * @param userId   当前登录用户 ID
     * @param ip       客户端真实 IP（反垃圾溯源）
     * @param ua       User-Agent（反垃圾溯源）
     * @return 评论 VO
     */
    @Override
    public CommentVO reply(Long commentId, CommentReplyDTO dto, Long userId, String ip, String ua) {
        // 1. 校验被回复的评论存在，防止回复已删除/不存在的评论
        Comment parent = requireComment(commentId);
        // 2. 校验所属文章存在
        requireArticleExists(dto.getArticleId());
        Comment comment = new Comment();
        comment.setArticleId(dto.getArticleId());
        comment.setArticleTitle(dto.getArticleTitle());
        comment.setUserId(userId);
        comment.setNickname(dto.getNickname());
        comment.setAvatar(dto.getAvatar());
        // 二级回复：parent_id 指向一级评论，reply_to_id 指向被回复的评论（供 @ 通知联动）
        comment.setParentId(parent.getId());
        comment.setReplyToId(commentId);
        comment.setReplyToNickname(dto.getReplyTo());
        // 安全约束：评论内容先经 XSS + 敏感词过滤，脱敏纯文本落库
        comment.setContent(commentContentFilter.sanitize(dto.getContent()));
        // 回复创建即对外可见（无审核环节）
        comment.setStatus(CommentStatus.APPROVED);
        comment.setIp(ip);
        comment.setUserAgent(ua);
        comment.setLikes(0L);
        commentMapper.insert(comment);
        // 创建即生效：评论数 +1 + 同步 ES 入索引
        countAfterCommit(comment.getArticleId(), 1);
        commentEsSyncService.syncComment(comment.getId());
        // 回复落库后通知被回复评论的作者（尽力而为，失败仅日志不影响主流程）
        notifyReplyCreated(comment, parent, userId);
        return toVO(comment, Set.of(), userId);
    }

    /**
     * 点赞/取消点赞（幂等）：已点赞则取消，未点赞则新增并计数 +1。
     *
     * <p>幂等与并发安全依赖 blog_comment_like 表 (comment_id, user_id) 唯一索引：
     * 并发重复插入会命中唯一索引抛出 DuplicateKeyException，此时按"已点赞"兜底返回。</p>
     *
     * @param commentId 评论 ID
     * @param userId    当前登录用户 ID
     * @return true=本次执行后为已点赞，false=本次执行后为未点赞
     */
    @Override
    // 评论点赞仅操作 PG 评论库（CommentLikeMapper @DS("comment")），不跨库，故不加绑 master 的 @Transactional
    @DS("comment")
    public boolean toggleLike(Long commentId, Long userId) {
        requireComment(commentId);
        // 1. 查询当前用户是否已点赞（唯一索引保证同一用户对同一评论最多一条记录）
        CommentLike record = likeMapper.selectOne(new LambdaQueryWrapper<CommentLike>()
                .eq(CommentLike::getCommentId, commentId)
                .eq(CommentLike::getUserId, userId)
                .last("LIMIT 1"));
        if (record == null) {
            // 2. 未点赞：插入点赞记录并给评论点赞数 +1
            CommentLike insert = new CommentLike();
            insert.setCommentId(commentId);
            insert.setUserId(userId);
            try {
                likeMapper.insert(insert);
                commentMapper.update(null, new LambdaUpdateWrapper<Comment>()
                        .eq(Comment::getId, commentId)
                        .setSql("likes = likes + 1"));
                return true;
            } catch (DuplicateKeyException e) {
                // 并发下重复插入命中唯一索引，视为本次已点赞，返回相同语义保证幂等
                return false;
            }
        }
        // 3. 已点赞：删除点赞记录并给评论点赞数 -1（下限 0，防止脏数据导致负数）
        likeMapper.deleteById(record.getId());
        commentMapper.update(null, new LambdaUpdateWrapper<Comment>()
                .eq(Comment::getId, commentId)
                .setSql("likes = CASE WHEN likes > 0 THEN likes - 1 ELSE 0 END"));
        return false;
    }

    /**
     * 删除评论（本人或管理员）：软删目标评论并级联其全部二级回复，
     * 对其中已对外可见（APPROVED）的评论数做 DECR，并从 ES 索引移除。
     *
     * <p>越权防护：仅评论本人或 ADMIN 可删，其他用户按无权限拒绝。
     * 软删走 MyBatis-Plus {@code @TableLogic}（deleted=1），列表查询自动过滤。</p>
     *
     * @param commentId 评论 ID
     * @param userId    当前登录用户 ID
     */
    @Override
    // 删除仅操作 PG 评论库 + Redis 计数 + ES，不跨 MySQL，故不加绑 master 的 @Transactional
    @DS("comment")
    public void deleteComment(Long commentId, Long userId) {
        Comment root = requireComment(commentId);
        // 1. 越权防护：本人或管理员方可删除
        boolean isOwn = Objects.equals(root.getUserId(), userId);
        boolean isAdmin = StpUtil.hasRole("ADMIN");
        if (!isOwn && !isAdmin) {
            throw new BizException(BizCode.AUTH_PERMISSION_DENIED);
        }
        // 2. 收集级联删除集：一级评论 + 其全部后代回复（BFS 按 parent_id 逐层收集，
        //    覆盖"回复的回复"等任意嵌套层级，保证根评论删除后所有回复一并消失）
        List<Long> ids = new ArrayList<>();
        ids.add(commentId);
        List<Long> frontier = List.of(commentId);
        while (!frontier.isEmpty()) {
            List<Comment> children = commentMapper.selectList(new LambdaQueryWrapper<Comment>()
                    .in(Comment::getParentId, frontier));
            frontier = children.stream().map(Comment::getId).collect(Collectors.toList());
            ids.addAll(frontier);
        }
        // 3. 统计被删评论中已对外可见的数量，用于评论数 DECR（创建时每条 APPROVED 已 INCR）
        int approvedCount = (int) ids.stream()
                .map(commentMapper::selectById)
                .filter(comment -> comment != null && Objects.equals(CommentStatus.APPROVED, comment.getStatus()))
                .count();
        // 4. 逻辑删除（@TableLogic 置 deleted=1，查询自动过滤；deleteByIds 是 BaseMapper 逻辑删除方法）
        commentMapper.deleteByIds(ids);
        // 5. 从 ES 索引移除被删评论（含级联回复）
        ids.forEach(commentEsSyncService::removeComment);
        // 6. 评论数 DECR（仅统计已对外可见的评论）
        if (approvedCount > 0) {
            countAfterCommit(root.getArticleId(), -approvedCount);
        }
        // 7. 删除审计（配合 Controller @OperationLog 的"操作人/时间/IP/评论 ID"，此处补充"级联范围/文章 ID"，
        //    保证一条删除操作的全量范围可追溯，防止"无记录的全量不可见"再次发生）
        log.info("评论删除审计: operatorId={}, targetCommentId={}, cascadeSize={}, articleId={}",
                userId, commentId, ids.size(), root.getArticleId());
    }

    /**
     * 按用户分页查询"我的评论"（含所属文章标题），按创建时间倒序。
     *
     * @param userId 当前登录用户 ID
     * @param page   页码（从 1 开始）
     * @param size   每页条数
     * @return "我的评论"分页结果
     */
    @Override
    public PageResult<CommentMyVO> pageMyComments(Long userId, int page, int size) {
        Page<Comment> commentPage = new Page<>(page, size);
        IPage<Comment> result = commentMapper.selectPage(commentPage, new LambdaQueryWrapper<Comment>()
                .eq(Comment::getUserId, userId)
                .orderByDesc(Comment::getCreateTime));
        List<CommentMyVO> list = result.getRecords().stream()
                .map(this::toMyVO)
                .collect(Collectors.toList());
        return PageResult.of(list, result.getTotal(), (int) result.getCurrent(), (int) result.getSize());
    }

    /**
     * 全量评论分页（管理员运营处置）：含一级/二级评论，按创建时间倒序，软删记录自动过滤。
     *
     * @param page 页码（从 1 开始）
     * @param size 每页条数
     * @return 评论分页结果（不标注点赞态/本人标记）
     */
    @Override
    @DS("comment")
    public PageResult<CommentVO> pageAll(int page, int size) {
        Page<Comment> commentPage = new Page<>(page, size);
        IPage<Comment> result = commentMapper.selectPage(commentPage, new LambdaQueryWrapper<Comment>()
                .orderByDesc(Comment::getCreateTime));
        List<CommentVO> list = result.getRecords().stream()
                .map(c -> toVO(c, Set.of(), null))
                .collect(Collectors.toList());
        return PageResult.of(list, result.getTotal(), (int) result.getCurrent(), (int) result.getSize());
    }

    /**
     * 评论数 Redis 计数（创建即 +1 / 删除 -N）。
     *
     * <p>评论在 PG、文章在 MySQL 无法本地事务，评论数走 Redis 计数供文章详情读取；
     * 最终由评论数回写任务同步到 MySQL blog_article.comments。
     * （Key 不存在时先以 MySQL 基线回填再自增，避免首次 INCR 从 1 起跳丢历史计数。）</p>
     *
     * @param articleId 文章 ID
     * @param delta     增量（+1 创建 / -N 删除）
     */
    private void countAfterCommit(Long articleId, int delta) {
        adjustCommentCount(articleId, delta);
    }

    /**
     * 调整 Redis 评论数：Key 不存在时先以 MySQL 基线回填再自增，避免首次 INCR 从 1 起跳丢历史计数。
     *
     * @param articleId 文章 ID
     * @param delta     增量
     */
    private void adjustCommentCount(Long articleId, int delta) {
        String key = COMMENT_COUNT_KEY_PREFIX + articleId;
        if (Boolean.FALSE.equals(redisOperator.hasKey(key))) {
            Article article = articleMapper.selectById(articleId);
            long base = article == null ? 0L : Math.max(article.getComments(), 0L);
            long ttl = COMMENT_COUNT_TTL_SECONDS
                    + (long) (Math.random() * COMMENT_COUNT_TTL_SECONDS / COMMENT_COUNT_TTL_JITTER_DENOMINATOR);
            redisOperator.set(key, String.valueOf(base), ttl, TimeUnit.SECONDS);
        }
        if (delta >= 0) {
            redisOperator.increment(key);
        } else {
            redisOperator.decrement(key);
        }
    }

    // 校验文章存在：本地查 blog_article（ArticleMapper 走 master=MySQL），防止评论挂在已删除/不存在的文章下
    private void requireArticleExists(Long articleId) {
        if (articleMapper.selectById(articleId) == null) {
            throw new BizException(BizCode.CONTENT_NOT_FOUND, "文章不存在");
        }
    }

    // 查询文章作者 ID（本地查 blog_article），文章不存在返回 null
    private Long findArticleAuthorId(Long articleId) {
        Article article = articleMapper.selectById(articleId);
        return article == null ? null : article.getAuthorId();
    }

    // 评论落库后通知文章作者（尽力而为：Dubbo 失败仅记日志，不影响评论主流程）
    private void notifyCommentCreated(Comment comment, Long userId) {
        try {
            Long authorId = findArticleAuthorId(comment.getArticleId());
            // 作者不存在或自己评论自己时不通知
            if (authorId == null || authorId.equals(userId)) {
                return;
            }
            NotificationRpcDTO dto = new NotificationRpcDTO();
            dto.setReceiverId(authorId);
            dto.setSenderId(userId);
            dto.setSenderNickname(comment.getNickname());
            dto.setEventType(NotificationRpcDTO.EVENT_COMMENT);
            dto.setTargetType(NotificationRpcDTO.TARGET_ARTICLE);
            dto.setTargetId(comment.getArticleId());
            dto.setTargetTitle(comment.getArticleTitle());
            notificationService.notify(dto);
        } catch (RpcException e) {
            log.warn("评论通知发送失败: {}", e.getMessage());
        }
    }

    // 回复落库后通知被回复评论的作者（尽力而为：Dubbo 失败仅记日志，不影响回复主流程）
    private void notifyReplyCreated(Comment reply, Comment parent, Long userId) {
        Long receiverId = parent.getUserId();
        // 被回复人不存在或自己回复自己时不通知
        if (receiverId == null || receiverId.equals(userId)) {
            return;
        }
        try {
            NotificationRpcDTO dto = new NotificationRpcDTO();
            dto.setReceiverId(receiverId);
            dto.setSenderId(userId);
            dto.setSenderNickname(reply.getNickname());
            dto.setEventType(NotificationRpcDTO.EVENT_REPLY);
            dto.setTargetType(NotificationRpcDTO.TARGET_ARTICLE);
            dto.setTargetId(reply.getArticleId());
            dto.setTargetTitle(reply.getArticleTitle());
            notificationService.notify(dto);
        } catch (RpcException e) {
            log.warn("回复通知发送失败: {}", e.getMessage());
        }
    }

    // 校验评论存在并返回，不存在时抛业务异常，避免后续对空对象操作
    private Comment requireComment(Long commentId) {
        Comment comment = commentMapper.selectById(commentId);
        if (comment == null) {
            throw new BizException(BizCode.CONTENT_NOT_FOUND);
        }
        return comment;
    }

    // 批量解析当前用户已点赞的评论 ID：一次 IN 查询避免逐条判断的 N+1 问题
    private Set<Long> resolveLikedIds(List<Comment> comments, Long currentUserId) {
        if (currentUserId == null || comments.isEmpty()) {
            return Set.of();
        }
        List<Long> ids = comments.stream().map(Comment::getId).collect(Collectors.toList());
        return likeMapper.selectList(new LambdaQueryWrapper<CommentLike>()
                        .eq(CommentLike::getUserId, currentUserId)
                        .in(CommentLike::getCommentId, ids))
                .stream()
                .map(CommentLike::getCommentId)
                .collect(Collectors.toSet());
    }

    // 实体转评论区 VO：雪花 ID 转 String 避免前端 JS 精度丢失；一级评论 parentId 归一为 null；
    // mine 标记当前用户是否评论本人（供前端展示删除入口）；currentUserId 为 null 时（游客/管理列表）mine=false
    private CommentVO toVO(Comment comment, Set<Long> likedIds, Long currentUserId) {
        CommentVO vo = new CommentVO();
        vo.setId(String.valueOf(comment.getId()));
        vo.setArticleId(String.valueOf(comment.getArticleId()));
        vo.setParentId(comment.getParentId() == null || comment.getParentId() == 0L
                ? null : String.valueOf(comment.getParentId()));
        vo.setReplyTo(comment.getReplyToNickname());
        vo.setNickname(comment.getNickname());
        vo.setAvatar(comment.getAvatar());
        vo.setContent(comment.getContent());
        vo.setLikeCount(comment.getLikes());
        vo.setLiked(likedIds.contains(comment.getId()));
        vo.setMine(currentUserId != null && Objects.equals(comment.getUserId(), currentUserId));
        vo.setCreatedAt(comment.getCreateTime());
        return vo;
    }

    // 实体转"我的评论" VO：保留状态位供前端展示（对外可见评论恒为 2）
    private CommentMyVO toMyVO(Comment comment) {
        CommentMyVO vo = new CommentMyVO();
        vo.setId(String.valueOf(comment.getId()));
        vo.setArticleId(String.valueOf(comment.getArticleId()));
        vo.setArticleTitle(comment.getArticleTitle());
        vo.setContent(comment.getContent());
        vo.setLikeCount(comment.getLikes());
        vo.setStatus(comment.getStatus().getCode());
        vo.setStatusText(comment.getStatus().getDesc());
        vo.setCreatedAt(comment.getCreateTime());
        return vo;
    }
}