package com.xytang.blog.config;

import cn.dev33.satoken.context.SaHolder;
import cn.dev33.satoken.interceptor.SaInterceptor;
import cn.dev33.satoken.router.SaRouter;
import cn.dev33.satoken.stp.StpUtil;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.servlet.config.annotation.InterceptorRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

/**
 * Sa-Token 主配置（blog 服务侧，合并原 article/comment 两份拦截规则）。
 *
 * <p>游客浏览契约：GET 文章列表/详情、专栏列表、评论分页、评论全文搜索匿名放行；
 * 发布/点赞/收藏/回复/审核等写操作要求登录，未登录统一抛 NotLoginException，
 * 由全局异常处理器返回业务码 401。接口上的 {@code @SaCheckLogin}/{@code @SaCheckRole} 注解
 * 在拦截器放行后仍会二次校验，保证 {@code /articles/my/**}、{@code /articles/stats} 等
 * 路径即使被 {@code /articles/**} 前缀匹配放行也必须有登录态。</p>
 */
@Configuration
public class SaTokenConfig implements WebMvcConfigurer {

    /** 免登录白名单：监控端点、Swagger 文档、静态资源与错误页 */
    private static final String[] WHITELIST = new String[] {
        "/actuator/**",
        "/doc.html",
        "/swagger-ui/**",
        "/v3/api-docs/**",
        "/favicon.ico",
        "/error"
    };

    /** 文章/评论列表路径前缀：GET 匿名放行（含文章详情、评论分页 /articles/{id}/comments） */
    private static final String ARTICLES_PREFIX = "/articles";

    /** 专栏路径前缀：GET 匿名放行（专栏列表/详情） */
    private static final String COLUMNS_PREFIX = "/columns";

    /** 评论全文搜索路径：GET /search 匿名放行（仅查已入索引的已审核评论） */
    private static final String SEARCH_PATH = "/search";

    /**
     * 注册 Sa-Token 拦截器：除白名单外全部要求登录，仅 GET 公开浏览路径对游客放行。
     *
     * <p>网关已剥离 {@code /api/{服务名}} 前缀，因此此处路径直接以 {@code /articles} 等开头。</p>
     *
     * @param registry 拦截器注册器
     */
    @Override
    public void addInterceptors(InterceptorRegistry registry) {
        registry.addInterceptor(new SaInterceptor(handler -> SaRouter.match("/**")
                .notMatch(WHITELIST)
                .check(r -> {
                    String method = SaHolder.getRequest().getMethod();
                    String path = SaHolder.getRequest().getRequestPath();
                    // 游客浏览：GET 文章列表/详情/评论分页、专栏列表、评论搜索匿名放行
                    boolean publicRead = "GET".equals(method)
                            && (ARTICLES_PREFIX.equals(path) || path.startsWith(ARTICLES_PREFIX + "/")
                                    || COLUMNS_PREFIX.equals(path) || path.startsWith(COLUMNS_PREFIX + "/")
                                    || SEARCH_PATH.equals(path));
                    if (!publicRead) {
                        StpUtil.checkLogin();
                    }
                }))).addPathPatterns("/**");
    }
}