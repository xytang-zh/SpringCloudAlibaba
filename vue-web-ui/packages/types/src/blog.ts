/** 文章分页查询入参 */
export interface ArticlePageQuery {
  /** 当前页码（从 1 开始） */
  page: number
  /** 每页条数 */
  size: number
  /** time=按发布时间倒序，hot=按热度降序 */
  sort?: 'time' | 'hot'
  /** 作者 ID 过滤（逗号分隔，用于关注 Feed） */
  authorIds?: string
}

/** 文章列表项（卡片/列表页复用） */
export interface ArticleVO {
  /** 文章 ID（雪花 ID，为 string，禁止转 number） */
  id: string
  /** 文章标题 */
  title: string
  /** 内容预览（后端由正文自动生成，列表页展示） */
  excerpt?: string
  /** 封面图 URL */
  coverImage?: string
  /** 作者 ID（雪花 ID，为 string，禁止转 number） */
  authorId: string
  /** 状态（字符码：DRAFT/PENDING/PUBLISHED/REJECTED） */
  status?: string
  /** 状态文本（如：草稿/已发布） */
  statusText?: string
  /** 浏览量 */
  views: number
  /** 点赞数 */
  likes: number
  /** 收藏数 */
  favorites: number
  /** 评论数 */
  comments: number
  /** 发布时间 */
  publishTime?: string
  /** 是否精选（运营位标记） */
  featured?: boolean
  /** 是否隐藏（隐藏文章退出公开浏览与搜索） */
  hidden?: boolean
}

/** 文章详情出参（含 Markdown 正文） */
export interface ArticleDetailVO {
  /** 文章 ID（雪花 ID，为 string，禁止转 number） */
  id: string
  /** 文章标题 */
  title: string
  /** Markdown 源文本（前端渲染为 HTML） */
  contentMd: string
  /** 封面图 URL */
  coverImage?: string
  /** 作者 ID（雪花 ID，为 string，禁止转 number） */
  authorId: string
  /** 浏览量 */
  views: number
  /** 点赞数 */
  likes: number
  /** 收藏数 */
  favorites: number
  /** 当前用户是否已点赞（登录时标注，游客恒为 false） */
  liked?: boolean
  /** 当前用户是否已收藏（登录时标注，游客恒为 false） */
  favorited?: boolean
  /** 评论数 */
  comments: number
  /** 发布时间 */
  publishTime?: string
}

/** 文章创建入参 */
export interface ArticleCreateDTO {
  /** 文章标题 */
  title: string
  /** Markdown 正文 */
  contentMd: string
  /** URL 别名（用于 SEO 语义化路径，可选） */
  slug?: string
  /** 封面图 URL */
  coverImage?: string
  /** 状态（字符码：DRAFT=草稿 PUBLISHED=发布，默认 PUBLISHED） */
  status?: 'DRAFT' | 'PUBLISHED'
}

/** 评论分页查询入参 */
export interface CommentPageQuery {
  /** 当前页码（从 1 开始） */
  page: number
  /** 每页条数 */
  size: number
}

/** 评论视图对象（一级评论与回复共用） */
export interface CommentVO {
  /** 评论 ID（雪花 ID，为 string，禁止转 number） */
  id: string
  /** 所属文章 ID（雪花 ID，为 string，禁止转 number） */
  articleId: string
  /** 父评论 ID：为空表示一级评论，非空表示回复（雪花 ID，为 string，禁止转 number） */
  parentId?: string
  /** 被回复的评论作者昵称（仅回复场景） */
  replyTo?: string
  /** 评论者昵称 */
  nickname: string
  /** 评论者头像 URL */
  avatar?: string
  /** 评论内容 */
  content: string
  /** 点赞数 */
  likeCount: number
  /** 当前用户是否已点赞 */
  liked?: boolean
  /** 当前用户是否评论本人（供前端展示删除入口） */
  mine?: boolean
  /** 创建时间 */
  createdAt: string
}

/** 发表评论入参 */
export interface CommentCreateDTO {
  /** 所属文章 ID */
  articleId: string
  /** 文章标题（冗余存储，便于后台展示） */
  articleTitle?: string
  /** 评论内容 */
  content: string
  /** 评论者昵称（冗余快照，文章删除后仍可展示） */
  nickname?: string
  /** 评论者头像（冗余快照） */
  avatar?: string
}

/** 回复评论入参 */
export interface CommentReplyDTO {
  /** 所属文章 ID */
  articleId: string
  /** 文章标题（冗余存储） */
  articleTitle?: string
  /** 被回复的评论 ID */
  parentId: string
  /** 被回复的评论作者昵称（展示 "@某人" 用） */
  replyTo?: string
  /** 回复内容 */
  content: string
  /** 回复者昵称 */
  nickname?: string
  /** 回复者头像 */
  avatar?: string
}

/** 我的评论出参（个人中心"我的回答"列表） */
export interface CommentMyVO {
  /** 评论 ID（雪花 ID，为 string，禁止转 number） */
  id: string
  /** 所属文章 ID（雪花 ID，为 string，禁止转 number） */
  articleId: string
  /** 所属文章标题 */
  articleTitle: string
  /** 评论内容 */
  content: string
  /** 点赞数 */
  likeCount: number
  /** 状态（字符码：PENDING/APPROVED/REJECTED/DELETED） */
  status: string
  /** 状态文本（如：已审核） */
  statusText: string
  /** 创建时间 */
  createdAt: string
}

/** 文章搜索命中项（ES 全文检索，命中词以 `<em>` 包裹，渲染前必须经 XSS 转义） */
export interface ArticleSearchHit {
  /** 文章 ID（雪花 ID，为 string，禁止转 number） */
  id: string
  /** 标题（可能含 `<em>` 高亮标记） */
  title: string
  /** 正文命中片段（可能含 `<em>` 高亮标记） */
  contentSnippet?: string
  /** 作者 ID（雪花 ID，为 string，禁止转 number） */
  authorId: string
  /** 发布时间 */
  publishTime?: string
  /** 阅读量 */
  views: number
  /** 点赞数 */
  likes: number
}

/** 评论搜索命中项（ES 全文检索，命中词以 `<em>` 包裹，渲染前必须经 XSS 转义） */
export interface CommentSearchHit {
  /** 评论 ID（雪花 ID，为 string，禁止转 number） */
  id: string
  /** 所属文章 ID（雪花 ID，为 string，禁止转 number） */
  articleId: string
  /** 所属文章标题 */
  articleTitle: string
  /** 评论人昵称 */
  nickname: string
  /** 评论内容（可能含 `<em>` 高亮标记） */
  content: string
  /** 创建时间 */
  createTime?: string
}
