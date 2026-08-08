/**
 * 社交与消息相关类型：站内消息通知、私信、浏览历史。
 * @description 所有雪花 ID 字段均为 string（后端 Long 序列化为 String，避免精度丢失）。
 */

/** 站内消息通知（消息列表项） */
export interface MessageVO {
  /** 消息 ID（雪花 ID，string） */
  id: string
  /** 触发方用户 ID */
  senderId: string
  /** 触发方昵称 */
  senderNickname: string
  /** 触发方头像 */
  senderAvatar?: string
  /** 事件类型：COMMENT/REPLY/LIKE/FAVORITE/SUBSCRIBE_COLUMN/FOLLOW */
  eventType: string
  /** 目标类型：ARTICLE/COLUMN/USER */
  targetType: string
  /** 目标 ID（跳转目标） */
  targetId: string
  /** 目标摘要（文章标题/专栏名称） */
  targetTitle?: string
  /** 是否已读 */
  isRead: boolean
  /** 消息生成时间 */
  createdTime: string
}

/** 私信消息类型：1=文本 2=图片 */
export type ChatMsgType = 1 | 2

/** 私信消息 */
export interface ChatMessageVO {
  /** 消息 ID（兼作增量拉取游标） */
  id: string
  /** 会话 ID */
  conversationId: string
  /** 发送方用户 ID */
  senderId: string
  /** 接收方用户 ID */
  receiverId: string
  /** 消息类型：1=文本 2=图片 */
  msgType: ChatMsgType
  /** 文本内容（msg_type=1） */
  content?: string
  /** 图片 URL（msg_type=2） */
  imageUrl?: string
  /** 发送时间 */
  createdTime: string
}

/** 私信会话（会话列表项，以当前用户视角展示对方） */
export interface ChatConversationVO {
  /** 会话 ID */
  id: string
  /** 对方用户 ID */
  otherUserId: string
  /** 对方昵称 */
  otherNickname: string
  /** 对方头像 */
  otherAvatar?: string
  /** 对方是否在线 */
  online: boolean
  /** 最近消息摘要 */
  lastMessageTxt?: string
  /** 最近消息时间 */
  lastMessageTime?: string
  /** 当前用户在该会话的未读条数 */
  unreadCount: number
}

/** 私信发送入参 */
export interface ChatMessageSendDTO {
  /** 接收方用户 ID */
  receiverId: string
  /** 消息类型：1=文本 2=图片 */
  msgType: ChatMsgType
  /** 文本内容（msg_type=1 必填） */
  content?: string
  /** 图片 URL（msg_type=2 必填，上传后返回） */
  imageUrl?: string
}

/** 浏览历史记录 */
export interface BrowseHistoryVO {
  /** 浏览用户 ID */
  userId: string
  /** 文章 ID */
  articleId: string
  /** 文章标题 */
  articleTitle: string
  /** 文章作者 ID */
  authorId: string
  /** 浏览日期（yyyy-MM-dd，同日去重键） */
  browseDate: string
  /** 最近浏览时间 */
  browseTime: string
  /** 首次浏览时间 */
  createTime: string
}