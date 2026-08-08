import { request } from '../index'
import type { ChatConversationVO, ChatMessageSendDTO, ChatMessageVO } from '@sca/types'
import type { PageResult } from '@sca/types'

/** 发送私信（文本或图片；关注关系与条数限制由服务端校验） */
export function sendMessage(dto: ChatMessageSendDTO) {
  return request.post<ChatMessageVO>('/api/system/chats/messages', dto)
}

/** 会话列表（最近消息倒序，含对方信息/在线/未读） */
export function listConversations() {
  return request.get<ChatConversationVO[]>('/api/system/chats/conversations')
}

/** 会话内历史消息分页（时间倒序，向上滚动加载更早） */
export function pageMessages(conversationId: string, page = 1, size = 20) {
  return request.get<PageResult<ChatMessageVO>>(`/api/system/chats/conversations/${conversationId}/messages`, {
    params: { page, size }
  })
}

/** 游标增量拉取（断线重连补拉：返回 afterId 之后新增的消息） */
export function pullIncrement(conversationId: string, afterId: string) {
  return request.get<ChatMessageVO[]>(`/api/system/chats/conversations/${conversationId}/messages`, {
    params: { afterId }
  })
}

/** 打开会话后清零当前用户在该会话的未读 */
export function markConversationRead(conversationId: string) {
  return request.patch<void>(`/api/system/chats/conversations/${conversationId}/read`)
}

/** 上传私信图片（JPG/PNG/WebP ≤5MB，返回可访问 URL） */
export function uploadImage(file: File) {
  const formData = new FormData()
  formData.append('file', file)
  return request.post<string>('/api/system/files/upload', formData, {
    headers: { 'Content-Type': 'multipart/form-data' }
  })
}