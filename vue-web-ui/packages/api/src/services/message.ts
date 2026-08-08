import { request } from '../index'
import type { MessageVO } from '@sca/types'
import type { PageResult } from '@sca/types'

/** 站内消息列表（分页，时间倒序，未读高亮由 isRead 驱动） */
export function pageMessages(page = 1, size = 20) {
  return request.get<PageResult<MessageVO>>('/api/system/messages', { params: { page, size } })
}

/** 未读消息总数（导航栏红点） */
export function getUnreadCount() {
  return request.get<number>('/api/system/messages/unread-count')
}

/** 标记单条消息已读（幂等） */
export function markRead(id: string) {
  return request.patch<void>(`/api/system/messages/${id}/read`)
}

/** 一键全部已读（未读数清零） */
export function markAllRead() {
  return request.patch<void>('/api/system/messages/read-all')
}