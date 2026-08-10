package com.xytang.blog.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.xytang.blog.entity.Article;
import com.xytang.blog.mapper.ArticleMapper;
import com.xytang.blog.dto.CommentAuditDTO;
import com.xytang.blog.dto.CommentCreateDTO;
import com.xytang.blog.dto.CommentReplyDTO;
import com.xytang.blog.entity.Comment;
import com.xytang.blog.entity.CommentLike;
import com.xytang.blog.es.CommentEsSyncService;
import com.xytang.blog.mapper.CommentLikeMapper;
import com.xytang.blog.mapper.CommentMapper;
import com.xytang.blog.service.CommentService;
import com.xytang.blog.vo.CommentMyVO;
import com.xytang.blog.vo.CommentVO;
import com.xytang.common.core.exception.BizException;
import com.xytang.common.core.response.BizCode;
import com.xytang.common.core.response.PageResult;
import com.xytang.common.dubbo.NotificationRpcDTO;
import com.xytang.blog.service.NotificationService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import com.baomidou.dynamic.datasource.annotation.DS;
import org.apache.dubbo.rpc.RpcException;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Service;

import java.util.List;
import java.util.Objects;
import java.util.Set;
import java.util.concurrent.TimeUnit;
import java.util.stream.Collectors;

/**
 * 博客评论服务实现。
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class CommentServiceImpl implements CommentService {

    /** 评论状态：待审核 */
    private static final int STATUS_PENDING = 1;

    /** 评论状态：已审核（对外可见） */
    private static final int STATUS_APPROVED = 2;

    /** 评论数 Redis 计数 Key 前缀（与 ArticleServiceImpl 的 COMMENT_COUNT_KEY_PREFIX 对齐） */
    private static final String COMMENT_COUNT_KEY_PREFIX = "spring-cloud:blog:comment:count:";

    /** 评论数 Redis 计数 TTL 秒数（1h 基础值，加 ±10% 随机防雪崩） */
    private static final long COMMENT_COUNT_TTL_SECONDS = 60L * 60L;

    /** TTL 随机抖动分母：±10% 抖动（防缓存雪崩） */
    private static final int COMMENT_COUNT_TTL_JITTER_DENOMINATOR = 10;

    private final CommentMapper commentMapper;
    private final CommentLikeMapper likeMapper;
    private final CommentEsSyncService commentEsSyncService;
    /**
     * 文章表 Mapper（本地校验文章存在/查作者/评论数基线回填）。
     * <p>合并后 article 与 comment 同属 blog 服务：文章存在性校验由 Dubbo 远程调用改为本地查询
     * （ArticleMapper 走 master=MySQL 数据源，评论 Mapper 走 comment=PG 数据源，@DS 各自切换互不干扰）。</p>
     */
    private final ArticleMapper articleMapper;
    /** Redis 模板（评论数计数：审核通过 INCR，供文章详情读取） */
    private final StringRedisTemplate stringRedisTemplate;

    /** 站内消息通知（本地服务，社交模块随 blog 承载），评论/回复成功后触发站内信。 */
    private final NotificationService notificationService;

    /**
     * 分页查询文章已审核（APPROVED）评论，并批量标注当前用户的点赞态。
     *
     * @param articleId     文章 ID
     * @param page          页码（从 1 开始）
     * @param size          每页条数
     * @param currentUserId 当前登录用户 ID（游客为 null）
     * @return 评论分页结果
     */
    @Override
    public PageResult<CommentVO> pageByArticle(Long articleId, int page, int size, Long currentUserId) {
        // 只查询已审核（APPROVED）评论，待审核/驳回的评论不对游客与普通用户展示
        Page<Comment> commentPage = new Page<>(page, size);
        IPage<Comment> result = commentMapper.selectPage(commentPage, new LambdaQueryWrapper<Comment>()
                .eq(Comment::getArticleId, articleId)
                .eq(Comment::getStatus, STATUS_APPROVED)
                .orderByAsc(Comment::getCreateTime));
        // 批量解析当前用户已点赞的评论 ID，避免逐条判断产生 N+1 查询
        Set<Long> likedIds = resolveLikedIds(result.getRecords(), currentUserId);
        List<CommentVO> list = result.getRecords().stream()
                .map(c -> toVO(c, likedIds))
                .collect(Collectors.toList());
        return PageResult.of(list, result.getTotal(), (int) result.getCurrent(), (int) result.getSize());
    }

    /**
     * 发表一级评论，默认进入待审核（PENDING），入库前记录 IP 与 UA 用于反垃圾溯源。
     *
     * @param dto    评论入参（文章、内容、昵称、头像）
     * @param userId 当前登录用户 ID
     * @param ip     客户端真实 IP（反垃圾溯源）
     * @param ua     User-Agent（反垃圾溯源）
     * @return 评论 VO
     */
    @Override
    public CommentVO create(CommentCreateDTO dto, Long userId, String ip, String ua) {
        // 1. 校验所属文章存在（Dubbo 远程调用 article 服务），防止评论挂在已删除文章下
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
        // 安全约束：评论内容按需求规划应经敏感词 + XSS 过滤后存纯文本，骨架阶段直接落库，过滤逻辑待接入
        comment.setContent(dto.getContent());
        // 新评论默认待审核（PENDING），管理员审核通过后才对外可见
        comment.setStatus(STATUS_PENDING);
        comment.setIp(ip);
        comment.setUserAgent(ua);
        comment.setLikes(0L);
        commentMapper.insert(comment);
        // 评论落库后通知文章作者（尽力而为，失败仅日志不影响主流程）
        notifyCommentCreated(comment, userId);
        return toVO(comment, Set.of());
    }

    /**
     * 回复评论：校验父评论与文章存在后写入二级评论，默认进入待审核（PENDING）。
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
        // 2. 校验所属文章存在（Dubbo 远程调用 article 服务）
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
        // 安全约束：评论内容按需求规划应经敏感词 + XSS 过滤后存纯文本，骨架阶段直接落库，过滤逻辑待接入
        comment.setContent(dto.getContent());
        // 新回复默认待审核（PENDING），管理员审核通过后才对外可见
        comment.setStatus(STATUS_PENDING);
        comment.setIp(ip);
        comment.setUserAgent(ua);
        comment.setLikes(0L);
        commentMapper.insert(comment);
        // 回复落库后通知被回复评论的作者（尽力而为，失败仅日志不影响主流程）
        notifyReplyCreated(comment, parent, userId);
        return toVO(comment, Set.of());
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
     * 分页查询待审核（PENDING）评论供管理员处理，按创建时间正序（先提审的先审）。
     *
     * @param page 页码（从 1 开始）
     * @param size 每页条数
     * @return 待审核评论分页结果
     */
    @Override
    public PageResult<CommentVO> pagePending(int page, int size) {
        Page<Comment> commentPage = new Page<>(page, size);
        IPage<Comment> result = commentMapper.selectPage(commentPage, new LambdaQueryWrapper<Comment>()
                .eq(Comment::getStatus, STATUS_PENDING)
                .orderByAsc(Comment::getCreateTime));
        List<CommentVO> list = result.getRecords().stream()
                .map(c -> toVO(c, Set.of()))
                .collect(Collectors.toList());
        return PageResult.of(list, result.getTotal(), (int) result.getCurrent(), (int) result.getSize());
    }

    /**
     * 审核评论：仅待审核状态可流转（通过后对外可见，驳回后不再展示），审核结果落库。
     *
     * @param commentId 评论 ID
     * @param dto       审核入参（2=通过 3=驳回）
     */
    @Override
    // 审核仅操作 PG 评论库（状态更新）+ Redis 计数（评论数 INCR），不跨 MySQL，故用 @DS 切 comment 数据源、不加绑 master 事务
    @DS("comment")
    public void audit(Long commentId, CommentAuditDTO dto) {
        Comment comment = requireComment(commentId);
        // 状态机约束：仅待审核（PENDING）评论可被审核，二次审核或已办结评论直接拒绝
        if (!Objects.equals(STATUS_PENDING, comment.getStatus())) {
            throw new BizException(BizCode.CONTENT_STATUS_INVALID);
        }
        comment.setStatus(dto.getStatus());
        commentMapper.updateById(comment);
        // 审核后同步 ES：通过（→2）入索引，驳回（→3）syncComment 自会从索引移除
        syncAfterCommit(commentId);
        // 评论数计数：审核通过（→2）时评论数 +1（PENDING 不计数，驳回不加不减）。
        // 评论在 PG、文章在 MySQL 无法本地事务，评论数走 Redis 计数供文章详情读取（与阅读量同模式）
        if (Objects.equals(STATUS_APPROVED, dto.getStatus())) {
            countAfterCommit(comment.getArticleId(), 1);
        }
    }

    /**
     * 评论数 Redis 计数（审核通过 +1 / 驳回删除 -1）。
     *
     * <p>审核仅操作 PG 评论库 + Redis，不跨库故无声明式事务，直接执行计数；
     * Redis 计数与文章详情读取解耦，最终由评论数回写任务同步到 MySQL blog_article.comments。
     * （Key 不存在时先以 MySQL 基线回填再自增，避免首次 INCR 从 1 起跳丢历史计数。）</p>
     *
     * @param articleId 文章 ID
     * @param delta     增量（+1 通过 / -1 驳回删除）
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
        if (Boolean.FALSE.equals(stringRedisTemplate.hasKey(key))) {
            Article article = articleMapper.selectById(articleId);
            long base = article == null ? 0L : Math.max(article.getComments(), 0L);
            long ttl = COMMENT_COUNT_TTL_SECONDS
                    + (long) (Math.random() * COMMENT_COUNT_TTL_SECONDS / COMMENT_COUNT_TTL_JITTER_DENOMINATOR);
            stringRedisTemplate.opsForValue().set(key, String.valueOf(base), ttl, TimeUnit.SECONDS);
        }
        if (delta >= 0) {
            stringRedisTemplate.opsForValue().increment(key);
        } else {
            stringRedisTemplate.opsForValue().decrement(key);
        }
    }

    /**
     * 注册事务提交后的 ES 增量同步回调。
     *
     * <p>ES 同步禁止放在事务内（避免 ES 慢拖长事务与占用连接），故在事务提交后执行；
     * 同步失败由 blog_es_sync_task 兜底表接管，不影响业务事务。</p>
     *
     * @param commentId 评论 ID
     */
    private void syncAfterCommit(Long commentId) {
        // 审核无声明式事务（PG 单库操作），直接同步 ES（通过 → 入索引，驳回 → 从索引移除）
        commentEsSyncService.syncComment(commentId);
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

    // 实体转评论区 VO：雪花 ID 转 String 避免前端 JS 精度丢失；一级评论 parentId 归一为 null 便于前端识别
    private CommentVO toVO(Comment comment, Set<Long> likedIds) {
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
        vo.setCreatedAt(comment.getCreateTime());
        return vo;
    }

    // 实体转"我的评论" VO：保留状态位供前端展示审核结果（1=待审核 2=已审核 3=已驳回）
    private CommentMyVO toMyVO(Comment comment) {
        CommentMyVO vo = new CommentMyVO();
        vo.setId(String.valueOf(comment.getId()));
        vo.setArticleId(String.valueOf(comment.getArticleId()));
        vo.setArticleTitle(comment.getArticleTitle());
        vo.setContent(comment.getContent());
        vo.setLikeCount(comment.getLikes());
        vo.setStatus(comment.getStatus());
        vo.setCreatedAt(comment.getCreateTime());
        return vo;
    }
}