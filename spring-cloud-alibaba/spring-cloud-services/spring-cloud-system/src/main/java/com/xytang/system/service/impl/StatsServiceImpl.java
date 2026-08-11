package com.xytang.system.service.impl;

import cn.dev33.satoken.exception.NotLoginException;
import cn.dev33.satoken.stp.StpUtil;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.xytang.common.core.exception.BusinessException;
import com.xytang.common.core.response.BizCode;
import com.xytang.common.dubbo.ArticleStatsRpcService;
import com.xytang.system.entity.User;
import com.xytang.system.mapper.UserMapper;
import com.xytang.system.service.StatsService;
import com.xytang.system.vo.StatsSummaryVO;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.apache.dubbo.config.annotation.DubboReference;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Objects;

/**
 * 数据统计服务实现：用户数/在线数本地计算，新增文章数经 Dubbo 调 blog 服务。
 *
 * <p>在线用户数基于 Sa-Token 会话统计：搜索全部登录 Token，去重解析 loginId 得到在线人数；
 * 新增文章数经 {@link ArticleStatsRpcService} 跨服务读取（文章数据在 blog 库，专库专用）。</p>
 */
@Service
@RequiredArgsConstructor
@Slf4j
public class StatsServiceImpl implements StatsService {

    /** 统计周期取值：today=当天 / 7d=近 7 天 / 30d=近 30 天 */
    private static final String RANGE_TODAY = "today";
    private static final String RANGE_7D = "7d";
    private static final String RANGE_30D = "30d";

    /** 近 7 天 / 近 30 天统计的往前推算天数 */
    private static final long DAYS_7 = 7;
    private static final long DAYS_30 = 30;

    private final UserMapper userMapper;

    /** Dubbo 消费：blog 服务文章统计（Dubbo 官方字段注入惯例，非 Spring 自动注入注解） */
    @DubboReference(check = false, timeout = 3000)
    private ArticleStatsRpcService articleStatsRpcService;

    /**
     * 查询统计汇总：根据 range 计算起始时间，聚合用户数、在线数与新增文章数。
     *
     * @param range 统计周期：today/7d/30d
     * @return 统计汇总 VO
     * @throws BusinessException range 非法时抛出（参数错误码 1xxxx）
     */
    @Override
    public StatsSummaryVO summary(String range) {
        LocalDateTime start = resolveStart(range);
        long userCount = userMapper.selectCount(new LambdaQueryWrapper<User>());
        long onlineCount = countOnlineUsers();
        long newArticleCount = articleStatsRpcService.countArticlesSince(start);
        return StatsSummaryVO.builder()
                .userCount(userCount)
                .onlineCount(onlineCount)
                .newArticleCount(newArticleCount)
                .build();
    }

    // 解析统计起始时间：today=当天零点、7d/30d=往前推相应天数；非法取值抛参数错误
    private LocalDateTime resolveStart(String range) {
        if (!StringUtils.hasText(range)) {
            return LocalDate.now().atStartOfDay();
        }
        return switch (range) {
            case RANGE_TODAY -> LocalDate.now().atStartOfDay();
            case RANGE_7D -> LocalDate.now().minusDays(DAYS_7).atStartOfDay();
            case RANGE_30D -> LocalDate.now().minusDays(DAYS_30).atStartOfDay();
            default -> throw new BusinessException(BizCode.PARAM_ERROR);
        };
    }

    // 统计在线用户数：遍历 Sa-Token 全部登录 Token，按 loginId 去重计数
    private long countOnlineUsers() {
        List<String> tokens = StpUtil.searchTokenValue("", 0, -1, false);
        if (tokens == null || tokens.isEmpty()) {
            return 0L;
        }
        // 对每个 Token 解析 loginId；Token 在查询空档失效时跳过，不阻断整体统计
        return tokens.stream().map(token -> {
            try {
                return StpUtil.getLoginIdByToken(token);
            } catch (NotLoginException e) {
                return null;
            }
        }).filter(Objects::nonNull).distinct().count();
    }
}