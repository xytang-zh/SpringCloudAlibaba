<script setup lang="ts">
/**
 * 消息通知页：站内信列表（评论/回复/点赞/收藏/关注）。
 * @description 分页加载 + 未读高亮 + 单条/全部已读 + 点击跳转目标。
 */
import { onMounted, ref } from 'vue'
import { useRouter } from 'vue-router'
import { createDiscreteApi } from 'naive-ui'
import { messageApi } from '@sca/api'
import type { MessageVO } from '@sca/types'
import type { PageResult } from '@sca/types'

const { message } = createDiscreteApi(['message'])
const router = useRouter()

/** 消息列表（当前已加载） */
const messages = ref<MessageVO[]>([])
/** 分页信息 */
const pageInfo = ref<Pick<PageResult<MessageVO>, 'total' | 'hasNext'>>({ total: 0, hasNext: false })
/** 当前页码 */
const page = ref(1)
/** 加载中标识 */
const loading = ref(false)
/** 未读消息总数（顶部红点提示） */
const unreadCount = ref(0)

/** 事件类型 → 动作文案（列表展示用） */
const EVENT_TEXT: Record<string, string> = {
  COMMENT: '评论了你的文章',
  REPLY: '回复了你的评论',
  LIKE: '点赞了你的文章',
  FAVORITE: '收藏了你的文章',
  FOLLOW: '关注了你'
}

/** 加载一页消息（追加到列表） */
async function loadPage() {
  if (loading.value || !pageInfo.value.hasNext && page.value > 1 && messages.value.length > 0) {
    return
  }
  loading.value = true
  try {
    const result = await messageApi.pageMessages(page.value)
    messages.value = page.value === 1 ? result.records : [...messages.value, ...result.records]
    pageInfo.value = result
  } finally {
    loading.value = false
  }
}

/** 刷新未读计数 */
async function refreshUnread() {
  unreadCount.value = await messageApi.getUnreadCount()
}

/** 加载下一页（追加列表） */
function loadMore() {
  page.value += 1
  loadPage()
}

/**
 * 点击消息：先标记已读再跳转目标页。
 * @param item 消息
 */
async function openMessage(item: MessageVO) {
  if (!item.isRead) {
    await messageApi.markRead(item.id)
    item.isRead = true
    unreadCount.value = Math.max(0, unreadCount.value - 1)
  }
  navigateTo(item)
}

/** 一键全部已读 */
async function markAllRead() {
  await messageApi.markAllRead()
  messages.value.forEach((item) => {
    item.isRead = true
  })
  unreadCount.value = 0
  message.success('已全部标记为已读')
}

/** 按目标类型跳转：文章详情 / 用户主页；未知类型不跳转（兜底，避免崩溃） */
function navigateTo(item: MessageVO) {
  if (item.targetType === 'ARTICLE') {
    router.push(`/articles/${item.targetId}`)
  } else if (item.targetType === 'USER') {
    router.push(`/users/${item.targetId}`)
  }
}

/** 格式化时间（YYYY-MM-DD HH:mm） */
function formatTime(value?: string) {
  if (!value) {
    return ''
  }
  const date = new Date(value)
  const pad = (n: number) => String(n).padStart(2, '0')
  return `${date.getFullYear()}-${pad(date.getMonth() + 1)}-${pad(date.getDate())} ${pad(date.getHours())}:${pad(date.getMinutes())}`
}

onMounted(() => {
  loadPage()
  refreshUnread()
})
</script>

<template>
  <div class="w-full px-4 py-6">
    <div class="flex items-center justify-between mb-4">
      <h2 class="page-title">
        消息通知
        <n-tag v-if="unreadCount > 0" type="error" size="small" round class="ml-2">
          {{ unreadCount }} 条未读
        </n-tag>
      </h2>
      <n-button size="small" secondary :disabled="messages.length === 0" @click="markAllRead">
        全部已读
      </n-button>
    </div>

    <!-- A-P2-02 空态语义化：原 padding 档位 → blank-page（列表页空态档） -->
    <n-empty v-if="!loading && messages.length === 0" description="暂无消息" class="blank-page" />

    <div v-else class="space-y-2">
      <n-card
        v-for="item in messages"
        :key="item.id"
        class="message-item cursor-pointer transition-all"
        :class="{ 'message-item--unread': !item.isRead }"
        :bordered="true"
        :content-style="{ padding: '12px 16px' }"
        @click="openMessage(item)"
      >
        <div class="flex items-start gap-3">
          <n-avatar round size="small" :src="item.senderAvatar || undefined">
            {{ (item.senderNickname || 'U').charAt(0) }}
          </n-avatar>
          <div class="flex-1 min-w-0">
            <div class="text-body text-gray-800">
              <span class="font-medium">{{ item.senderNickname }}</span>
              <span class="text-gray-500"> {{ EVENT_TEXT[item.eventType] ?? item.eventType }}</span>
              <span v-if="item.targetTitle" class="text-gray-800">《{{ item.targetTitle }}》</span>
            </div>
            <div class="text-xs text-gray-400 mt-1">{{ formatTime(item.createdTime) }}</div>
          </div>
          <span
            v-if="!item.isRead"
            class="mt-1 w-2 h-2 rounded-full bg-red-500 shrink-0"
            title="未读"
          />
        </div>
      </n-card>

      <div class="text-center pt-2">
        <n-button v-if="pageInfo.hasNext" size="small" secondary :loading="loading" @click="loadMore">
          加载更多
        </n-button>
        <span v-else-if="messages.length > 0" class="text-xs text-gray-400">没有更多了</span>
      </div>
    </div>
  </div>
</template>

<style scoped>
.message-item--unread {
  --n-color: var(--color-brand-bg);
}
</style>