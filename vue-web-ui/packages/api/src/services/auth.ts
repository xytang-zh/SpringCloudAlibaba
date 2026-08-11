import { request, type RequestConfig } from '../index'
import type {
  CaptchaVO,
  LoginDTO,
  LoginVO,
  PasswordUpdateDTO,
  RefreshTokenDTO,
  RegisterDTO,
  UserInfoVO
} from '@sca/types'

/**
 * 获取文字图形验证码。
 * @returns 验证码标识与 Base64 图片（提交登录时需回传 captchaKey）
 */
export function getCaptcha() {
  return request.get<CaptchaVO>('/api/auth/captcha')
}

/**
 * 账号密码登录（需文字验证码，校验忽略大小写、一次性消费）。
 * @param dto 登录入参（账号、密码、验证码）
 * @returns 登录态（Token + 用户基础信息）
 */
export function login(dto: LoginDTO) {
  return request.post<LoginVO>('/api/auth/login', dto)
}

/**
 * 账号注册（注册成功自动登录，直接返回登录态）。
 * @param dto 注册入参（账号、密码、确认密码）
 * @returns 登录态（与登录一致）
 */
export function register(dto: RegisterDTO) {
  return request.post<LoginVO>('/api/auth/register', dto)
}

/**
 * 登出（使服务端会话失效，前端同步清理本地登录态）。
 * @param config 请求配置——登出时建议传 { skipErrorHandler: true }：
 *               网关对已失效会话返回 401 属正常预期，跳过统一拦截可避免被重定向到登录页，
 *               由 store 自行清理登录态并跳转首页。
 */
export function logout(config?: RequestConfig) {
  return request.post<void>('/api/auth/logout', undefined, config)
}

/** 当前登录用户信息（用于路由守卫与顶栏展示） */
export function getMe() {
  return request.get<UserInfoVO>('/api/auth/me')
}

/**
 * 修改密码（需登录，成功后需重新登录）。
 * @param dto 旧密码 + 新密码 + 确认密码
 */
export function updatePassword(dto: PasswordUpdateDTO) {
  return request.patch<void>('/api/auth/me/password', dto)
}

/**
 * 使用 Refresh Token 刷新访问令牌（一次性消费 + Rotate）。
 * @description skipAuth：刷新端点白名单，禁止携带过期的 Authorization，避免 401 死循环；
 * skipErrorHandler：21010 等失败码由拦截器统一判定是否重刷/跳登录，不走 handleBizError 防止消息反复提示。
 * @param dto refreshToken
 * @returns 全新登录态（新 accessToken + 新 refreshToken）
 */
export function refresh(dto: RefreshTokenDTO) {
  return request.post<LoginVO>('/api/auth/refresh', dto, { skipAuth: true, skipErrorHandler: true })
}
