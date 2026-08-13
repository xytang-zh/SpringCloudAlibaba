<template>
  <!-- A-P2-01 层级语义化：z-20 → z-nav（uno-preset zIndex token，吸顶顶栏档 100） -->
  <header class="h-14 bg-card rounded-lg border border-neutral shadow-card sticky top-2.5 z-nav">
    <!-- grid 三列（1fr/auto/1fr）：左右各占 1fr 对称，搜索框在整页真实水平居中 -->
    <div class="max-w-[1440px] mx-auto h-full px-4 grid grid-cols-[1fr_auto_1fr] items-center gap-x-4">
      <!-- 左列：Blog 文本（左对齐，点击回首页） -->
      <div class="justify-self-start">
        <!-- A-P1-05 站名字号语义化：text-xl → text-h3（20px 等价）；!p-0 保留：必须覆盖 Naive UI 按钮默认 padding，否则顶栏「Blog」文本垂直偏移 -->
        <n-button text class="text-h3 font-bold text-text1 shrink-0 hover:text-brand-pressed !p-0" @click="goHome">
          Blog
        </n-button>
      </div>

      <!-- 中列：搜索框（整页水平居中；窄屏收缩防三列挤压，sm+ 恢复完整宽度） -->
      <div class="w-full min-w-0 max-w-40 sm:max-w-md justify-self-center">
        <n-input v-model:value="keyword" placeholder="搜索你感兴趣的内容…" size="small" round clearable class="search-input"
          @keyup.enter="goSearch">
          <template #prefix>
            <n-icon :component="Search" class="text-text3" />
          </template>
        </n-input>
      </div>

      <!-- 右列：图标/头像区（右对齐，图标按钮 hover 统一品牌色） -->
      <div class="flex items-center gap-1 shrink-0 justify-self-end nav-actions">
        <!-- 主题开关（frontend-ui-refine）：图标语义随当前主题翻转——浅色显月亮（点击切深色）、深色显太阳（点击切浅色） -->
        <n-button
          quaternary
          circle
          size="small"
          :title="isDark ? '切换到浅色' : '切换到深色'"
          class="nav-icon-btn"
          @click="toggleTheme"
        >
          <template #icon>
            <n-icon :component="isDark ? SunnyOutline : MoonOutline" :size="19" />
          </template>
        </n-button>
        <n-button quaternary circle size="small" title="写文章" class="nav-icon-btn hidden md:inline-flex" @click="goWrite">
          <template #icon>
            <n-icon :component="Add" :size="20" />
          </template>
        </n-button>
        <n-badge :value="msgUnread" :max="99" :show="msgUnread > 0" :offset="[6, 4]">
          <n-button quaternary circle size="small" title="消息通知" class="nav-icon-btn" @click="goMessages">
            <template #icon>
              <n-icon :component="Notifications" :size="19" />
            </template>
          </n-button>
        </n-badge>

        <template v-if="isLoggedIn">
          <!-- 已登录：头像点击/悬浮展开下拉（frontend-ui-refine 4.3：原 hover-only 在触摸设备不可用，
               改双触发；不再点击直达个人主页——下拉内「我的主页」承担导航） -->
          <n-dropdown trigger="click" :options="dropdownOptions" @select="handleDropdown">
            <n-button text title="个人中心" class="ml-1">
              <n-avatar round size="small" :src="userStore.userInfo?.avatar">
                {{ (userStore.userInfo?.nickname ?? userStore.userInfo?.username ?? 'U').charAt(0) }}
              </n-avatar>
            </n-button>
          </n-dropdown>
        </template>
        <template v-else>
          <!-- 未登录：登录按钮 -->
          <n-button size="small" type="primary" ghost class="ml-1" @click="router.push('/login')">
            登录
          </n-button>
        </template>
      </div>
    </div>
  </header>
</template>

<script setup lang="ts">
/**
 * CSDN 风格顶栏（全站统一）：汉堡折叠 + Blog 文本 + 搜索框 + Add/Alert 图标 + 头像/登录。
 * - Blog 文本：点击回首页
 * - 搜索框：回车跳转 /search?q=；grid 三列布局整页水平居中
 * - Add：写文章（未登录先登录并携带 redirect 回跳）
 * - Alert：消息通知页 /messages（未登录先登录并携带 redirect 回跳）
 * - 头像：已登录点击/悬浮展开下拉（个人信息卡片 头像/昵称/粉丝/关注/获赞 + 我的主页/我的关注/
 *   我的收藏/退出 菜单），下拉「我的主页」直达 /home；点击外部收起；未登录展示「登录」按钮；
 *   「退出」清理登录态后整页刷新回首页
 * - 主题开关：明暗一键切换（frontend-ui-refine，浅色显月亮/深色显太阳，hover 提示切向主题）
 */
import { computed, h, onBeforeUnmount, onMounted, ref, watch } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { NAvatar } from 'naive-ui'
import { useUserStore } from '@/store/user'
import { messageApi } from '@sca/api'
import { getToken } from '@sca/utils'
import { Add, MoonOutline, Notifications, Search, SunnyOutline } from '@/components/icons'
import { ROUTE } from '@/constants/routes'
import { isDark, toggleTheme } from '@/hooks/useTheme'

const route = useRoute()
const router = useRouter()
const userStore = useUserStore()

/** 是否已登录（token 非空即视为登录态，响应式） */
const isLoggedIn = computed(() => userStore.token !== '')

/** 站内消息未读数（顶栏红点） */
const msgUnread = ref(0)

/** 刷新顶栏未读红点（登录后拉取；路由变化时刷新，保证已读操作后红点联动） */
async function refreshBadges() {
  if (!isLoggedIn.value) {
    msgUnread.value = 0
    return
  }
  try {
    msgUnread.value = await messageApi.getUnreadCount()
  } catch {
    // 忽略（未登录/网络异常保持现状）
  }
}

onMounted(() => {
  refreshBadges()
  // 已登录则预拉取完整资料（含粉丝/关注/获赞统计），供头像下拉卡片展示
  if (isLoggedIn.value) {
    userStore.fetchProfile().catch(() => {
      // 静默合法：仅用于重置 loading，统计展示失败 0 兜底，不影响顶栏主体功能
    })
  }
})
watch(() => route.path, refreshBadges)

// ============ 未读数 SSE 实时订阅（B-P2-11，EventSource 单向推送，顶栏红点免切路由实时更新） ============
/** 最大重连次数：连续失败达到上限后停止重连（对齐 useWebSocket 的 MAX_RETRY_ATTEMPTS 模式） */
const MAX_RETRY_ATTEMPTS = 8
/** 首重连基础延迟（毫秒），指数退避 1s→2s→4s→8s 封顶 */
const BASE_RETRY_MS = 1000
/** 重连退避封顶（毫秒），对齐 useWebSocket 的 8000 封顶 */
const MAX_BACKOFF_MS = 8000
/** 未读数 SSE 事件名（与后端 NotificationSseRegistry 推送事件名对齐） */
const SSE_UNREAD_EVENT = 'notification:unread-count'
/** 当前 EventSource 连接（同一时刻最多一个，重复连接前先关闭旧连接） */
let eventSource: EventSource | null = null
/** 重连定时器（登出/卸载时清理，防内存泄漏） */
let reconnectTimer: ReturnType<typeof setTimeout> | null = null
/** 连续重连次数（连接成功后清零；达到上限停止重连） */
let retryAttempts = 0
/** 手动关闭标记：登出/卸载后不再重连 */
let sseManualClosed = false

/** 登录后建立 SSE 订阅（先清理旧连接与定时器，重置重连计数） */
function startSse() {
  stopSse()
  sseManualClosed = false
  retryAttempts = 0
  connectSse()
}

/**
 * 建立 EventSource 连接。
 * @note EventSource 无法自定义请求头，Token 走 query 参数；网关 token-name=Authorization
 * （含 Bearer 前缀，与 Monitor.vue 的 token 取源一致），故参数名为 Authorization 而非 token——
 * 实测网关对 ?token= 返回 401，对 ?Authorization=Bearer {token} 鉴权通过。
 */
function connectSse() {
  if (sseManualClosed) {
    return
  }
  if (reconnectTimer) {
    clearTimeout(reconnectTimer)
    reconnectTimer = null
  }
  const rawToken = userStore.token || getToken()
  if (!rawToken) {
    return
  }
  // baseUrl 与 Monitor.vue 同源方案：window.location（dev 由 vite 代理 /api 到网关，生产同域 nginx）
  const baseUrl = `${window.location.protocol}//${window.location.host}`
  eventSource = new EventSource(
    `${baseUrl}/api/blog/notifications/stream?Authorization=${encodeURIComponent(rawToken)}`
  )
  eventSource.onopen = () => {
    // 连接成功：重连计数清零（对齐 useWebSocket onopen 行为）
    retryAttempts = 0
  }
  eventSource.onmessage = (event) => {
    // 仅处理未读数事件（后端心跳 comment 事件为默认 'message' 类型，直接忽略）
    if (event.type !== SSE_UNREAD_EVENT) {
      return
    }
    try {
      // 后端 data 为数字（JSON 数值），解析后与权威未读数对齐，不做本地 +1 猜测
      const payload = JSON.parse(event.data) as unknown
      msgUnread.value = Number(payload)
    } catch (err) {
      // 静默合法：非 JSON 异常载荷忽略，保持当前红点
    }
  }
  eventSource.onerror = () => {
    // 断开：关闭旧连接并按指数退避重连（1s→2s→4s→8s 封顶，连续 8 次失败停止）
    eventSource?.close()
    eventSource = null
    scheduleSseReconnect()
  }
}

/** 指数退避重连：复用 useWebSocket 的退避模式（EventSource 与 WebSocket API 不同，独立实现） */
function scheduleSseReconnect() {
  if (sseManualClosed) {
    return
  }
  if (retryAttempts >= MAX_RETRY_ATTEMPTS) {
    // 达到上限：停止重连（不再发起新连接，路由切换 refreshBadges 仍兜底刷新红点）
    sseManualClosed = true
    return
  }
  retryAttempts += 1
  const backoff = Math.min(BASE_RETRY_MS * 2 ** (retryAttempts - 1), MAX_BACKOFF_MS)
  reconnectTimer = setTimeout(connectSse, backoff)
}

/** 关闭 SSE 连接并清理定时器（登录失效/组件卸载时调用，防内存泄漏） */
function stopSse() {
  sseManualClosed = true
  if (reconnectTimer) {
    clearTimeout(reconnectTimer)
    reconnectTimer = null
  }
  eventSource?.close()
  eventSource = null
}

// 登录态变化：登录后建立 SSE 订阅，登出后关闭（覆盖 handleLogout 场景，无需重复处理）；
// immediate 保证已登录刷新页面/首屏挂载时也建立连接
watch(isLoggedIn, (loggedIn) => {
  if (loggedIn) {
    startSse()
  } else {
    stopSse()
  }
})

/** 卸载时关闭连接并清理定时器（项目强制：组件卸载必须清理长连接，防内存泄漏） */
onBeforeUnmount(stopSse)

/** 搜索关键字（回车触发搜索） */
const keyword = ref('')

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
    router.push({ path: '/login', query: { redirect: '/home/write' } })
    return
  }
  router.push('/home/write')
}

/** 消息通知页：未登录引导登录 */
function goMessages() {
  if (!isLoggedIn.value) {
    router.push({ path: '/login', query: { redirect: '/messages' } })
    return
  }
  router.push('/messages')
}

/** 当前用户完整资料（含粉丝/关注/获赞统计，来自 /api/blog/users/me/mine） */
const profile = computed(() => userStore.profile)

/** 头像地址（优先取完整资料头像，退化为登录态头像） */
const avatarSrc = computed(() => profile.value?.avatar ?? userStore.userInfo?.avatar)

/** 显示昵称（完整资料 → 登录态昵称 → 账号） */
const nicknameText = computed(
  () => profile.value?.nickname ?? userStore.userInfo?.nickname ?? userStore.userInfo?.username ?? ''
)

/** 统计列渲染（缺失以 0 兜底） */
function statCell(label: string, value: number | undefined) {
  return h('div', { class: 'flex-1' }, [
    h('div', { class: 'section-title' }, String(value ?? 0)),
    h('div', { class: 'text-xs text-text3' }, label)
  ])
}

/**
 * 头像下拉菜单：首项为「个人信息卡片」（render 自定义，不触发 select），
 * 分隔线后为快捷菜单项（key 供 handleDropdown 分发）。
 * @note naive-ui 2.44 的 Dropdown 无 #header 插槽，故用 type: 'render' 首个 option 承载信息卡片。
 */
const dropdownOptions = computed(() => [
  {
    key: 'info',
    type: 'render',
    render: () =>
      h('div', { class: 'w-60' }, [
        h('div', { class: 'flex items-center gap-3' }, [
          h(NAvatar, { round: true, size: 'large', src: avatarSrc.value }, {
            default: () => (nicknameText.value.charAt(0) || 'U')
          }),
          h('div', { class: 'min-w-0' }, [
            h('div', { class: 'text-body font-medium text-text1 truncate' }, nicknameText.value)
          ])
        ]),
        h('div', { class: 'flex items-center justify-between mt-3 text-center' }, [
          statCell('粉丝', profile.value?.followerCount),
          statCell('关注', profile.value?.followCount),
          statCell('获赞', profile.value?.likeCount)
        ])
      ])
  },
  { type: 'divider', key: 'd1' },
  { label: '我的主页', key: 'profile' },
  { label: '我的关注', key: 'follows' },
  { label: '我的收藏', key: 'favorites' },
  { type: 'divider', key: 'd2' },
  { label: '退出', key: 'logout' }
])

/** 处理头像下拉菜单选择：按 key 跳转对应页面或登出 */
function handleDropdown(key: string) {
  if (key === 'profile') {
    router.push(ROUTE.PROFILE)
  } else if (key === 'follows') {
    router.push(ROUTE.FOLLOWS)
  } else if (key === 'favorites') {
    router.push(ROUTE.FAVORITES)
  } else if (key === 'logout') {
    handleLogout()
  }
}

/** 登出：清理登录态并返回博客首页（SPA 跳转保留 Pinia/滚动状态） */
async function handleLogout() {
  await userStore.logout()
  router.push('/')
  // 滚动归零：SPA 路由切换不自动重置滚动位置，手动回顶避免新页面停留在旧滚动位置
  window.scrollTo(0, 0)
}
</script>

<style scoped>
.nav-icon-btn:hover :deep(.n-button__icon) {
  color: var(--color-brand-pressed);
}

.nav-actions .n-button--quaternary:hover {
  background: var(--color-brand-bg);
}

.search-input:hover :deep(.n-input__border) {
  border-color: var(--color-brand-hover);
}
</style>