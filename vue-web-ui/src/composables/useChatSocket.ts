import { ref, watch, onUnmounted } from 'vue'
import { useWebSocket } from '@vueuse/core'
import { getToken } from '@sca/utils'
import { chatApi } from '@sca/api'
import type { ChatMessageVO } from '@sca/types'

/**
 * 私信 WebSocket 封装（基于 @vueuse/core useWebSocket）。
 * @description 主通道为实时推送，断线自动重连 + 心跳保活；重连后调用方用
 * {@link reconnectAndCatchUp} 触发游标增量拉取兜底，保证断线期间消息不丢。
 */
export function useChatSocket() {
  /** 连接状态（供 UI 展示"已连接/重连中"） */
  const connected = ref(false)

  // 拼接 WS 地址：相对路径走 vite /ws 代理（dev），生产用 VITE_WS_BASE_URL 覆盖
  const token = getToken().replace(/^Bearer\s+/i, '')
  const wsBase = import.meta.env.VITE_WS_BASE_URL as string | undefined
  const hostWs = `${location.protocol === 'https:' ? 'wss' : 'ws'}://${location.host}`
  const wsUrl = `${wsBase || hostWs}/ws/chat?token=${encodeURIComponent(token)}`

  const { status, data, send, open, close } = useWebSocket(wsUrl, {
    // 自动重连：最多 10 次，间隔 3s
    autoReconnect: { retries: 10, delay: 3000 },
    // 心跳：30s 发 ping，60s 未收到 pong 视为断线触发重连
    heartbeat: { message: 'ping', interval: 30000, pongTimeout: 60000 },
    onConnected: () => {
      connected.value = true
    },
    onDisconnected: () => {
      connected.value = false
    },
    onError: () => {
      connected.value = false
    }
  })

  /**
   * 订阅实时推送的新私信（JSON 解析，忽略 pong 等非业务帧）。
   * @param cb 收到私信消息的回调
   */
  function onMessage(cb: (msg: ChatMessageVO) => void): void {
    watch(data, (raw) => {
      if (!raw) {
        return
      }
      try {
        cb(JSON.parse(raw) as ChatMessageVO)
      } catch {
        // 忽略非 JSON 帧（心跳 pong 等）
      }
    })
  }

  /**
   * 发送一条消息（备用通道；主流程发送走 REST `chatApi.sendMessage`）。
   * @param msg 待发送消息 VO
   */
  function sendMessage(msg: ChatMessageVO): void {
    send(JSON.stringify(msg))
  }

  /**
   * 主动重连并触发游标增量拉取（断线补拉，保证消息不丢不重）。
   * @param conversationId 会话 ID
   * @param afterId        上次拉取到的最大消息 ID（游标）
   * @returns 增量消息列表
   */
  function reconnectAndCatchUp(conversationId: string, afterId: string) {
    open()
    return chatApi.pullIncrement(conversationId, afterId)
  }

  // 组件卸载时关闭连接，避免内存泄漏（前端红线）
  onUnmounted(() => {
    close()
  })

  return { connected, status, onMessage, sendMessage, reconnectAndCatchUp, close }
}