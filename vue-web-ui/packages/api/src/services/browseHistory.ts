import { request } from '../index'
import type { BrowseHistoryVO } from '@sca/types'
import type { PageResult } from '@sca/types'

/** 记录一次浏览（需登录，同日去重；失败静默不影响浏览） */
export function recordBrowse(articleId: string) {
  return request.post<void>('/api/article/browse-history', null, { params: { articleId } })
}

/** 浏览历史分页（最近 90 天，时间倒序） */
export function pageBrowseHistory(page = 1, size = 20) {
  return request.get<PageResult<BrowseHistoryVO>>('/api/article/browse-history', { params: { page, size } })
}