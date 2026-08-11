package com.xytang.blog.util;

import org.springframework.util.StringUtils;

import java.util.regex.Pattern;

/**
 * Markdown 纯文本提取工具：去除 Markdown 语法标记，供列表内容预览（excerpt）生成。
 *
 * <p>仅作粗粒度预览摘要，不追求还原复杂排版；对表格/嵌套列表等场景取近似文本即可。</p>
 */
public final class MarkdownTextUtil {

    /** 内容预览截断长度（字符数） */
    private static final int EXCERPT_LEN = 100;

    /** 代码块（``` 或 ~~~~ 包裹） */
    private static final Pattern CODE_BLOCK = Pattern.compile("(?s)```.*?```|~~~.*?~~~");
    /** 行内代码 */
    private static final Pattern INLINE_CODE = Pattern.compile("`[^`]*`");
    /** 图片 [!alt](url) → 空 */
    private static final Pattern IMAGE = Pattern.compile("!\\[[^\\]]*]\\([^)]*\\)");
    /** 链接 [text](url) → text */
    private static final Pattern LINK = Pattern.compile("\\[[^\\]]*]\\([^)]*\\)");
    /** 标题标记 # */
    private static final Pattern HEADING = Pattern.compile("^#{1,6}\\s+", Pattern.MULTILINE);
    /** 强调/删除线 * _ ~ 与引用 */
    private static final Pattern EMPHASIS = Pattern.compile("(\\*{1,2}|_{1,2}|~{1,2}|>)");
    /** 列表标记（- * + 有序数字） */
    private static final Pattern LIST_MARKER = Pattern.compile("^[\\s]*([-*+]|\\d+[.、)])\\s+", Pattern.MULTILINE);
    /** 连续空白折叠为单空格 */
    private static final Pattern WHITESPACE = Pattern.compile("\\s+");

    private MarkdownTextUtil() {
    }

    /**
     * 将 Markdown 正文转换为纯文本（去语法标记、折叠空白，不截断），供 ES 索引正文。
     *
     * @param contentMd Markdown 正文（可为空）
     * @return 纯文本；正文为空时为空串
     */
    public static String plainText(String contentMd) {
        if (!StringUtils.hasText(contentMd)) {
            return "";
        }
        String text = contentMd;
        text = CODE_BLOCK.matcher(text).replaceAll("");
        text = IMAGE.matcher(text).replaceAll("");
        text = INLINE_CODE.matcher(text).replaceAll("");
        text = LINK.matcher(text).replaceAll("$1");
        text = HEADING.matcher(text).replaceAll("");
        text = LIST_MARKER.matcher(text).replaceAll("");
        text = EMPHASIS.matcher(text).replaceAll("");
        return WHITESPACE.matcher(text).replaceAll(" ").trim();
    }

    /**
     * 从 Markdown 正文提取纯文本内容预览（前 {@value #EXCERPT_LEN} 字），供列表卡片展示。
     *
     * @param contentMd Markdown 正文（可为空）
     * @return 纯文本预览；正文为空或结果为空串时空串
     */
    public static String excerpt(String contentMd) {
        String text = plainText(contentMd);
        return text.length() > EXCERPT_LEN ? text.substring(0, EXCERPT_LEN) : text;
    }
}