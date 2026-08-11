import { request } from '../index'
import type { PageResult } from '@sca/types'

/** 操作日志归档记录（按月归档冷表，审计消费方） */
export interface OperationLogArchiveVO {
  /** MongoDB 源文档 _id（幂等键） */
  mongoId: string
  /** 链路追踪 ID */
  traceId: string
  /** 操作人 ID（雪花 ID，string） */
  userId: string
  /** 操作人用户名 */
  username: string
  /** 所属模块 */
  module: string
  /** 动作描述 */
  action: string
  /** HTTP 方法 */
  requestMethod: string
  /** 请求 URI */
  requestUri: string
  /** 参数摘要（已脱敏） */
  params: string
  /** 结果消息 */
  resultMsg: string
  /** 耗时（毫秒） */
  costMs: number
  /** 来源 IP */
  ip: string
  /** 操作时间 */
  createTime: string
}

/**
 * 操作日志归档冷表分页查询（管理员，按月查询）。
 * @param month 月份 yyyyMM（缺省后端默认当月）
 * @param page 页码（从 1 开始）
 * @param size 每页条数
 * @returns 归档日志分页结果
 */
export function pageArchivedLogs(month?: string, page = 1, size = 10) {
  return request.get<PageResult<OperationLogArchiveVO>>('/api/system/operation-logs/archived', {
    params: { month, page, size }
  })
}