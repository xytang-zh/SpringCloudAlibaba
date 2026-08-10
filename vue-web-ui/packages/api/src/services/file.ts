import { request } from '../index'

/**
 * 上传图片（system 服务 MinIO，需登录）。
 * @note 复用 spring-cloud-system 的 `POST /api/system/files/upload`，返回可访问图片 URL。
 * @param file 图片文件（JPG/PNG/WebP，≤5MB）
 * @returns 图片 URL
 */
export function uploadImage(file: File) {
  const formData = new FormData()
  formData.append('file', file)
  return request.post<string>('/api/system/files/upload', formData, {
    // multipart 由 axios 自动生成 boundary；显式声明类型避免默认 application/json
    headers: { 'Content-Type': 'multipart/form-data' }
  })
}