package com.xytang.system.monitor.entity;

import com.baomidou.mybatisplus.annotation.FieldFill;
import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.io.Serial;
import java.io.Serializable;
import java.math.BigDecimal;
import java.time.LocalDateTime;

/**
 * 监控指标时序实体（system_monitor_metric）。
 *
 * <p>每 10s 采样一行：主机（OSHI）与应用（各服务 /actuator/prometheus）指标统一落此表，
 * 前端按 metric_key + node_key + 时间范围查询历史曲线。</p>
 */
@Data
@TableName("system_monitor_metric")
public class MonitorMetric implements Serializable {

    @Serial
    private static final long serialVersionUID = 1L;

    /** 主键 ID（雪花 ID） */
    @TableId(type = IdType.ASSIGN_ID)
    private Long id;

    /** 节点类型：host=主机 app=微服务实例 */
    private String nodeType;

    /** 节点标识（host=本机；app={服务名}:{ip}:{port}） */
    private String nodeKey;

    /** 指标名（如 cpu_usage/memory_usage/disk_usage/network_in/thread_count/jvm_heap_used_bytes 等） */
    private String metricKey;

    /** 指标值（字节类指标存原始数值，前端按需换算） */
    private BigDecimal metricValue;

    /** 采样时间（查询历史曲线的排序与范围依据） */
    private LocalDateTime sampleTime;

    /** 写入时间（MyBatis-Plus 自动填充） */
    @TableField(fill = FieldFill.INSERT)
    private LocalDateTime createTime;
}