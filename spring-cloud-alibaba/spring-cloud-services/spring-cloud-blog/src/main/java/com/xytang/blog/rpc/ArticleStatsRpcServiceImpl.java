package com.xytang.blog.rpc;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.xytang.blog.entity.Article;
import com.xytang.blog.mapper.ArticleMapper;
import com.xytang.common.core.constant.DubboConstant;
import com.xytang.common.dubbo.ArticleStatsRpcService;
import lombok.RequiredArgsConstructor;
import org.apache.dubbo.config.annotation.DubboService;

import java.time.LocalDateTime;

/**
 * 文章统计 RPC 提供者：对 system（数据统计汇总）暴露文章新增计数。
 *
 * <p>文章数据（blog_article）在 blog 服务，system 经本接口跨服务读取，避免直连 blog 库；
 * 实体 {@code @TableLogic} 已自动排除逻辑删除记录。</p>
 */
@DubboService(version = DubboConstant.V1)
@RequiredArgsConstructor
public class ArticleStatsRpcServiceImpl implements ArticleStatsRpcService {

    private final ArticleMapper articleMapper;

    /**
     * 统计发布时间大于等于起始时间且未删除的文章数。
     *
     * @param start 起始时间（含，可为 null 表示统计全部）
     * @return 满足条件的文章数
     */
    @Override
    public long countArticlesSince(LocalDateTime start) {
        LambdaQueryWrapper<Article> wrapper = new LambdaQueryWrapper<>();
        if (start != null) {
            wrapper.ge(Article::getPublishTime, start);
        }
        return articleMapper.selectCount(wrapper);
    }
}