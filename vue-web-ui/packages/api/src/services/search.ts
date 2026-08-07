import { request } from '../index'
import type { ArticleSearchHit, CommentSearchHit } from '@sca/types'
import type { PageResult } from '@sca/types'

/**
 * 文章全文搜索（游客可访问，基于 ES ik 分词，返回 `<em>` 高亮片段）。
 * @param params 关键字 + 分页参数
 * @returns 文章命中分页
 */
export function searchArticles(params: { keyword?: string; page: number; size: number }) {
  return request.get<PageResult<ArticleSearchHit>>('/api/article/articles/search', {
    params
  })
}

/**
 * 评论全文搜索（游客可访问，返回 `<em>` 高亮片段）。
 * @note 当前前端搜索页仅文章，此函数供后续扩展评论搜索。
 * @param params 关键字 + 分页参数
 * @returns 评论命中分页
 */
export function searchComments(params: { keyword?: string; page: number; size: number }) {
  return request.get<PageResult<CommentSearchHit>>('/api/comments/search', {
    params
  })
}