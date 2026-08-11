import { request } from '../index'

/** 枚举元数据项（type=枚举类型 code=存库字符码 label=中文文本） */
export interface EnumMeta {
  /** 枚举类型标识（如 UserStatus/ArticleStatus） */
  type: string
  /** 存库字符码（与后端枚举 code 一致） */
  code: string
  /** 中文文本（与后端枚举 desc 一致） */
  label: string
}

/**
 * system 服务业务枚举元数据（用户/角色/菜单/告警状态，供下拉框/筛选动态渲染）。
 * @returns 全部业务枚举的 [{type, code, label}] 列表
 */
export function fetchSystemEnums() {
  return request.get<EnumMeta[]>('/api/system/enums')
}

/**
 * blog 服务业务枚举元数据（文章/评论/同步状态，供下拉框/筛选动态渲染）。
 * @returns 全部业务枚举的 [{type, code, label}] 列表
 */
export function fetchBlogEnums() {
  return request.get<EnumMeta[]>('/api/blog/enums')
}

/**
 * 按枚举类型过滤元数据（前端下拉框按 type 取可选项）。
 * @param metas 枚举元数据列表
 * @param type 目标枚举类型（如 UserStatus/ArticleStatus）
 * @returns 过滤后的 [{code, label}] 列表
 */
export function filterEnumsByType(metas: EnumMeta[], type: string): EnumMeta[] {
  return metas.filter((item) => item.type === type)
}