package com.xytang.blog.es;

import com.xytang.blog.vo.CommentSearchVO;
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
 * 评论全文检索服务。
 *
 * <p>基于 ik 分词的 multiMatch 查询评论内容，返回带高亮标记（{@code <em>}）的命中片段；
 * 仅检索已入索引的对外可见（status=2）评论。关键字为空时返回空结果。</p>
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class CommentSearchService {

    private final ElasticsearchOperations esOperations;

    /**
     * 全文搜索评论。
     *
     * @param keyword 搜索关键字（空/空白返回空结果）
     * @param page    页码（从 1 开始）
     * @param size    每页条数
     * @return 评论搜索结果分页（含高亮片段）
     */
    public PageResult<CommentSearchVO> search(String keyword, int page, int size) {
        if (!StringUtils.hasText(keyword)) {
            return PageResult.of(List.of(), 0L, page, size);
        }
        // 高亮配置：评论内容命中词以 <em> 包裹（ES 默认高亮标签即 <em>）
        HighlightQuery highlightQuery = new HighlightQuery(
                new Highlight(List.of(new HighlightField("content"))),
                CommentIndex.class);
        Query query = NativeQuery.builder()
                .withQuery(q -> q.multiMatch(m -> m.query(keyword).fields("content")))
                .withHighlightQuery(highlightQuery)
                .withPageable(PageRequest.of(page - 1, size))
                .build();
        SearchHits<CommentIndex> hits = esOperations.search(query, CommentIndex.class);
        List<CommentSearchVO> list = hits.getSearchHits().stream()
                .map(this::toVO)
                .toList();
        return PageResult.of(list, hits.getTotalHits(), page, size);
    }

    // ES 命中行 → 搜索 VO：高亮片段优先，无高亮回退索引原文
    private CommentSearchVO toVO(SearchHit<CommentIndex> hit) {
        CommentIndex index = hit.getContent();
        Map<String, List<String>> highlight = hit.getHighlightFields();
        CommentSearchVO vo = new CommentSearchVO();
        vo.setId(String.valueOf(index.getId()));
        vo.setArticleId(String.valueOf(index.getArticleId()));
        vo.setArticleTitle(index.getArticleTitle());
        vo.setNickname(index.getNickname());
        vo.setContent(firstHighlight(highlight, "content", index.getContent()));
        vo.setCreateTime(index.getCreateTime());
        return vo;
    }

    // 取某字段首个高亮片段，无高亮则回退原文
    private String firstHighlight(Map<String, List<String>> highlight, String field, String fallback) {
        List<String> values = highlight.get(field);
        return values == null || values.isEmpty() ? fallback : values.get(0);
    }
}