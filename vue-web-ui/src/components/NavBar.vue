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

      <!-- 中列：搜索框（整页水平居中，max-w-md） -->
      <div class="w-full min-w-0 max-w-md justify-self-center">
        <n-input v-model:value="keyword" placeholder="搜索你感兴趣的内容…" size="small" round clearable class="search-input"
          @keyup.enter="goSearch">
          <template #prefix>
            <n-icon :component="Search" class="text-text3" />
          </template>
        </n-input>
      </div>

      <!-- 右列：图标/头像区（右对齐，图标按钮 hover 统一品牌色） -->
      <div class="flex items-center gap-1 shrink-0 justify-self-end nav-actions">
        <n-button quaternary circle size="small" title="写文章" class="nav-icon-btn" @click="goWrite">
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
          <!-- 已登录：头像悬浮展开下拉（个人信息卡片 + 快捷菜单），点击头像直达个人主页 -->
          <n-dropdown trigger="hover" :options="dropdownOptions" @select="handleDropdown">
            <n-button text title="个人主页" class="ml-1" @click="goProfile">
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
 * - 头像：已登录悬浮展开下拉（个人信息卡片 头像/昵称/粉丝/关注/获赞 + 我的主页/我的关注/
 *   我的收藏/退出 菜单），点击头像直达个人主页 /home（内部重定向 /home/profile）；
 *   未登录展示「登录」按钮；「退出」清理登录态后整页刷新回首页
 */
import { computed, h, onMounted, ref, watch } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { NAvatar } from 'naive-ui'
import { useUserStore } from '@/store/user'
import { messageApi } from '@sca/api'
import { Add, Notifications, Search } from '@/components/icons'
import { ROUTE } from '@/constants/routes'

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

/** 点击头像直达个人主页（内部重定向到 /home/profile） */
function goProfile() {
  router.push(ROUTE.HOME_CENTER)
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