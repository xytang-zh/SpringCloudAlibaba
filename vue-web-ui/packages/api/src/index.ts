/**
 * @sca/api 包统一出口：全项目唯一的 HTTP 访问入口。
 * @description 应用层禁止直接 import axios，统一从本包获取 request 实例与各服务 API 模块。
 */
export { default as request, registerMessageHandler, registerRedirectHandler, storeTokenFromHeader } from './request'
export type { RequestConfig } from './request'
export * as authApi from './services/auth'
export * as articleApi from './services/article'
export * as commentApi from './services/comment'
export * as enumApi from './services/enum'
export * as userApi from './services/user'
export * as roleApi from './services/role'
export * as menuApi from './services/menu'
export * as searchApi from './services/search'
export * as monitorApi from './services/monitor'
export * as messageApi from './services/message'
export * as browseHistoryApi from './services/browseHistory'
export * as fileApi from './services/file'
export * as logApi from './services/log'
export type {
  HostMetric,
  AppMetric,
  MonitorSnapshot,
  MetricPoint,
  AlertVO,
  AlertRuleVO,
  AlertRuleDTO
} from './services/monitor'
export type { OperationLogArchiveVO } from './services/log'
