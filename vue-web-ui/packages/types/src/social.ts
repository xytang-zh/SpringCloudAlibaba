/**
 * 社交与消息相关类型：站内消息通知、浏览历史。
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
  /** 事件类型：COMMENT/REPLY/LIKE/FAVORITE/FOLLOW */
  eventType: string
  /** 目标类型：ARTICLE/USER */
  targetType: string
  /** 目标 ID（跳转目标） */
  targetId: string
  /** 目标摘要（文章标题） */
  targetTitle?: string
  /** 是否已读 */
  isRead: boolean
  /** 消息生成时间 */
  createdTime: string
}

/** 浏览历史记录（含完整文章数据，供复用首页文章卡片渲染） */
export interface BrowseHistoryVO {
  /** 文章 ID（雪花 ID，为 string，禁止转 number） */
  articleId: string
  /** 文章标题 */
  articleTitle: string
  /** 文章作者 ID */
  authorId: string
  /** 最近浏览时间 */
  browseTime: string
  /** 文章内容预览（由正文自动生成） */
  excerpt?: string
  /** 文章发布时间 */
  publishTime?: string
  /** 阅读量 */
  views: number
  /** 点赞数 */
  likes: number
  /** 收藏数 */
  favorites: number
  /** 评论数 */
  comments: number
}