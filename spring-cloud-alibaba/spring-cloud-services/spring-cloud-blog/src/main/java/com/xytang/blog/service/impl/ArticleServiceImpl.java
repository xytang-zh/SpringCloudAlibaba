package com.xytang.blog.service.impl;

import cn.dev33.satoken.stp.StpUtil;
import cn.hutool.core.util.IdUtil;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.xytang.blog.config.HotWeightProperties;
import com.xytang.blog.dto.ArticleCreateDTO;
import com.xytang.blog.dto.ArticlePageQuery;
import com.xytang.blog.entity.Article;
import com.xytang.blog.enums.ArticleStatus;
import com.xytang.blog.entity.Favorite;
import com.xytang.blog.entity.LikeRecord;
import com.xytang.blog.es.ArticleEsSyncService;
import com.xytang.blog.mapper.ArticleMapper;
import com.xytang.blog.mapper.FavoriteMapper;
import com.xytang.blog.mapper.LikeRecordMapper;
import com.xytang.blog.service.ArticleService;
import com.xytang.blog.util.MarkdownTextUtil;
import com.xytang.blog.vo.ArticleDetailVO;
import com.xytang.blog.vo.ArticleStatsVO;
import com.xytang.blog.vo.ArticleVO;
import com.xytang.common.core.exception.BizException;
import com.xytang.common.core.exception.PermissionException;
import com.xytang.common.core.response.BizCode;
import com.xytang.common.core.response.PageResult;
import com.xytang.common.dubbo.NotificationRpcDTO;
import com.xytang.common.redis.util.RedisOperator;
import com.xytang.blog.service.NotificationService;
import com.xytang.common.mongo.document.ArticleDraftDoc;
import com.xytang.common.mongo.writer.MongoLogWriter;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.apache.dubbo.rpc.RpcException;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.springframework.util.StringUtils;

import java.time.LocalDateTime;
import java.util.Arrays;
import java.util.List;
import java.util.Objects;
import java.util.stream.Collectors;

/**
 * 博客文章服务实现：文章 CRUD、状态流转、点赞/收藏、统计与阅读量。
 *
 * <p>设计要点：列表使用 Caffeine 本地缓存抗热点；互动幂等依赖唯一索引 +
 * {@code DuplicateKeyException} 兜底；评论数经 Redis 计数（合并后 comment 库在 PG、
 * 文章库在 MySQL，跨库无法本地事务，评论数改为 Redis 计数 + 定时回写 MySQL，与阅读量计数同模式）。</p>
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class ArticleServiceImpl implements ArticleService {

    /** 阅读量 Redis 计数 Key 前缀（对齐缓存规范 spring-cloud:{service}:{biz}:{id}） */
    private static final String VIEWS_KEY_PREFIX = "spring-cloud:article:views:";

    /** 阅读量 Redis 计数 TTL 秒数（24h 基础值，加 ±10% 随机防雪崩） */
    private static final long VIEWS_TTL_SECONDS = 24L * 60L * 60L;

    /** TTL 随机抖动分母：±10% 抖动（防缓存雪崩） */
    private static final int VIEWS_TTL_JITTER_DENOMINATOR = 10;

    /** 评论数 Redis 计数 Key 前缀（对齐缓存规范 spring-cloud:{service}:{biz}:{id}；评论创建时由 comment 侧 INCR） */
    private static final String COMMENT_COUNT_KEY_PREFIX = "spring-cloud:blog:comment:count:";

    /** 评论数 Redis 计数 TTL 秒数（1h 基础值，加 ±10% 随机防雪崩） */
    private static final long COMMENT_COUNT_TTL_SECONDS = 60L * 60L;

    private final ArticleMapper articleMapper;
    private final LikeRecordMapper likeRecordMapper;
    private final FavoriteMapper favoriteMapper;
    private final com.github.benmanes.caffeine.cache.Cache<String, PageResult<ArticleVO>> articleListCache;
    private final HotWeightProperties hotWeight;
    private final ObjectProvider<MongoLogWriter> mongoLogWriterProvider;
    private final RedisOperator redisOperator;
    private final ArticleEsSyncService articleEsSyncService;

    /** 站内消息通知（本地服务，社交模块随 blog 承载），点赞/收藏成功后通知文章作者。 */
    private final NotificationService notificationService;

    /**
     * 分页查询已发布文章（按时间/热度排序），结果经 Caffeine 本地缓存抗热点。
     *
     * @param query 分页与过滤条件（排序方式/作者过滤）
     * @return 文章分页结果
     */
    @Override
    public PageResult<ArticleVO> page(ArticlePageQuery query) {
        // 1. 构造缓存 Key（排序 + 分页 + 作者过滤），命中本地缓存直接返回，避免热点列表反复打 DB
        String cacheKey = query.getSort() + ":" + query.getPage() + ":" + query.getSize()
                + ":" + (query.getAuthorIds() == null ? "" : query.getAuthorIds());
        PageResult<ArticleVO> cached = articleListCache.getIfPresent(cacheKey);
        if (cached != null) {
            return cached;
        }
        // 2. 未命中则查库：热度排序权重由 Nacos 动态注入，SQL 参数化防止注入
        Page<ArticleVO> page = new Page<>(query.getPage(), query.getSize());
        IPage<ArticleVO> result = articleMapper.selectPublishedPage(page, query.getSort(),
                hotWeight.getViews(), hotWeight.getLikes(),
                hotWeight.getFavorites(), hotWeight.getComments(),
                parseAuthorIds(query.getAuthorIds()));
        // 3. 写回缓存后返回（TTL 5 分钟，见 CaffeineConfig）
        PageResult<ArticleVO> vo = PageResult.of(result.getRecords(), result.getTotal(),
                Math.toIntExact(result.getCurrent()), Math.toIntExact(result.getSize()));
        articleListCache.put(cacheKey, vo);
        return vo;
    }

    /** 全量清空本地 Caffeine 文章列表缓存（写操作后调用，避免热点维度过多逐一失效）。 */
    private void evictArticleListCache() {
        articleListCache.invalidateAll();
    }

    /**
     * 查询文章详情（仅已发布可见，阅读量 +1，评论数经 Redis 计数聚合，
     * 登录时标注当前用户点赞/收藏态）。
     *
     * @param id            文章 ID
     * @param currentUserId 当前登录用户 ID（游客为 null，不标注点赞/收藏态）
     * @return 文章详情 VO
     * @throws BizException 文章不存在或未发布时抛出
     */
    @Override
    public ArticleDetailVO detail(Long id, Long currentUserId) {
        Article article = articleMapper.selectById(id);
        // 仅已发布文章对游客可见：草稿/已驳回一律视为不存在，避免泄露未公开内容
        if (article == null || !Objects.equals(ArticleStatus.PUBLISHED, article.getStatus())) {
            throw new BizException(BizCode.CONTENT_NOT_FOUND);
        }
        // 隐藏文章仅作者本人与管理角色可见，其余用户（含游客）视为不存在，避免泄露存在性
        if (isTrue(article.getIsHidden())) {
            boolean isOwner = currentUserId != null && Objects.equals(article.getAuthorId(), currentUserId);
            boolean isAdmin = currentUserId != null && StpUtil.hasRoleOr("ADMIN", "super_admin");
            if (!isOwner && !isAdmin) {
                throw new BizException(BizCode.CONTENT_NOT_FOUND);
            }
        }
        // 阅读量 +1：走 Redis 缓冲（INCR），避免高并发直写 MySQL；落库由 XXL-JOB 定时回写
        Long redisViews = incrementViews(id);
        ArticleDetailVO vo = new ArticleDetailVO();
        // 雪花 ID 转 String 返回，避免前端 JS Number 精度丢失
        vo.setId(String.valueOf(article.getId()));
        vo.setTitle(article.getTitle());
        vo.setContentMd(article.getContentMd());
        vo.setCoverImage(article.getCoverImage());
        vo.setAuthorId(String.valueOf(article.getAuthorId()));
        // 阅读量口径 = MySQL 已落库值 + Redis 缓冲增量
        vo.setViews(article.getViews() + redisViews);
        vo.setLikes(article.getLikes());
        vo.setFavorites(article.getFavorites());
        vo.setComments(resolveCommentCount(id));
        // 登录时标注当前用户点赞/收藏态（供前端按钮高亮），游客恒为 false
        vo.setLiked(currentUserId != null && userLikedArticle(id, currentUserId));
        vo.setFavorited(currentUserId != null && userFavoritedArticle(id, currentUserId));
        vo.setPublishTime(article.getPublishTime());
        return vo;
    }

    // 当前用户是否已点赞文章（一次等值查询，存在即已点赞）
    private boolean userLikedArticle(Long articleId, Long userId) {
        return likeRecordMapper.selectCount(new LambdaQueryWrapper<LikeRecord>()
                .eq(LikeRecord::getArticleId, articleId)
                .eq(LikeRecord::getUserId, userId)) > 0;
    }

    // 当前用户是否已收藏文章（一次等值查询，存在即已收藏）
    private boolean userFavoritedArticle(Long articleId, Long userId) {
        return favoriteMapper.selectCount(new LambdaQueryWrapper<Favorite>()
                .eq(Favorite::getArticleId, articleId)
                .eq(Favorite::getUserId, userId)) > 0;
    }

    /**
     * 阅读量 Redis 计数 +1（INCR 原子自增），并给新 Key 设置 TTL（±10% 随机防雪崩）。
     *
     * @param articleId 文章 ID
     * @return Redis 缓冲增量值（自增后的绝对值）
     */
    private long incrementViews(Long articleId) {
        String key = VIEWS_KEY_PREFIX + articleId;
        long increment = redisOperator.increment(key);
        if (increment <= 1L) {
            long ttl = VIEWS_TTL_SECONDS + (long) (Math.random() * VIEWS_TTL_SECONDS / VIEWS_TTL_JITTER_DENOMINATOR);
            redisOperator.expire(key, ttl, java.util.concurrent.TimeUnit.SECONDS);
        }
        return increment;
    }

    // 评论数读 Redis 计数：命中直接返回；未命中回填 MySQL blog_article.comments 作为基线。
    // 评论创建/删除时由 comment 侧对同一 Key 做 INCR/DECR（跨库不事务，Redis 计数解耦 MySQL 与 PG）
    private long resolveCommentCount(Long articleId) {
        String key = COMMENT_COUNT_KEY_PREFIX + articleId;
        String cached = redisOperator.get(key);
        if (cached != null) {
            return Long.parseLong(cached);
        }
        Article article = articleMapper.selectById(articleId);
        long fallback = article == null ? 0L : article.getComments();
        // 回填并设置 TTL（±10% 随机防雪崩），避免陈旧 Key 长期堆积
        long ttl = COMMENT_COUNT_TTL_SECONDS
                + (long) (Math.random() * COMMENT_COUNT_TTL_SECONDS / VIEWS_TTL_JITTER_DENOMINATOR);
        redisOperator.set(key, String.valueOf(fallback), ttl, java.util.concurrent.TimeUnit.SECONDS);
        return fallback;
    }

    /**
     * 注册事务提交后的 ES 增量同步回调。
     *
     * <p>ES 同步禁止放在事务内（避免 ES 慢拖长事务与占用连接），故在事务提交后执行；
     * 同步失败由 blog_es_sync_task 兜底表接管，不影响业务事务。</p>
     *
     * @param articleId 文章 ID
     */
    private void syncAfterCommit(Long articleId) {
        TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
            @Override
            public void afterCommit() {
                articleEsSyncService.syncArticle(articleId);
            }
        });
    }

    /**
     * 创建文章：状态缺省视为发布，发布时记录发布时间并初始化互动计数为 0。
     *
     * @param dto      文章创建入参
     * @param authorId 作者用户 ID（取自登录态）
     * @return 创建后的文章 VO
     */
    @Override
    @Transactional(rollbackFor = Exception.class)
    public ArticleVO create(ArticleCreateDTO dto, Long authorId) {
        // 状态缺省视为发布；发布走 t_article，草稿走 MongoDB article_draft（不再在 t_article 存草稿行）
        boolean published = dto.getStatus() == null || Objects.equals(ArticleStatus.PUBLISHED, dto.getStatus());
        if (published) {
            Article article = buildArticle(dto, authorId, ArticleStatus.PUBLISHED);
            article.setPublishTime(LocalDateTime.now());
            articleMapper.insert(article);
            // 事务提交后同步 ES（发布即入索引）
            syncAfterCommit(article.getId());
            evictArticleListCache();
            return toVO(article);
        }
        MongoLogWriter writer = mongoWriter();
        if (writer == null) {
            // Mongo 未装配（草稿能力不可用）：503 语义而非 404，提示用户稍后再试
            throw new BizException(BizCode.SERVICE_UNAVAILABLE, "日志存储暂不可用");
        }
        ArticleDraftDoc doc = toDraftDoc(dto, authorId, null);
        writer.saveArticleDraft(doc);
        return toDraftVO(doc);
    }

    /**
     * 更新文章（仅作者本人）：同步处理草稿/发布状态流转与发布时间。
     *
     * @param dto       文章更新入参
     * @param articleId 文章 ID
     * @param userId    当前登录用户 ID
     * @return 更新后的文章 VO
     * @throws BizException       文章不存在时抛出
     * @throws PermissionException 非作者越权编辑时抛出
     */
    @Override
    @Transactional(rollbackFor = Exception.class)
    public ArticleVO update(ArticleCreateDTO dto, Long articleId, Long userId) {
        Article article = articleMapper.selectById(articleId);
        // 越权防护：仅作者本人可编辑，防止通过 URL 篡改他人文章
        if (article != null) {
            if (!Objects.equals(article.getAuthorId(), userId)) {
                throw new PermissionException(BizCode.DATA_SCOPE_DENIED);
            }
            return updateArticle(dto, article);
        }
        // blog_article 无此 id：尝试按草稿（article_draft）处理
        return updateDraft(dto, articleId, userId);
    }

    /**
     * 更新 blog_article 正式文章：草稿→发布补发布时间；发布→草稿改为写入 MongoDB 草稿并删除 blog_article 行。
     *
     * @param dto     更新入参
     * @param article 已存在的文章实体
     * @return 更新后的文章 VO
     */
    private ArticleVO updateArticle(ArticleCreateDTO dto, Article article) {
        article.setTitle(dto.getTitle());
        article.setContentMd(dto.getContentMd());
        article.setSlug(dto.getSlug());
        article.setCoverImage(dto.getCoverImage());
        boolean published = dto.getStatus() == null || Objects.equals(ArticleStatus.PUBLISHED, dto.getStatus());
        if (published && !Objects.equals(ArticleStatus.PUBLISHED, article.getStatus())) {
            // 草稿 → 发布：补发布时间
            article.setStatus(ArticleStatus.PUBLISHED);
            article.setPublishTime(LocalDateTime.now());
            articleMapper.updateById(article);
            syncAfterCommit(article.getId());
            evictArticleListCache();
            return toVO(article);
        }
        if (!published && Objects.equals(ArticleStatus.PUBLISHED, article.getStatus())) {
            // 发布 → 草稿：内容迁入 article_draft，blog_article 行删除（草稿不再占用正式表）
            ArticleDraftDoc doc = toDraftDoc(dto, article.getAuthorId(), article.getId());
            MongoLogWriter writer = mongoWriter();
            if (writer == null) {
                // Mongo 未装配（草稿能力不可用）：503 语义而非 404，提示用户稍后再试
                throw new BizException(BizCode.SERVICE_UNAVAILABLE, "日志存储暂不可用");
            }
            writer.saveArticleDraft(doc);
            articleMapper.deleteById(article.getId());
            syncAfterCommit(article.getId());
            evictArticleListCache();
            return toDraftVO(doc);
        }
        articleMapper.updateById(article);
        syncAfterCommit(article.getId());
        evictArticleListCache();
        return toVO(article);
    }

    /**
     * 更新草稿（article_draft）：发布则落 blog_article 并删除草稿；仍为草稿则更新草稿文档。
     *
     * @param dto       更新入参
     * @param articleId 草稿主键（雪花 ID 的 Long 形式）
     * @param userId    当前登录用户 ID
     * @return 更新后的文章/草稿 VO
     */
    private ArticleVO updateDraft(ArticleCreateDTO dto, Long articleId, Long userId) {
        MongoLogWriter writer = mongoWriter();
        if (writer == null) {
            // Mongo 未装配（草稿能力不可用）：503 语义而非 404，提示用户稍后再试
            throw new BizException(BizCode.SERVICE_UNAVAILABLE, "日志存储暂不可用");
        }
        ArticleDraftDoc draft = writer.findArticleDraftById(String.valueOf(articleId));
        if (draft == null) {
            // 草稿确实不存在时仍为 404（与文章不存在语义一致）
            throw new BizException(BizCode.CONTENT_NOT_FOUND);
        }
        if (!Objects.equals(draft.getAuthorId(), userId)) {
            throw new PermissionException(BizCode.DATA_SCOPE_DENIED);
        }
        boolean published = dto.getStatus() == null || Objects.equals(ArticleStatus.PUBLISHED, dto.getStatus());
        if (published) {
            // 草稿 → 发布：内容写入 blog_article，删除草稿文档
            Article article = buildArticle(dto, userId, ArticleStatus.PUBLISHED);
            article.setPublishTime(LocalDateTime.now());
            articleMapper.insert(article);
            writer.deleteArticleDraft(draft.getId());
            syncAfterCommit(article.getId());
            evictArticleListCache();
            return toVO(article);
        }
        draft.setTitle(dto.getTitle());
        draft.setContentMd(dto.getContentMd());
        draft.setUpdateTime(LocalDateTime.now());
        writer.saveArticleDraft(draft);
        return toDraftVO(draft);
    }

    /**
     * 分页查询当前用户已发布的文章（按作者隔离，发布时间倒序）。
     *
     * @param userId 用户 ID
     * @param page   页码，从 1 开始
     * @param size   每页条数
     * @return 文章分页结果
     */
    @Override
    public PageResult<ArticleVO> pageMyArticles(Long userId, int page, int size) {
        // 按作者隔离 + 仅已发布状态，按发布时间倒序
        Page<Article> articlePage = new Page<>(page, size);
        IPage<Article> result = articleMapper.selectPage(articlePage, new LambdaQueryWrapper<Article>()
                .eq(Article::getAuthorId, userId)
                .eq(Article::getStatus, ArticleStatus.PUBLISHED)
                .orderByDesc(Article::getPublishTime));
        return toPageResult(result);
    }

    /**
     * 分页查询当前用户的草稿文章（仅作者个人可见，按更新时间倒序）。
     *
     * @param userId 用户 ID
     * @param page   页码，从 1 开始
     * @param size   每页条数
     * @return 草稿分页结果
     */
    @Override
    public PageResult<ArticleVO> pageMyDrafts(Long userId, int page, int size) {
        // 草稿存 MongoDB article_draft：按作者隔离 + 更新时间倒序（最近编辑的排前面）
        MongoLogWriter writer = mongoWriter();
        if (writer == null) {
            return PageResult.of(List.of(), 0L, page, size);
        }
        List<ArticleDraftDoc> drafts = writer.findArticleDraftsByAuthor(userId);
        int from = (page - 1) * size;
        int to = Math.min(from + size, drafts.size());
        List<ArticleVO> list = from >= drafts.size() ? List.of()
                : drafts.subList(from, to).stream().map(this::toDraftVO).collect(Collectors.toList());
        return PageResult.of(list, (long) drafts.size(), page, size);
    }

    /**
     * 分页查询当前用户点赞过的文章（先查点赞记录再批量回查已发布文章）。
     *
     * @param userId 用户 ID
     * @param page   页码，从 1 开始
     * @param size   每页条数
     * @return 点赞文章分页结果
     */
    @Override
    public PageResult<ArticleVO> pageMyLikes(Long userId, int page, int size) {
        // 1. 先按用户分页查询点赞记录（按点赞时间倒序）
        Page<LikeRecord> likePage = new Page<>(page, size);
        IPage<LikeRecord> result = likeRecordMapper.selectPage(likePage, new LambdaQueryWrapper<LikeRecord>()
                .eq(LikeRecord::getUserId, userId)
                .orderByDesc(LikeRecord::getCreateTime));
        // 2. 收集去重后的文章 ID，批量回查已发布文章（过滤已删除/下线的）
        List<Long> articleIds = result.getRecords().stream()
                .map(LikeRecord::getArticleId)
                .distinct()
                .collect(Collectors.toList());
        List<ArticleVO> list = queryByIds(articleIds);
        return PageResult.of(list, result.getTotal(), (int) result.getCurrent(), (int) result.getSize());
    }

    /**
     * 分页查询当前用户收藏过的文章（先查收藏记录再批量回查已发布文章）。
     *
     * @param userId 用户 ID
     * @param page   页码，从 1 开始
     * @param size   每页条数
     * @return 收藏文章分页结果
     */
    @Override
    public PageResult<ArticleVO> pageMyFavorites(Long userId, int page, int size) {
        // 1. 先按用户分页查询收藏记录（按收藏时间倒序）
        Page<Favorite> favoritePage = new Page<>(page, size);
        IPage<Favorite> result = favoriteMapper.selectPage(favoritePage, new LambdaQueryWrapper<Favorite>()
                .eq(Favorite::getUserId, userId)
                .orderByDesc(Favorite::getCreateTime));
        // 2. 收集去重后的文章 ID，批量回查已发布文章（过滤已删除/下线的）
        List<Long> articleIds = result.getRecords().stream()
                .map(Favorite::getArticleId)
                .distinct()
                .collect(Collectors.toList());
        List<ArticleVO> list = queryByIds(articleIds);
        return PageResult.of(list, result.getTotal(), (int) result.getCurrent(), (int) result.getSize());
    }

    /**
     * 统计文章整体数据（总数/已发布/草稿/点赞/收藏，无审核环节）。
     *
     * @return 文章统计 VO
     */
    @Override
    public ArticleStatsVO stats() {
        ArticleStatsVO vo = new ArticleStatsVO();
        vo.setTotalArticles(articleMapper.selectCount(new LambdaQueryWrapper<Article>()));
        vo.setPublishedArticles(articleMapper.selectCount(new LambdaQueryWrapper<Article>()
                .eq(Article::getStatus, ArticleStatus.PUBLISHED)));
        vo.setDraftArticles(articleMapper.selectCount(new LambdaQueryWrapper<Article>()
                .eq(Article::getStatus, ArticleStatus.DRAFT)));
        vo.setTotalLikes(likeRecordMapper.selectCount(new LambdaQueryWrapper<LikeRecord>()));
        vo.setTotalFavorites(favoriteMapper.selectCount(new LambdaQueryWrapper<Favorite>()));
        return vo;
    }

    /**
     * 获取文章用于编辑（仅作者本人，含草稿态，非法作者拒绝）。
     *
     * @param articleId 文章 ID
     * @param userId    当前登录用户 ID
     * @return 文章详情 VO（含 Markdown 原文）
     * @throws BizException       文章不存在时抛出
     * @throws PermissionException 非作者越权访问时抛出
     */
    @Override
    public ArticleDetailVO getForEdit(Long articleId, Long userId) {
        // 草稿优先从 article_draft 读取；无则回退 t_article（正式文章）
        MongoLogWriter writer = mongoWriter();
        ArticleDraftDoc draft = writer == null ? null : writer.findArticleDraftById(String.valueOf(articleId));
        if (draft != null) {
            if (!Objects.equals(draft.getAuthorId(), userId)) {
                throw new PermissionException(BizCode.DATA_SCOPE_DENIED);
            }
            return toDraftDetailVO(draft);
        }
        Article article = articleMapper.selectById(articleId);
        if (article == null) {
            throw new BizException(BizCode.CONTENT_NOT_FOUND);
        }
        if (!Objects.equals(article.getAuthorId(), userId)) {
            throw new PermissionException(BizCode.DATA_SCOPE_DENIED);
        }
        ArticleDetailVO vo = new ArticleDetailVO();
        vo.setId(String.valueOf(article.getId()));
        vo.setTitle(article.getTitle());
        vo.setContentMd(article.getContentMd());
        vo.setCoverImage(article.getCoverImage());
        vo.setAuthorId(String.valueOf(article.getAuthorId()));
        vo.setViews(article.getViews());
        vo.setLikes(article.getLikes());
        vo.setFavorites(article.getFavorites());
        vo.setComments(article.getComments());
        vo.setPublishTime(article.getPublishTime());
        return vo;
    }

    /**
     * 删除文章（物理删除，仅作者本人可操作）。
     *
     * @param articleId 文章 ID
     * @param userId    当前登录用户 ID
     * @throws BizException       文章不存在时抛出
     * @throws PermissionException 非作者越权删除时抛出
     */
    @Override
    @Transactional(rollbackFor = Exception.class)
    public void delete(Long articleId, Long userId) {
        Article article = articleMapper.selectById(articleId);
        if (article == null) {
            throw new BizException(BizCode.CONTENT_NOT_FOUND);
        }
        if (!Objects.equals(article.getAuthorId(), userId)) {
            throw new PermissionException(BizCode.DATA_SCOPE_DENIED);
        }
        articleMapper.deleteById(articleId);
        // 删除后从索引移除（syncArticle 查不到文章即删索引文档）
        syncAfterCommit(articleId);
        evictArticleListCache();
    }

    /**
     * 精选/取消精选（幂等）：作者本人或管理员可操作，已精选则取消，未精选则置为精选。
     *
     * <p>精选为运营位标记，不影响公开可见性；管理判定基于 Sa-Token 角色（ADMIN/super_admin）。</p>
     *
     * @param articleId 文章 ID
     * @param userId    当前登录用户 ID
     * @return true=本次已精选 false=本次已取消
     * @throws BizException       文章不存在时抛出
     * @throws PermissionException 非作者且非管理员越权时抛出
     */
    @Override
    @Transactional(rollbackFor = Exception.class)
    public boolean toggleFeature(Long articleId, Long userId) {
        Article article = getOwnedOrAdmin(articleId, userId);
        boolean nextFeatured = !isTrue(article.getIsFeatured());
        article.setIsFeatured(nextFeatured ? 1 : 0);
        articleMapper.updateById(article);
        evictArticleListCache();
        log.info("[Article] toggleFeature: articleId={} next={} operator={}", articleId, nextFeatured, userId);
        return nextFeatured;
    }

    /**
     * 隐藏/取消隐藏（幂等）：作者本人或管理员可操作，隐藏文章退出公开列表与搜索。
     *
     * <p>隐藏状态变化后同步 ES 索引（隐藏→从索引移除/取消隐藏→重新入索引），保证搜索结果一致。</p>
     *
     * @param articleId 文章 ID
     * @param userId    当前登录用户 ID
     * @return true=本次已隐藏 false=本次已取消隐藏
     * @throws BizException       文章不存在时抛出
     * @throws PermissionException 非作者且非管理员越权时抛出
     */
    @Override
    @Transactional(rollbackFor = Exception.class)
    public boolean toggleHide(Long articleId, Long userId) {
        Article article = getOwnedOrAdmin(articleId, userId);
        boolean nextHidden = !isTrue(article.getIsHidden());
        article.setIsHidden(nextHidden ? 1 : 0);
        articleMapper.updateById(article);
        // 隐藏状态影响公开可见性，事务提交后同步 ES 索引保持搜索结果一致
        syncAfterCommit(articleId);
        evictArticleListCache();
        log.info("[Article] toggleHide: articleId={} next={} operator={}", articleId, nextHidden, userId);
        return nextHidden;
    }

    /**
     * 点赞/取消点赞（幂等）：未点赞则插入记录并 +1，已点赞则删除记录并 -1。
     *
     * <p>并发重复插入由唯一索引兜底，捕获 DuplicateKeyException 视为已点赞保持幂等。</p>
     *
     * @param articleId 文章 ID
     * @param userId    当前登录用户 ID
     * @return true=本次已点赞 false=本次已取消
     */
    @Override
    @Transactional(rollbackFor = Exception.class)
    public boolean toggleLike(Long articleId, Long userId) {
        LikeRecord record = likeRecordMapper.selectOne(new LambdaQueryWrapper<LikeRecord>()
                .eq(LikeRecord::getArticleId, articleId)
                .eq(LikeRecord::getUserId, userId)
                .last("LIMIT 1"));
        if (record == null) {
            LikeRecord insert = new LikeRecord();
            insert.setArticleId(articleId);
            insert.setUserId(userId);
            try {
                likeRecordMapper.insert(insert);
                articleMapper.incrCount(articleId, "likes");
                // 点赞成功通知文章作者（尽力而为，失败仅日志不影响主流程）
                notifyArticleAuthor(articleId, userId, NotificationRpcDTO.EVENT_LIKE);
                return true;
            } catch (DuplicateKeyException e) {
                return false;
            }
        }
        likeRecordMapper.deleteById(record.getId());
        articleMapper.decrCount(articleId, "likes");
        return false;
    }

    /**
     * 收藏/取消收藏（幂等）：未收藏则插入记录并 +1，已收藏则删除记录并 -1。
     *
     * @param articleId 文章 ID
     * @param userId    当前登录用户 ID
     * @return true=本次已收藏 false=本次已取消
     */
    @Override
    @Transactional(rollbackFor = Exception.class)
    public boolean toggleFavorite(Long articleId, Long userId) {
        Favorite record = favoriteMapper.selectOne(new LambdaQueryWrapper<Favorite>()
                .eq(Favorite::getArticleId, articleId)
                .eq(Favorite::getUserId, userId)
                .last("LIMIT 1"));
        if (record == null) {
            Favorite insert = new Favorite();
            insert.setArticleId(articleId);
            insert.setUserId(userId);
            try {
                favoriteMapper.insert(insert);
                articleMapper.incrCount(articleId, "favorites");
                // 收藏成功通知文章作者（尽力而为，失败仅日志不影响主流程）
                notifyArticleAuthor(articleId, userId, NotificationRpcDTO.EVENT_FAVORITE);
                return true;
            } catch (DuplicateKeyException e) {
                return false;
            }
        }
        favoriteMapper.deleteById(record.getId());
        articleMapper.decrCount(articleId, "favorites");
        return false;
    }

    // 点赞/收藏成功后通知文章作者（尽力而为：Dubbo 失败仅记日志，不影响主流程）
    private void notifyArticleAuthor(Long articleId, Long senderId, String eventType) {
        try {
            Article article = articleMapper.selectById(articleId);
            // 文章不存在或自己操作自己时不通知
            if (article == null || article.getAuthorId().equals(senderId)) {
                return;
            }
            NotificationRpcDTO dto = new NotificationRpcDTO();
            dto.setReceiverId(article.getAuthorId());
            dto.setSenderId(senderId);
            dto.setEventType(eventType);
            dto.setTargetType(NotificationRpcDTO.TARGET_ARTICLE);
            dto.setTargetId(articleId);
            dto.setTargetTitle(article.getTitle());
            notificationService.notify(dto);
        } catch (RpcException e) {
            log.warn("{} 通知发送失败: {}", eventType, e.getMessage());
        }
    }

    private List<Long> parseAuthorIds(String authorIds) {
        if (authorIds == null || authorIds.isBlank()) {
            return null;
        }
        return Arrays.stream(authorIds.split(","))
                .filter(StringUtils::hasText)
                .map(String::trim)
                .map(Long::valueOf)
                .collect(Collectors.toList());
    }

    private List<ArticleVO> queryByIds(List<Long> articleIds) {
        if (articleIds.isEmpty()) {
            return List.of();
        }
        return articleMapper.selectList(new LambdaQueryWrapper<Article>()
                        .in(Article::getId, articleIds)
                        .eq(Article::getStatus, ArticleStatus.PUBLISHED))
                .stream()
                .map(this::toVO)
                .collect(Collectors.toList());
    }

    // 获取 MongoDB 写入封装（未配置 mongo 时返回 null，草稿功能不可用）
    private MongoLogWriter mongoWriter() {
        return mongoLogWriterProvider.getIfAvailable();
    }

    // 组装 Article 实体（发布/更新共用，互动计数初始化为 0）
    private Article buildArticle(ArticleCreateDTO dto, Long authorId, ArticleStatus status) {
        Article article = new Article();
        article.setTitle(dto.getTitle());
        article.setContentMd(dto.getContentMd());
        article.setSlug(dto.getSlug());
        article.setCoverImage(dto.getCoverImage());
        article.setAuthorId(authorId);
        article.setStatus(status);
        article.setViews(0L);
        article.setLikes(0L);
        article.setFavorites(0L);
        article.setComments(0L);
        return article;
    }

    // 组装草稿文档：新草稿生成雪花 ID；从正式文章转草稿复用原文章 ID（保持编辑链路 id 稳定）
    private ArticleDraftDoc toDraftDoc(ArticleCreateDTO dto, Long authorId, Long existArticleId) {
        ArticleDraftDoc doc = new ArticleDraftDoc();
        String draftId = existArticleId == null
                ? String.valueOf(IdUtil.getSnowflakeNextId()) : String.valueOf(existArticleId);
        doc.setId(draftId);
        doc.setAuthorId(authorId);
        doc.setTitle(dto.getTitle());
        doc.setContentMd(dto.getContentMd());
        doc.setAutoSaveTime(LocalDateTime.now());
        doc.setCreateTime(LocalDateTime.now());
        doc.setUpdateTime(LocalDateTime.now());
        return doc;
    }

    // 草稿 → 列表 VO（草稿无互动数据，置 0）
    private ArticleVO toDraftVO(ArticleDraftDoc doc) {
        ArticleVO vo = new ArticleVO();
        vo.setId(doc.getId());
        vo.setTitle(doc.getTitle());
        vo.setAuthorId(String.valueOf(doc.getAuthorId()));
        vo.setStatus(ArticleStatus.DRAFT.getCode());
        vo.setStatusText(ArticleStatus.DRAFT.getDesc());
        vo.setViews(0L);
        vo.setLikes(0L);
        vo.setFavorites(0L);
        vo.setComments(0L);
        return vo;
    }

    // 草稿 → 编辑详情 VO（含 Markdown 原文）
    private ArticleDetailVO toDraftDetailVO(ArticleDraftDoc doc) {
        ArticleDetailVO vo = new ArticleDetailVO();
        vo.setId(doc.getId());
        vo.setTitle(doc.getTitle());
        vo.setContentMd(doc.getContentMd());
        vo.setAuthorId(String.valueOf(doc.getAuthorId()));
        vo.setViews(0L);
        vo.setLikes(0L);
        vo.setFavorites(0L);
        vo.setComments(0L);
        return vo;
    }

    private PageResult<ArticleVO> toPageResult(IPage<Article> result) {
        List<ArticleVO> list = result.getRecords().stream()
                .map(this::toVO)
                .collect(Collectors.toList());
        return PageResult.of(list, result.getTotal(), (int) result.getCurrent(), (int) result.getSize());
    }

    private ArticleVO toVO(Article article) {
        ArticleVO vo = new ArticleVO();
        vo.setId(String.valueOf(article.getId()));
        vo.setTitle(article.getTitle());
        vo.setExcerpt(MarkdownTextUtil.excerpt(article.getContentMd()));
        vo.setCoverImage(article.getCoverImage());
        vo.setAuthorId(String.valueOf(article.getAuthorId()));
        vo.setStatus(article.getStatus().getCode());
        vo.setStatusText(article.getStatus().getDesc());
        vo.setViews(article.getViews());
        vo.setLikes(article.getLikes());
        vo.setFavorites(article.getFavorites());
        vo.setComments(article.getComments());
        vo.setPublishTime(article.getPublishTime());
        vo.setFeatured(isTrue(article.getIsFeatured()));
        vo.setHidden(isTrue(article.getIsHidden()));
        return vo;
    }

    // 校验文章操作权限：作者本人或 ADMIN/super_admin 管理角色可操作
    private Article getOwnedOrAdmin(Long articleId, Long userId) {
        Article article = articleMapper.selectById(articleId);
        if (article == null) {
            throw new BizException(BizCode.CONTENT_NOT_FOUND);
        }
        boolean isOwner = Objects.equals(article.getAuthorId(), userId);
        boolean isAdmin = StpUtil.hasRoleOr("ADMIN", "super_admin");
        if (!isOwner && !isAdmin) {
            throw new PermissionException(BizCode.DATA_SCOPE_DENIED);
        }
        return article;
    }

    // 将 0/1 标志位转为布尔（null 视为 false）
    private boolean isTrue(Integer flag) {
        return flag != null && flag == 1;
    }
}
