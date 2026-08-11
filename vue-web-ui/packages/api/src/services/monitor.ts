import { request } from '../index'
import type { PageResult } from '@sca/types'

/** 主机层指标（OSHI 采集 system 所在本机） */
export interface HostMetric {
  /** 主机名 */
  hostName: string
  /** CPU 使用率（0-100） */
  cpuUsage: number
  /** 系统负载（1 分钟） */
  systemLoad: number
  /** CPU 物理核数 */
  cpuCoreCount: number
  /** 内存总量（字节） */
  memoryTotal: number
  /** 内存已用（字节） */
  memoryUsed: number
  /** 内存使用率（0-100） */
  memoryUsage: number
  /** 磁盘总量（字节） */
  diskTotal: number
  /** 磁盘已用（字节） */
  diskUsed: number
  /** 磁盘使用率（0-100） */
  diskUsage: number
  /** 网络入流量（字节/秒） */
  networkIn: number
  /** 网络出流量（字节/秒） */
  networkOut: number
  /** 系统线程数 */
  threadCount: number
}

/** 应用层指标（各服务 /actuator/prometheus） */
export interface AppMetric {
  /** 服务名 */
  serviceName: string
  /** 实例标识（{ip}:{port}） */
  instanceId: string
  /** 实例状态：UP=正常 DOWN=离线/异常 */
  status: string
  /** JVM 堆内存已用（字节） */
  jvmHeapUsedBytes: number
  /** JVM 堆内存最大（字节） */
  jvmHeapMaxBytes: number
  /** JVM GC 次数（累计） */
  jvmGcCount: number
  /** JVM 存活线程数 */
  threadCount: number
  /** HTTP 请求总数（累计） */
  httpRequestsTotal: number
}

/** 监控实时快照（GET /servers 返回 + WebSocket 推送） */
export interface MonitorSnapshot {
  /** 采集时间 */
  collectTime: string
  /** 主机层指标 */
  host: HostMetric
  /** 应用层指标列表 */
  apps: AppMetric[]
}

/** 历史曲线数据点（GET /metrics 返回） */
export interface MetricPoint {
  /** 采样/聚合时间 */
  time: string
  /** 指标值 */
  value: number
}

/** 告警记录（GET /alerts 返回，ID 为雪花 ID 用 string 接收） */
export interface AlertVO {
  /** 告警 ID */
  id: string
  /** 触发规则的 ID */
  ruleId: string
  /** 规则名称 */
  ruleName: string
  /** 指标名 */
  metricKey: string
  /** 触发节点标识 */
  nodeKey: string
  /** 触发时的指标值 */
  metricValue: number
  /** 规则的阈值 */
  threshold: number
  /** 告警级别：1=警告 2=严重 */
  level: number
  /** 状态（字符码：ACTIVE=告警中 RECOVERED=已恢复） */
  status: string
  /** 状态文本（如：告警中/已恢复） */
  statusText?: string
  /** 告警触发时间 */
  alertTime: string
  /** 恢复时间（未恢复为 null） */
  recoverTime?: string
}

/** 告警规则（GET /alert-rules 返回） */
export interface AlertRuleVO {
  /** 规则 ID */
  id: string
  /** 规则名称 */
  ruleName: string
  /** 监控指标名 */
  metricKey: string
  /** 比较操作符：> >= < <= */
  operator: string
  /** 阈值 */
  threshold: number
  /** 告警级别：1=警告 2=严重 */
  level: number
  /** 规则开关：1=启用 0=禁用 */
  enabled: number
  /** 备注 */
  remark?: string
  /** 更新时间 */
  updateTime?: string
}

/** 告警规则新增/更新入参 */
export interface AlertRuleDTO {
  ruleName: string
  metricKey: string
  operator: '>' | '>=' | '<' | '<='
  threshold: number
  level: 1 | 2
  enabled?: number
  remark?: string
}

/** 实时监控快照（管理员） */
export function getSnapshot() {
  return request.get<MonitorSnapshot>('/api/system/monitor/servers')
}

/**
 * 历史曲线查询（管理员）。
 * @param range 范围：1h / 24h / 7d
 * @param metricKey 指标名（cpu_usage/memory_usage/disk_usage/network_in/thread_count 等）
 * @param nodeKey 节点标识（缺省查全部节点）
 */
export function getMetrics(range: '1h' | '24h' | '7d', metricKey: string, nodeKey?: string) {
  return request.get<MetricPoint[]>('/api/system/monitor/metrics', {
    params: { range, metricKey, nodeKey }
  })
}

/**
 * 告警记录分页（管理员）。
 * @param params 分页参数与状态过滤
 */
export function pageAlerts(params: { page: number; size: number; status?: 'ACTIVE' | 'RECOVERED' }) {
  return request.get<PageResult<AlertVO>>('/api/system/monitor/alerts', { params })
}

/** 告警规则列表（管理员） */
export function listAlertRules() {
  return request.get<AlertRuleVO[]>('/api/system/monitor/alert-rules')
}

/** 新增告警规则（管理员） */
export function createAlertRule(dto: AlertRuleDTO) {
  return request.post<string>('/api/system/monitor/alert-rules', dto)
}

/** 更新告警规则（管理员，PUT 全量更新） */
export function updateAlertRule(id: string, dto: AlertRuleDTO) {
  return request.put<void>(`/api/system/monitor/alert-rules/${id}`, dto)
}

/** 删除告警规则（管理员） */
export function deleteAlertRule(id: string) {
  return request.delete<void>(`/api/system/monitor/alert-rules/${id}`)
}