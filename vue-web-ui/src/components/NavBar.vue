<script setup lang="ts">
/**
 * CSDN 风格顶栏（全站统一）：汉堡折叠 + Blog 文本 + 搜索框 + Add/Alert/Chat 图标 + 头像/登录。
 * - 汉堡图标：折叠/展开左侧菜单（useLayoutStore.sidebarCollapsed），仅两栏布局页有效
 * - Blog 文本：点击回首页
 * - 搜索框：回车跳转 /search?q=
 * - Add：写文章（未登录先登录并携带 redirect 回跳）
 * - Alert：消息通知页 /messages
 * - Chat：私信/聊天页 /chats
 * - 头像：已登录点击进入个人主页 /dashboard；未登录展示「登录」按钮
 */
import { computed, onMounted, ref, watch } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { useUserStore } from '@/store/user'
import { useLayoutStore } from '@/store/layout'
import { messageApi, chatApi } from '@sca/api'
import { Menu, Add, Notifications, ChatbubbleEllipses } from '@vicons/ionicons5'

const route = useRoute()
const router = useRouter()
const userStore = useUserStore()
const layoutStore = useLayoutStore()

/** 是否已登录（token 非空即视为登录态，响应式） */
const isLoggedIn = computed(() => userStore.token !== '')

/** 站内消息未读数（顶栏红点） */
const msgUnread = ref(0)
/** 私信未读数（顶栏红点，汇总各会话未读） */
const chatUnread = ref(0)

/** 刷新顶栏未读红点（登录后拉取；路由变化时刷新，保证已读操作后红点联动） */
async function refreshBadges() {
  if (!isLoggedIn.value) {
    msgUnread.value = 0
    chatUnread.value = 0
    return
  }
  try {
    msgUnread.value = await messageApi.getUnreadCount()
  } catch {
    // 忽略（未登录/网络异常保持现状）
  }
  try {
    const conversations = await chatApi.listConversations()
    chatUnread.value = conversations.reduce((sum, conv) => sum + conv.unreadCount, 0)
  } catch {
    // 忽略
  }
}

onMounted(refreshBadges)
watch(() => route.path, refreshBadges)

/** 搜索关键字（回车触发搜索） */
const keyword = ref('')

/** 折叠/展开左侧菜单（汉堡图标） */
function toggleSidebar() {
  layoutStore.toggleSidebar()
  keyword.value = ''
}

/** 跳转博客首页 */
function goHome() {
  router.push('/')
}

/** 触发搜索：关键字非空才跳转搜索页 */
function goSearch() {
  const q = keyword.value.trim()
  if (!q) {
    return
  }
  router.push({ path: '/search', query: { q } })
}

/** 写文章：未登录先登录并携带 redirect，登录成功后回跳 */
function goWrite() {
  if (!isLoggedIn.value) {
    router.push({ path: '/login', query: { redirect: '/dashboard/write' } })
    return
  }
  router.push('/dashboard/write')
}

/** 消息通知页：未登录引导登录 */
function goMessages() {
  if (!isLoggedIn.value) {
    router.push({ path: '/login', query: { redirect: '/messages' } })
    return
  }
  router.push('/messages')
}

/** 私信/聊天页：未登录引导登录 */
function goChats() {
  if (!isLoggedIn.value) {
    router.push({ path: '/login', query: { redirect: '/chats' } })
    return
  }
  router.push('/chats')
}

/** 跳转个人主页 */
function goProfile() {
  router.push('/dashboard')
}
</script>

<template>
  <header class="h-14 bg-white border-b border-gray-200 sticky top-0 z-20">
    <div class="max-w-[1440px] mx-auto h-full px-4 flex items-center gap-3">
      <!-- 汉堡图标：折叠/展开左侧菜单 -->
      <n-button
        quaternary
        circle
        size="small"
        class="shrink-0"
        title="折叠/展开菜单"
        @click="toggleSidebar"
      >
        <template #icon>
          <n-icon :component="Menu" :size="20" />
        </template>
      </n-button>

      <!-- Blog 文本：点击回首页 -->
      <button class="text-xl font-bold text-gray-800 shrink-0 hover:text-indigo-600" @click="goHome">
        Blog
      </button>

      <!-- 搜索框 -->
      <div class="flex-1 max-w-md">
        <n-input
          v-model:value="keyword"
          placeholder="搜索你感兴趣的内容…"
          size="small"
          round
          clearable
          @keyup.enter="goSearch"
        />
      </div>

      <!-- 右侧操作区 -->
      <div class="flex items-center gap-2 shrink-0">
        <n-button quaternary circle size="small" title="写文章" @click="goWrite">
          <template #icon>
            <n-icon :component="Add" :size="20" />
          </template>
        </n-button>
        <n-badge :value="msgUnread" :max="99" :show="msgUnread > 0" :offset="[6, 4]">
          <n-button quaternary circle size="small" title="消息通知" @click="goMessages">
            <template #icon>
              <n-icon :component="Notifications" :size="19" />
            </template>
          </n-button>
        </n-badge>
        <n-badge :value="chatUnread" :max="99" :show="chatUnread > 0" :offset="[6, 4]">
          <n-button quaternary circle size="small" title="私信" @click="goChats">
            <template #icon>
              <n-icon :component="ChatbubbleEllipses" :size="19" />
            </template>
          </n-button>
        </n-badge>

        <template v-if="isLoggedIn">
          <!-- 已登录：头像点击进入个人主页 -->
          <n-button title="个人主页" @click="goProfile">
            <n-avatar round size="small" :src="userStore.userInfo?.avatar">
              {{ (userStore.userInfo?.nickname ?? userStore.userInfo?.username ?? 'U').charAt(0) }}
            </n-avatar>
          </n-button>
        </template>
        <template v-else>
          <!-- 未登录：登录按钮 -->
          <n-button size="small" type="primary" ghost @click="router.push('/login')">登录</n-button>
        </template>
      </div>
    </div>
  </header>
</template>