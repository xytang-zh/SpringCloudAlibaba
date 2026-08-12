import { onBeforeUnmount, ref } from 'vue'
import { createDiscreteApi } from 'naive-ui'

/** 最大重连次数：连续失败达到上限后停止重连并提示用户手动刷新（防止无限重连轰炸） */
const MAX_RETRY_ATTEMPTS = 8

/** WebSocket 组合式函数配置 */
export interface UseWebSocketOptions {
  /** WebSocket 地址（相对路径，经 vite /ws 代理到网关） */
  url: string
  /** 收到服务端消息回调（参数为原始文本，由调用方自行 JSON.parse） */
  onMessage: (data: string) => void
  /** 心跳间隔（毫秒），默认 30s */
  heartbeatInterval?: number
  /** 消息超时（毫秒），超过未收到消息则主动重连，默认 60s */
  messageTimeout?: number
  /** 首重连延迟（毫秒），默认 1s，后续指数退避 1s→2s→4s→8s 封顶 */
  reconnectDelay?: number
}

/**
 * WebSocket 组合式函数：自动指数退避重连 + 心跳保活 + 卸载时关闭。
 * @description 服务端约定：收到 {@code ping} 回 {@code pong}；前端据此判断连接存活，
 * 超过 messageTimeout 未收到任何消息则主动重连。组件卸载时自动关闭，避免内存泄漏。
 */
export function useWebSocket(options: UseWebSocketOptions) {
  // discrete API：composable 无组件上下文，需用 createDiscreteApi 弹全局 message（对齐 Monitor.vue 用法）
  const { message } = createDiscreteApi(['message'])
  const connected = ref(false)
  let ws: WebSocket | null = null
  let heartbeatTimer: ReturnType<typeof setInterval> | null = null
  let timeoutTimer: ReturnType<typeof setTimeout> | null = null
  let reconnectTimer: ReturnType<typeof setTimeout> | null = null
  let manualClosed = false
  /** 重连次数（指数退避使用，onopen 成功后清零） */
  let retryAttempts = 0

  const heartbeatMs = options.heartbeatInterval ?? 30000
  const timeoutMs = options.messageTimeout ?? 60000
  /** 首重连基础延迟（默认 1s），指数退避：base * 2^n */
  const baseRetryMs = options.reconnectDelay ?? 1000

  /** 重置消息超时计时器（收到任何消息都视为连接存活） */
  function resetTimeout() {
    if (timeoutTimer) {
      clearTimeout(timeoutTimer)
    }
    timeoutTimer = setTimeout(() => {
      ws?.close()
    }, timeoutMs)
  }

  /** 启动心跳：定时发送 ping 并持续检测消息超时 */
  function startHeartbeat() {
    stopHeartbeat()
    heartbeatTimer = setInterval(() => {
      if (ws?.readyState === WebSocket.OPEN) {
        ws.send('ping')
      }
    }, heartbeatMs)
    resetTimeout()
  }

  /** 停止心跳与超时计时器 */
  function stopHeartbeat() {
    if (heartbeatTimer) {
      clearInterval(heartbeatTimer)
      heartbeatTimer = null
    }
    if (timeoutTimer) {
      clearTimeout(timeoutTimer)
      timeoutTimer = null
    }
  }

  /** 计划重连（手动关闭后不再重连）：指数退避 1s→2s→4s→8s 封顶 */
  function scheduleReconnect() {
    if (manualClosed) {
      return
    }
    // 重连次数达到上限：停止重连并提示（上限后不再发起新连接，需用户手动刷新页面试试）
    if (retryAttempts >= MAX_RETRY_ATTEMPTS) {
      manualClosed = true
      message.error('连接失败，请刷新页面重试')
      return
    }
    retryAttempts += 1
    const backoff = Math.min(baseRetryMs * Math.pow(2, retryAttempts - 1), 8000)
    reconnectTimer = setTimeout(() => {
      connect()
    }, backoff)
  }

  /** 建立连接并绑定事件 */
  function connect() {
    if (manualClosed) {
      return
    }
    ws = new WebSocket(options.url)
    ws.onopen = () => {
      connected.value = true
      retryAttempts = 0
      startHeartbeat()
    }
    ws.onmessage = (event) => {
      resetTimeout()
      const raw = event.data as string
      // 401 帧识别：服务端推送的认证失效帧（JSON code===401）→ 停止重连并提示，避免无意义的重试
      try {
        const parsed = JSON.parse(raw) as unknown
        if (
          parsed !== null &&
          typeof parsed === 'object' &&
          'code' in parsed &&
          (parsed as { code?: number }).code === 401
        ) {
          manualClosed = true
          message.error('认证失效，请刷新重试')
          stopHeartbeat()
          ws?.close()
          return
        }
      } catch (err) {
        // 静默合法：非 JSON 帧（心跳 pong / 普通文本），不参与 401 识别
      }
      options.onMessage(raw)
    }
    ws.onclose = () => {
      connected.value = false
      stopHeartbeat()
      scheduleReconnect()
    }
    ws.onerror = () => {
      ws?.close()
    }
  }

  /** 卸载时关闭连接并清理所有计时器（防内存泄漏） */
  onBeforeUnmount(() => {
    manualClosed = true
    stopHeartbeat()
    if (reconnectTimer) {
      clearTimeout(reconnectTimer)
    }
    ws?.close()
  })

  connect()

  return { connected }
}