import { request } from '../index'
import type {
  ArticleCreateDTO,
  ArticleDetailVO,
  ArticlePageQuery,
  ArticleVO
} from '@sca/types'
import type { PageResult } from '@sca/types'

/**
 * 文章分页列表（游客可访问，sort=time|hot）。
 * @param query 分页 + 排序 + 作者过滤
 * @returns 分页文章列表
 */
export function pageArticles(query: ArticlePageQuery) {
  return request.get<PageResult<ArticleVO>>('/api/article/articles', { params: query })
}

/**
 * 文章详情（游客可访问，含 Markdown 正文）。
 * @param id 文章 ID（雪花 ID，string）
 */
export function getArticle(id: string) {
  return request.get<ArticleDetailVO>(`/api/article/articles/${id}`)
}

/**
 * 获取文章用于编辑（仅作者，含草稿/待审核）。
 * @param id 文章 ID
 */
export function getArticleForEdit(id: string) {
  return request.get<ArticleDetailVO>(`/api/article/articles/my/${id}`)
}

/**
 * 发布文章（需登录，status=1草稿/3发布）。
 * @param dto 文章内容与发布状态
 */
export function createArticle(dto: ArticleCreateDTO) {
  return request.post<ArticleVO>('/api/article/articles', dto)
}

/**
 * 更新文章（仅作者）。
 * @param id 文章 ID
 * @param dto 更新内容
 */
export function updateArticle(id: string, dto: ArticleCreateDTO) {
  return request.put<ArticleVO>(`/api/article/articles/${id}`, dto)
}

/**
 * 删除文章（仅作者，软删除）。
 * @param id 文章 ID
 */
export function deleteArticle(id: string) {
  return request.delete<void>(`/api/article/articles/${id}`)
}

/**
 * 点赞/取消（需登录，幂等）。
 * @param id 文章 ID
 * @returns true=已点赞 false=已取消点赞
 */
export function toggleLike(id: string) {
  return request.post<boolean>(`/api/article/articles/${id}/like`)
}

/**
 * 收藏/取消（需登录，幂等）。
 * @param id 文章 ID
 * @returns true=已收藏 false=已取消收藏
 */
export function toggleFavorite(id: string) {
  return request.post<boolean>(`/api/article/articles/${id}/favorite`)
}

/**
 * 我的已发布文章（需登录）。
 * @param page 页码
 * @param size 每页条数
 */
export function myArticles(page = 1, size = 10) {
  return request.get<PageResult<ArticleVO>>('/api/article/articles/my', { params: { page, size } })
}

/**
 * 我的草稿（需登录）。
 * @param page 页码
 * @param size 每页条数
 */
export function myDrafts(page = 1, size = 10) {
  return request.get<PageResult<ArticleVO>>('/api/article/articles/my/drafts', {
    params: { page, size }
  })
}

/**
 * 我点赞的文章（需登录）。
 * @param page 页码
 * @param size 每页条数
 */
export function myLikes(page = 1, size = 10) {
  return request.get<PageResult<ArticleVO>>('/api/article/articles/my/likes', {
    params: { page, size }
  })
}

/**
 * 我收藏的文章（需登录）。
 * @param page 页码
 * @param size 每页条数
 */
export function myFavorites(page = 1, size = 10) {
  return request.get<PageResult<ArticleVO>>('/api/article/articles/my/favorites', {
    params: { page, size }
  })
}

/** 文章统计（管理员，数据大盘用） */
export function articleStats() {
  return request.get<{
    totalArticles: number
    publishedArticles: number
    draftArticles: number
    totalLikes: number
    totalFavorites: number
  }>('/api/article/articles/stats')
}

/**
 * 精选/取消精选（作者本人或管理员，幂等）。
 * @param id 文章 ID
 * @returns true=已精选 false=已取消精选
 */
export function featureArticle(id: string) {
  return request.post<boolean>(`/api/article/articles/${id}/feature`)
}

/**
 * 隐藏/取消隐藏文章（作者本人或管理员，幂等；隐藏后退出公开浏览与搜索）。
 * @param id 文章 ID
 * @returns true=已隐藏 false=已取消隐藏
 */
export function hideArticle(id: string) {
  return request.post<boolean>(`/api/article/articles/${id}/hide`)
}