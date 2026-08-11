package com.xytang.system.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Builder;
import lombok.Data;

import java.io.Serial;
import java.io.Serializable;

/**
 * 数据统计汇总 VO（统计面板）：用户数/在线数/新增文章数。
 */
@Data
@Builder
@Schema(description = "数据统计汇总")
public class StatsSummaryVO implements Serializable {

    @Serial
    private static final long serialVersionUID = 1L;

    /** 用户总数 */
    @Schema(description = "用户总数")
    private Long userCount;

    /** 当前在线用户数 */
    @Schema(description = "当前在线用户数")
    private Long onlineCount;

    /** 统计周期内新增文章数 */
    @Schema(description = "统计周期内新增文章数")
    private Long newArticleCount;
}