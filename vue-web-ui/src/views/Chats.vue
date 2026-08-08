<script setup lang="ts">
/**
 * 私信/聊天页：会话列表 + 聊天窗口。
 * @description 左侧会话列表（在线状态/未读角标），右侧聊天窗口（文本/图片、滚动加载历史、
 * WebSocket 实时接收、发送后回写）。发送走 REST（含关注与条数限制），接收走 WS + 增量拉取兜底。
 */
import { nextTick, onMounted, ref } from 'vue'
import { chatApi } from '@sca/api'
import { useChatSocket } from '@/composables/useChatSocket'
import type { ChatConversationVO, ChatMessageVO } from '@sca/types'

/** 会话列表 */
const conversations = ref<ChatConversationVO[]>([])
/** 当前会话 */
const activeConversation = ref<ChatConversationVO | null>(null)
/** 当前会话消息（正序：旧→新，最新在底部） */
const chatMessages = ref<ChatMessageVO[]>([])
/** 文本输入 */
const text = ref('')
/** 发送中标识 */
const sending = ref(false)
/** 历史加载中标识 */
const loadingMore = ref(false)
/** 历史分页 */
const historyPage = ref(1)
/** 是否还有更早历史 */
const hasMore = ref(false)
/** 消息区滚动容器 ref */
const scrollRef = ref<HTMLElement | null>(null)
/** 图片选择器 ref */
const fileInputRef = ref<HTMLInputElement | null>(null)

/** 私有信 WebSocket（自动重连 + 心跳 + 增量拉取兜底） */
const { connected, onMessage: onWsMessage } = useChatSocket()

/** 加载会话列表 */
async function loadConversations() {
  conversations.value = await chatApi.listConversations()
}

/**
 * 选中会话：清零未读、加载历史消息、切换聊天窗口。
 * @param conv 会话
 */
async function selectConversation(conv: ChatConversationVO) {
  activeConversation.value = conv
  chatMessages.value = []
  historyPage.value = 1
  conv.unreadCount = 0
  await chatApi.markConversationRead(conv.id)
  await loadHistory()
  scrollToBottom()
}

/** 加载历史消息（分页，倒序返回后反转为正序；加载更早时向头部插入） */
async function loadHistory() {
  if (!activeConversation.value || loadingMore.value) {
    return
  }
  loadingMore.value = true
  try {
    const result = await chatApi.pageMessages(activeConversation.value.id, historyPage.value)
    hasMore.value = result.hasNext
    const list = [...result.records].reverse()
    chatMessages.value = historyPage.value === 1 ? list : [...list, ...chatMessages.value]
  } finally {
    loadingMore.value = false
  }
}

/** 加载更早一页历史 */
async function loadMoreHistory() {
  historyPage.value += 1
  const prevScrollHeight = scrollRef.value?.scrollHeight ?? 0
  await loadHistory()
  // 保持滚动位置（顶部插入更多历史）
  await nextTick()
  if (scrollRef.value) {
    scrollRef.value.scrollTop = scrollRef.value.scrollHeight - prevScrollHeight
  }
}

/** 发送文本消息 */
async function sendText() {
  const content = text.value.trim()
  if (!content || !activeConversation.value || sending.value) {
    return
  }
  sending.value = true
  try {
    const msg = await chatApi.sendMessage({
      receiverId: activeConversation.value.otherUserId,
      msgType: 1,
      content
    })
    chatMessages.value.push(msg)
    text.value = ''
    scrollToBottom()
  } catch {
    // 关注限制/条数限制等错误由拦截器统一提示
  } finally {
    sending.value = false
  }
}

/** 选择图片并上传发送 */
async function onPickImage(event: Event) {
  const file = (event.target as HTMLInputElement).files?.[0]
  if (!file || !activeConversation.value) {
    return
  }
  sending.value = true
  try {
    const url = await chatApi.uploadImage(file)
    const msg = await chatApi.sendMessage({
      receiverId: activeConversation.value.otherUserId,
      msgType: 2,
      imageUrl: url
    })
    chatMessages.value.push(msg)
    scrollToBottom()
  } catch {
    // 上传/发送失败由拦截器统一提示
  } finally {
    sending.value = false
    fileInputRef.value && (fileInputRef.value.value = '')
  }
}

/** 订阅 WebSocket 实时推送：当前会话追加消息，其他会话更新未读 */
onWsMessage((msg) => {
  if (activeConversation.value && msg.conversationId === activeConversation.value.id) {
    chatMessages.value.push(msg)
    scrollToBottom()
    return
  }
  const conv = conversations.value.find((item) => item.id === msg.conversationId)
  if (conv) {
    conv.unreadCount += 1
  }
})

/** 滚动消息区到底部（新消息时） */
function scrollToBottom() {
  nextTick(() => {
    if (scrollRef.value) {
      scrollRef.value.scrollTop = scrollRef.value.scrollHeight
    }
  })
}

/** 格式化时间（HH:mm，跨日显示日期） */
function formatTime(value?: string) {
  if (!value) {
    return ''
  }
  const date = new Date(value)
  const pad = (n: number) => String(n).padStart(2, '0')
  return `${pad(date.getHours())}:${pad(date.getMinutes())}`
}

onMounted(() => {
  loadConversations()
})
</script>

<template>
  <div class="max-w-6xl mx-auto px-4 py-6">
    <div class="flex items-center justify-between mb-4">
      <h2 class="text-xl font-semibold text-gray-800">私信</h2>
      <n-tag :type="connected ? 'success' : 'default'" size="small" round>
        {{ connected ? '已连接' : '连接中…' }}
      </n-tag>
    </div>

    <div class="flex gap-4 h-[560px]">
      <!-- 左侧会话列表 -->
      <div class="w-72 shrink-0 bg-white rounded-2xl border border-gray-100 overflow-y-auto">
        <n-empty v-if="conversations.length === 0" description="暂无会话" class="py-16" />
        <div
          v-for="conv in conversations"
          :key="conv.id"
          class="flex items-center gap-3 px-4 py-3 cursor-pointer hover:bg-gray-50 transition-colors"
          :class="activeConversation?.id === conv.id ? 'bg-blue-50' : ''"
          @click="selectConversation(conv)"
        >
          <div class="relative shrink-0">
            <n-avatar round size="small" :src="conv.otherAvatar || undefined">
              {{ (conv.otherNickname || 'U').charAt(0) }}
            </n-avatar>
            <span
              v-if="conv.online"
              class="absolute bottom-0 right-0 w-2.5 h-2.5 bg-green-500 rounded-full border-2 border-white"
            />
          </div>
          <div class="flex-1 min-w-0">
            <div class="text-sm text-gray-800 font-medium truncate">{{ conv.otherNickname }}</div>
            <div class="text-xs text-gray-400 truncate">{{ conv.lastMessageTxt || '暂无消息' }}</div>
          </div>
          <n-badge v-if="conv.unreadCount > 0" :value="conv.unreadCount" :max="99" />
        </div>
      </div>

      <!-- 右侧聊天窗口 -->
      <div class="flex-1 bg-white rounded-2xl border border-gray-100 flex flex-col">
        <template v-if="activeConversation">
          <div class="px-4 py-3 border-b border-gray-100 flex items-center gap-2">
            <n-avatar round size="small" :src="activeConversation.otherAvatar || undefined">
              {{ (activeConversation.otherNickname || 'U').charAt(0) }}
            </n-avatar>
            <span class="font-medium text-gray-800">{{ activeConversation.otherNickname }}</span>
            <span
              v-if="activeConversation.online"
              class="text-xs text-green-500"
            >在线</span>
          </div>

          <!-- 消息区 -->
          <div ref="scrollRef" class="flex-1 overflow-y-auto px-4 py-4 space-y-3">
            <div v-if="hasMore" class="text-center">
              <n-button size="tiny" secondary :loading="loadingMore" @click="loadMoreHistory">
                加载更早
              </n-button>
            </div>
            <n-empty v-if="chatMessages.length === 0" description="打个招呼吧" class="py-12" />
            <div
              v-for="msg in chatMessages"
              :key="msg.id"
              class="flex"
              :class="msg.senderId === activeConversation.otherUserId ? 'justify-start' : 'justify-end'"
            >
              <div
                class="max-w-[70%] px-3 py-2 rounded-2xl text-sm break-words"
                :class="msg.senderId === activeConversation.otherUserId
                  ? 'bg-gray-100 text-gray-800'
                  : 'bg-blue-500 text-white'"
              >
                <img
                  v-if="msg.msgType === 2 && msg.imageUrl"
                  :src="msg.imageUrl"
                  class="max-w-56 rounded-lg"
                  alt="图片消息"
                />
                <span v-else>{{ msg.content }}</span>
                <div
                  class="text-xs mt-1"
                  :class="msg.senderId === activeConversation.otherUserId ? 'text-gray-400' : 'text-blue-100'"
                >
                  {{ formatTime(msg.createdTime) }}
                </div>
              </div>
            </div>
          </div>

          <!-- 输入区 -->
          <div class="px-4 py-3 border-t border-gray-100">
            <div class="flex items-end gap-2">
              <input
                ref="fileInputRef"
                type="file"
                accept="image/jpeg,image/png,image/webp"
                class="hidden"
                @change="onPickImage"
              />
              <n-button
                quaternary
                circle
                size="small"
                title="发送图片"
                @click="fileInputRef?.click()"
              >📷</n-button>
              <n-input
                v-model:value="text"
                type="textarea"
                :autosize="{ minRows: 1, maxRows: 4 }"
                placeholder="输入私信内容（未互相关注仅可发送一条）"
                @keydown.enter.exact.prevent="sendText"
              />
              <n-button type="primary" :disabled="!text.trim()" :loading="sending" @click="sendText">
                发送
              </n-button>
            </div>
          </div>
        </template>

        <div v-else class="flex-1 flex items-center justify-center">
          <n-empty description="选择左侧会话开始聊天" />
        </div>
      </div>
    </div>
  </div>
</template>