package com.xytang.system.monitor.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.time.LocalDateTime;
import java.util.List;

/**
 * 监控实时快照 VO（GET /servers 返回 + WebSocket 推送）。
 *
 * <p>主机层（host）+ 应用层（apps）一次采集组装完成，前端据此渲染实时大盘。</p>
 */
@Data
@Schema(description = "监控实时快照")
public class MonitorSnapshotVO {

    @Schema(description = "采集时间")
    private LocalDateTime collectTime;

    @Schema(description = "主机层指标（本机）")
    private HostMetricVO host;

    @Schema(description = "应用层指标列表（各微服务实例）")
    private List<AppMetricVO> apps;
}