import { request } from '../index'

const ALLOWED_IMAGE_MIME = ['image/jpeg', 'image/png', 'image/gif', 'image/webp']

export const UPLOAD_ERR_TOO_LARGE = 'FILE_TOO_LARGE'
export const UPLOAD_ERR_INVALID_TYPE = 'INVALID_IMAGE_TYPE'

/**
 * 上传图片（system 服务 MinIO，需登录）。
 * @note 复用 spring-cloud-system 的 `POST /api/system/files/upload`，返回可访问图片 URL。
 *       调用层需 try/catch，失败时自行 message.error 提示；错误 code 见 UPLOAD_ERR_* 常量。
 * @param file 图片文件
 * @param maxSizeMB 最大文件大小（MB），默认 5
 * @returns 图片 URL
 */
export function uploadImage(file: File, maxSizeMB: number = 5): Promise<string> {
  if (!ALLOWED_IMAGE_MIME.includes(file.type)) {
    return Promise.reject(new Error(UPLOAD_ERR_INVALID_TYPE))
  }
  const maxBytes = maxSizeMB * 1024 * 1024
  if (file.size > maxBytes) {
    return Promise.reject(new Error(UPLOAD_ERR_TOO_LARGE))
  }
  const formData = new FormData()
  formData.append('file', file)
  return request.post<string>('/api/system/files/upload', formData, {
    headers: { 'Content-Type': 'multipart/form-data' }
  })
}