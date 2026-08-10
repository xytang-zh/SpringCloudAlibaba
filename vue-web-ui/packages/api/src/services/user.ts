import { request } from '../index'
import type { UserUpdateDTO, UserVO } from '@sca/types'
import type { PageResult } from '@sca/types'

/** 我的完整资料（需登录，含 bio/关注数/粉丝数；社交模块随 blog 服务承载） */
export function getMyProfile() {
  return request.get<UserVO>('/api/blog/users/me/mine')
}

/**
 * 关注/取消关注（需登录，幂等，返回操作后的关注状态；社交模块随 blog 服务承载）。
 * @param id 目标用户 ID（雪花 ID，string）
 * @returns true=已关注 false=已取消关注
 */
export function toggleFollow(id: string) {
  return request.post<boolean>(`/api/blog/users/${id}/follow`)
}

/**
 * 粉丝列表（关注该用户的人）。
 * @param userId 目标用户 ID
 * @param page 页码（从 1 开始）
 * @param size 每页条数
 * @returns 分页用户列表
 */
export function followers(userId: string, page = 1, size = 10) {
  return request.get<PageResult<UserVO>>(`/api/blog/users/${userId}/followers`, {
    params: { page, size }
  })
}

/**
 * 关注列表（该用户关注的人）。
 * @param userId 目标用户 ID
 * @param page 页码（从 1 开始）
 * @param size 每页条数
 * @returns 分页用户列表
 */
export function following(userId: string, page = 1, size = 10) {
  return request.get<PageResult<UserVO>>(`/api/blog/users/${userId}/following`, {
    params: { page, size }
  })
}

/**
 * 用户分页（管理员，按用户名/昵称模糊搜索）。
 * @param query 分页与关键字参数
 * @returns 分页用户列表
 */
export function pageUsers(query: { page?: number; size?: number; keyword?: string }) {
  return request.get<PageResult<UserVO>>('/api/system/users', { params: query })
}

/**
 * 用户详情（作者主页用，公开信息）。
 * @param id 目标用户 ID（雪花 ID，string）
 * @returns 用户公开信息
 */
export function getUser(id: string) {
  return request.get<UserVO>(`/api/system/users/${id}`)
}

/**
 * 更新用户资料（个人资料页用，昵称/简介等）。
 * @param id 目标用户 ID
 * @param dto 更新字段（仅提交支持修改的字段）
 */
export function updateProfile(id: string, dto: Partial<UserUpdateDTO>) {
  return request.put<void>(`/api/system/users/${id}`, dto)
}

/**
 * 踢用户下线（管理员）。
 * @note 接口约定先行，后端实现后生效。
 * @param id 目标用户 ID
 */
export function kickOffline(id: string) {
  return request.post<void>(`/api/system/users/${id}/kickout`)
}

/**
 * 数据统计汇总（管理员，用户数/在线数/新增文章数）。
 * @note 接口约定先行，后端实现后生效。
 * @param range 统计时间范围：today=当天 7d=近7天 30d=近30天
 */
export function getStatsSummary(range: 'today' | '7d' | '30d' = 'today') {
  return request.get<{
    userCount: number
    onlineCount: number
    newArticleCount: number
  }>('/api/system/stats/summary', { params: { range } })
}