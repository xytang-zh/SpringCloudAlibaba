package com.xytang.blog.es;

import com.xytang.blog.vo.ArticleSearchVO;
import com.xytang.common.core.response.PageResult;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.elasticsearch.client.elc.NativeQuery;
import org.springframework.data.elasticsearch.core.ElasticsearchOperations;
import org.springframework.data.elasticsearch.core.SearchHit;
import org.springframework.data.elasticsearch.core.SearchHits;
import org.springframework.data.elasticsearch.core.query.HighlightQuery;
import org.springframework.data.elasticsearch.core.query.Query;
import org.springframework.data.elasticsearch.core.query.highlight.Highlight;
import org.springframework.data.elasticsearch.core.query.highlight.HighlightField;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;

import java.util.List;
import java.util.Map;

/**
 * 文章全文检索服务。
 *
 * <p>基于 ik 分词的 multiMatch 查询标题/正文，返回带高亮标记（{@code <em>}）的
 * 命中片段；仅检索已入索引的已发布文章。关键字为空时返回空结果，避免全量扫索引。</p>
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class ArticleSearchService {

    /** 正文片段无高亮时的截断长度（字符数） */
    private static final int SNIPPET_LEN = 150;

    private final ElasticsearchOperations esOperations;

    /**
     * 全文搜索文章。
     *
     * @param keyword 搜索关键字（空/空白返回空结果）
     * @param page    页码（从 1 开始）
     * @param size    每页条数
     * @return 文章搜索结果分页（含高亮片段）
     */
    public PageResult<ArticleSearchVO> search(String keyword, int page, int size) {
        if (!StringUtils.hasText(keyword)) {
            return PageResult.of(List.of(), 0L, page, size);
        }
        // 高亮配置：标题/正文命中词以 <em> 包裹（ES ix 默认高亮标签即 <em>）
        HighlightQuery highlightQuery = new HighlightQuery(
                new Highlight(List.of(new HighlightField("title"), new HighlightField("content"))),
                ArticleIndex.class);
        Query query = NativeQuery.builder()
                .withQuery(q -> q.multiMatch(m -> m.query(keyword)
                        .fields("title", "content")))
                .withHighlightQuery(highlightQuery)
                .withPageable(PageRequest.of(page - 1, size))
                .build();
        SearchHits<ArticleIndex> hits = esOperations.search(query, ArticleIndex.class);
        List<ArticleSearchVO> list = hits.getSearchHits().stream()
                .map(this::toVO)
                .toList();
        return PageResult.of(list, hits.getTotalHits(), page, size);
    }

    // ES 命中行 → 搜索 VO：高亮片段优先，无高亮回退索引原文（正文截断）
    private ArticleSearchVO toVO(SearchHit<ArticleIndex> hit) {
        ArticleIndex index = hit.getContent();
        Map<String, List<String>> highlight = hit.getHighlightFields();
        ArticleSearchVO vo = new ArticleSearchVO();
        vo.setId(String.valueOf(index.getId()));
        vo.setTitle(firstHighlight(highlight, "title", index.getTitle()));
        vo.setContentSnippet(firstHighlight(highlight, "content", snippetFallback(index.getContent())));
        vo.setAuthorId(String.valueOf(index.getAuthorId()));
        vo.setPublishTime(index.getPublishTime());
        vo.setViews(index.getViews());
        vo.setLikes(index.getLikes());
        return vo;
    }

    // 正文片段无高亮时的兜底：取正文前 SNIPPET_LEN 字
    private String snippetFallback(String content) {
        if (content == null || content.length() <= SNIPPET_LEN) {
            return content == null ? "" : content;
        }
        return content.substring(0, SNIPPET_LEN);
    }

    // 取某字段首个高亮片段，无高亮则回退原文
    private String firstHighlight(Map<String, List<String>> highlight, String field, String fallback) {
        List<String> values = highlight.get(field);
        return values == null || values.isEmpty() ? fallback : values.get(0);
    }
}