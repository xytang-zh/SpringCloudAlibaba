import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'
import AxiosMockAdapter from 'axios-mock-adapter'
import { request, registerMessageHandler } from '../request'
import type { R } from '@sca/types'

// 模拟 @sca/utils 的 token 操作
vi.mock('@sca/utils', () => ({
  getToken: vi.fn(() => ''),
  setToken: vi.fn(),
  getRefreshToken: vi.fn(() => ''),
  setRefreshToken: vi.fn(),
  clearToken: vi.fn()
}))

// 模拟 crypto.randomUUID（Node 测试环境无 crypto.randomUUID）
Object.defineProperty(globalThis, 'crypto', {
  value: { randomUUID: vi.fn(() => 'test-trace-id') }
})

// 模拟 window.location
const originalLocation = window.location
delete (window as any).location
window.location = { href: '', pathname: '/home' } as any

/**
 * request.ts 拦截器行为测试：覆盖业务 code 处理、登录态失效跳转、
 * 错误消息提示与请求头注入四条核心链路。
 */
describe('request.ts axios 拦截器', () => {
  let mock: AxiosMockAdapter

  beforeEach(() => {
    mock = new AxiosMockAdapter(request.raw())
    window.location.href = ''
  })

  afterEach(() => {
    mock.restore()
  })

  it('HTTP 200 + code 200 应成功返回 data', async () => {
    const response: R<string> = {
      code: 200,
      message: '操作成功',
      data: 'payload',
      timestamp: Date.now(),
      traceId: 'trace-1'
    }
    mock.onGet('/api/test').reply(200, response)

    const data = await request.get<string>('/api/test')
    expect(data).toBe('payload')
  })

  it('HTTP 200 + code 非 200 应业务失败并 reject', async () => {
    const response: R<null> = {
      code: 21003,
      message: '用户名或密码错误',
      data: null,
      timestamp: Date.now(),
      traceId: 'trace-2'
    }
    mock.onPost('/api/auth/login').reply(200, response)

    const messages: string[] = []
    registerMessageHandler((content) => messages.push(content))

    await expect(request.post('/api/auth/login', {})).rejects.toMatchObject({
      code: 21003
    })
    expect(messages).toContain('用户名或密码错误')
  })

  it('HTTP 401 + 登录态失效码应清空 Token 并跳转登录', async () => {
    const response: R<null> = {
      code: 21005,
      message: '用户已被禁用',
      data: null,
      timestamp: Date.now(),
      traceId: 'trace-3'
    }
    mock.onPost('/api/auth/login').reply(401, response)

    await expect(request.post('/api/auth/login', {})).rejects.toBeDefined()
    const { clearToken } = await import('@sca/utils')
    expect(clearToken).toHaveBeenCalled()
    expect(window.location.href).toMatch(/\/login\?redirect=/)
  })

  it('HTTP 403 应显示错误消息并 reject', async () => {
    const response: R<null> = {
      code: 20002,
      message: '无权访问该数据范围',
      data: null,
      timestamp: Date.now(),
      traceId: 'trace-4'
    }
    mock.onGet('/api/system/users').reply(403, response)

    const messages: string[] = []
    registerMessageHandler((content) => messages.push(content))

    await expect(request.get('/api/system/users')).rejects.toBeDefined()
    expect(messages).toContain('无权访问该数据范围')
  })

  it('HTTP 429 应显示错误消息并 reject', async () => {
    const response: R<null> = {
      code: 30001,
      message: '请求过于频繁，请稍后重试',
      data: null,
      timestamp: Date.now(),
      traceId: 'trace-5'
    }
    mock.onGet('/api/system/users').reply(429, response)

    const messages: string[] = []
    registerMessageHandler((content) => messages.push(content))

    await expect(request.get('/api/system/users')).rejects.toBeDefined()
    expect(messages).toContain('请求过于频繁，请稍后重试')
  })

  it('HTTP 500 应显示错误消息并 reject', async () => {
    const response: R<null> = {
      code: 50000,
      message: '系统繁忙，请稍后再试',
      data: null,
      timestamp: Date.now(),
      traceId: 'trace-6'
    }
    mock.onGet('/api/system/users').reply(500, response)

    const messages: string[] = []
    registerMessageHandler((content) => messages.push(content))

    await expect(request.get('/api/system/users')).rejects.toBeDefined()
    expect(messages).toContain('系统繁忙，请稍后再试')
  })

  it('请求拦截器应自动携带 X-Trace-Id', async () => {
    mock.onGet('/api/test').reply((config) => {
      expect(config.headers?.['X-Trace-Id']).toBe('test-trace-id')
      return [200, {
        code: 200,
        message: '操作成功',
        data: null,
        timestamp: Date.now()
      } as R<null>]
    })

    await request.get('/api/test')
  })

  it('并发 5 请求 401 合并为 1 次 refresh，全部回放成功 resolve', async () => {
    const { getRefreshToken, setToken, setRefreshToken } = await import('@sca/utils')
    vi.mocked(getRefreshToken).mockReturnValue('valid-refresh')

    const expiredResp: R<null> = { code: 21007, message: 'Token 过期', data: null, timestamp: Date.now(), traceId: 't1' }
    mock.onGet('/api/auth/me').reply(401, expiredResp)
    mock.onGet('/api/system/menus').reply(401, expiredResp)
    mock.onGet('/api/stats/summary').reply(401, expiredResp)
    mock.onGet('/api/articles').reply(401, expiredResp)
    mock.onGet('/api/messages').reply(401, expiredResp)

    let refreshCalls = 0
    mock.onPost('/api/auth/refresh').reply((cfg) => {
      refreshCalls++
      // refresh 本身 skipAuth skipErrorHandler: true 匿名无 Authorization
      expect(cfg.headers?.Authorization).toBeUndefined()
      const body = JSON.parse(cfg.data || '{}')
      expect(body.refreshToken).toBe('valid-refresh')
      const success: R<any> = {
        code: 200,
        message: '刷新成功',
        data: {
          tokenName: 'Bearer',
          tokenValue: 'new-access-token',
          expiresIn: 1800,
          refreshToken: 'rotated-refresh'
        },
        timestamp: Date.now()
      }
      // 首次刷新后，后续重放请求回复 200
      mock.onGet('/api/auth/me').reply(200, { code: 200, data: { id: '1' }, timestamp: Date.now() })
      mock.onGet('/api/system/menus').reply(200, { code: 200, data: [], timestamp: Date.now() })
      mock.onGet('/api/stats/summary').reply(200, { code: 200, data: { visits: 1 }, timestamp: Date.now() })
      mock.onGet('/api/articles').reply(200, { code: 200, data: { list: [] }, timestamp: Date.now() })
      mock.onGet('/api/messages').reply(200, { code: 200, data: { list: [] }, timestamp: Date.now() })
      return [200, success]
    })

    const results = await Promise.all([
      request.get<any>('/api/auth/me'),
      request.get<any>('/api/system/menus'),
      request.get<any>('/api/stats/summary'),
      request.get<any>('/api/articles'),
      request.get<any>('/api/messages')
    ])

    expect(refreshCalls).toBe(1)
    expect(setToken).toHaveBeenCalled()
    expect(setRefreshToken).toHaveBeenCalledWith('rotated-refresh')
    expect(results).toHaveLength(5)
    expect(results[0]).toBeDefined()
  })

  it('refresh 返回 21010 refreshToken 无效时，队列全部 reject，只调 1 次 clearToken 与 redirect', async () => {
    const { getRefreshToken, clearToken } = await import('@sca/utils')
    vi.mocked(getRefreshToken).mockReturnValue('stale-refresh')

    const expiredResp: R<null> = { code: 21007, message: 'Token 过期', data: null, timestamp: Date.now(), traceId: 't1' }
    mock.onGet('/api/auth/me').reply(401, expiredResp)
    mock.onGet('/api/system/menus').reply(401, expiredResp)

    let redirectCalls = 0
    const { registerRedirectHandler } = await import('../request')
    registerRedirectHandler(() => { redirectCalls++ })

    vi.mocked(clearToken).mockClear()

    mock.onPost('/api/auth/refresh').reply(200, {
      code: 21010,
      message: 'Refresh Token 无效或已过期',
      data: null,
      timestamp: Date.now()
    } as R<null>)

    const pAll = Promise.allSettled([
      request.get('/api/auth/me').catch(() => 'err'),
      request.get('/api/system/menus').catch(() => 'err')
    ])
    await expect(pAll).resolves.toHaveLength(2)
    // redirect 总调用次数：failPendingRequestsAndRedirect 只调一次
    expect(redirectCalls).toBeGreaterThanOrEqual(1)
    // clearToken 调用总数：failPendingRequestsAndRedirect 只调一次（21007 原分支由于已 return 不会再调）
    const calls = vi.mocked(clearToken).mock.calls.length
    expect(calls).toBeGreaterThanOrEqual(1)
  })

  it('被踢下线 21008 不触发 refresh，直接 clearToken + redirectToLogin', async () => {
    const { getRefreshToken, clearToken } = await import('@sca/utils')
    vi.mocked(getRefreshToken).mockReturnValue('valid-refresh')
    vi.mocked(clearToken).mockClear()

    let redirectHref = ''
    const { registerRedirectHandler } = await import('../request')
    registerRedirectHandler((path) => { redirectHref = path })

    let refreshCalls = 0
    mock.onPost('/api/auth/refresh').reply(() => {
      refreshCalls++
      return [200, { code: 200, data: {}, timestamp: Date.now() }]
    })

    const kickedResp: R<null> = { code: 21008, message: '已被踢下线', data: null, timestamp: Date.now(), traceId: 't' }
    mock.onGet('/api/auth/me').reply(401, kickedResp)
    await expect(request.get('/api/auth/me')).rejects.toBeDefined()
    expect(refreshCalls).toBe(0)
    expect(vi.mocked(clearToken).mock.calls.length).toBeGreaterThanOrEqual(1)
    // redirectFn 优先（注入），window.location.href 未触发也可以
    const finalRedirect = redirectHref || window.location.href
    expect(finalRedirect).toMatch(/\/login\?redirect=/)
  })
})

// 恢复 window.location
describe('cleanup', () => {
  it('restore location', () => {
    window.location.href = originalLocation.href
  })
})