package com.xytang.blog.filter;

import com.github.houbb.sensitive.word.core.SensitiveWordHelper;
import org.jsoup.Jsoup;
import org.jsoup.nodes.Document;
import org.jsoup.safety.Safelist;
import org.springframework.stereotype.Component;

/**
 * 评论内容过滤器：入库前将用户输入清洗为安全的纯文本。
 *
 * <p>两道防线（顺序固定，先 XSS 后敏感词）：
 * <ol>
 *   <li>XSS：Jsoup {@link Safelist#none()} 移除全部 HTML 标签，只保留文本节点与原换行，
 *       杜绝存储型 XSS（评论在前端以纯文本渲染，本环节兜底防其他消费端如 ES 高亮注入）；</li>
 *   <li>敏感词：sensitive-word（DFA 字典）命中词按原文长度替换为 {@code '*'}，脱敏后落库。</li>
 * </ol>
 * </p>
 *
 * <p>读取配置：无需配置，使用 sensitive-word 内置词库（约 6 万词），零维护。</p>
 */
@Component
public class CommentContentFilter {

    /**
     * 清洗评论内容：XSS 过滤 + 敏感词脱敏，返回可安全存储的纯文本。
     *
     * @param raw 用户提交的原始评论内容（可能含 HTML 标签与敏感词）
     * @return 清洗后的纯文本（空引用/空串返回空串）
     */
    public String sanitize(String raw) {
        if (raw == null || raw.isBlank()) {
            return raw == null ? "" : raw.trim();
        }
        // 第一步：Jsoup 纯文本化——移除所有标签、保留换行，防止存储型 XSS 注入
        // prettyPrint=false 保证文本节点内的换行不被折叠，评论多行排版得以保留
        String text = Jsoup.clean(raw, "", Safelist.none(),
                new Document.OutputSettings().prettyPrint(false));
        // 第二步：敏感词脱敏——命中词按长度替换为 *，避免不当内容入库
        return SensitiveWordHelper.replace(text, '*');
    }
}