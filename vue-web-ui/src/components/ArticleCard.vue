<script setup lang="ts">
/**
 * CSDN 风格文章卡片：一行一个，分区点击。
 * - 作者区（头像/昵称）：跳转作者主页（@click.stop）
 * - 标题/内容区：新标签页打开文章详情
 * - 点赞/收藏按钮：直接调接口乐观更新，未登录引导登录（@click.stop）
 * - 阅读/时间/评论数：仅展示
 */
import { computed, ref, watch } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { articleApi } from '@sca/api'
import { useUserStore } from '@/store/user'
import type { ArticleVO } from '@sca/types'
import { EyeOutline, ThumbsUpOutline, StarOutline, ChatbubbleOutline, TimeOutline } from '@/components/icons'

const route = useRoute()
const router = useRouter()
const userStore = useUserStore()

const props = withDefaults(
  defineProps<{
    /** 文章数据 */
    article: ArticleVO
    /** 作者昵称（后端列表接口暂未返回时缺省，用 ID 占位） */
    authorName?: string
    /** 作者头像 URL（缺省显示首字母） */
    authorAvatar?: string
    /** 最近浏览时间（浏览历史页传入，互动区展示「浏览于 xx」；首页等不传） */
    browseTime?: string
  }>(),
  {}
)

/** 底部操作栏插槽（我的文章页传入状态标签/编辑/删除；默认不渲染） */
defineSlots<{ actions?: () => unknown }>()

/** 点赞数本地显示（乐观更新） */
const likeCount = ref(props.article.likes)
/** 收藏数本地显示（乐观更新） */
const favoriteCount = ref(props.article.favorites)
/** CAS 锁：点赞进行中（防快速连点并发） */
const isLiking = ref(false)
/** CAS 锁：收藏进行中（防快速连点并发） */
const isFavoriting = ref(false)

/** article 变化（如分页复用）时同步本地计数 */
watch(
  () => props.article,
  (v) => {
    likeCount.value = v.likes
    favoriteCount.value = v.favorites
  }
)

/** 作者展示昵称：优先作者名，缺省用「用户 + ID 后 6 位」占位 */
const authorLabel = props.authorName ?? `用户${props.article.authorId.slice(-6)}`

/** 登录守卫：未登录携带 redirect 跳登录页 */
function requireLogin(): boolean {
  if (userStore.token) {
    return true
  }
  router.push({ path: '/login', query: { redirect: route.fullPath } })
  return false
}

/** 点击标题/内容区：新标签页打开详情 */
function goDetail() {
  window.open(`/articles/${props.article.id}`, '_blank')
}

/** 点击作者区：进入作者主页 */
function goAuthor() {
  router.push(`/users/${props.article.authorId}`)
}

/** 点赞/取消：CAS 锁防并发 + 乐观更新旧值缓存 + 失败回滚不负数 + 响应驱动 */
async function onLike() {
  if (!requireLogin()) {
    return
  }
  if (isLiking.value) {
    return
  }
  isLiking.value = true
  const old = likeCount.value
  likeCount.value = old + 1
  try {
    const result = await articleApi.toggleLike(props.article.id)
    if (typeof result === 'object' && result !== null && typeof (result as any).likeCount !== undefined) {
      likeCount.value = Math.max((result as any).likeCount as number, 0)
    } else {
      const liked = Boolean(result)
      likeCount.value = Math.max(old + (liked ? 1 : -1), 0)
    }
  } catch {
    likeCount.value = Math.max(old, 0)
  } finally {
    isLiking.value = false
  }
}

/** 收藏/取消收藏：CAS 锁防并发 + 乐观更新旧值缓存 + 失败回滚不负数 + 响应驱动 */
async function onFavorite() {
  if (!requireLogin()) {
    return
  }
  if (isFavoriting.value) {
    return
  }
  isFavoriting.value = true
  const old = favoriteCount.value
  favoriteCount.value = old + 1
  try {
    const result = await articleApi.toggleFavorite(props.article.id)
    if (typeof result === 'object' && result !== null && typeof (result as any).favoriteCount !== undefined) {
      favoriteCount.value = Math.max((result as any).favoriteCount as number, 0)
    } else {
      const favorited = Boolean(result)
      favoriteCount.value = Math.max(old + (favorited ? 1 : -1), 0)
    }
  } catch {
    favoriteCount.value = Math.max(old, 0)
  } finally {
    isFavoriting.value = false
  }
}

/** 时间格式化：ISO 时间裁剪为 "YYYY-MM-DD" */
function formatTime(value?: string): string {
  if (!value) {
    return ''
  }
  return value.replace('T', ' ').slice(0, 10)
}

/** 最近浏览时间展示文本（YYYY-MM-DD HH:mm），为空返回空串 */
const browseTimeText = computed(() => {
  if (!props.browseTime) {
    return ''
  }
  const date = new Date(props.browseTime)
  const pad = (n: number) => String(n).padStart(2, '0')
  return `${date.getFullYear()}-${pad(date.getMonth() + 1)}-${pad(date.getDate())} ${pad(date.getHours())}:${pad(date.getMinutes())}`
})
</script>

<template>
  <n-card
    class="card-hover flex flex-col"
    :bordered="true"
    :content-style="{ padding: '0', display: 'flex', flexDirection: 'column', flex: '1' }"
  >
    <!-- 作者区：点击进入作者主页 -->
    <div class="flex items-center gap-2 px-5 pt-4">
      <!-- !p-0 保留：头像按钮须覆盖 Naive UI 默认 padding，否则头像与卡片左缘产生偏移 -->
      <n-button text class="!p-0" @click.stop="goAuthor">
        <n-avatar round size="small" :src="authorAvatar">
          {{ authorLabel.charAt(0) }}
        </n-avatar>
      </n-button>
      <n-button text size="small" class="text-text2 hover:text-brand-pressed" @click.stop="goAuthor">
        {{ authorLabel }}
      </n-button>
    </div>

    <!-- 标题 + 内容区：点击新标签页打开详情；flex-1 撑满可变空间，保证同列卡片底部对齐 -->
    <div class="px-5 py-3 cursor-pointer flex-1" @click="goDetail">
      <h3
        class="text-body-lg font-bold text-text1 hover:text-brand-pressed transition-colors line-clamp-1"
        :title="article.title"
      >
        {{ article.title }}
      </h3>
      <n-text v-if="article.excerpt" depth="2" class="text-body line-clamp-1 block mt-1">
        {{ article.excerpt }}
      </n-text>
    </div>

    <!-- 互动区：阅读/时间/评论展示，点赞/收藏可直接操作 -->
    <div class="flex flex-wrap items-center gap-x-5 gap-y-1 text-xs text-text3 px-5 pb-4 pt-1">
      <div class="flex items-center gap-1">
        <n-icon :component="TimeOutline" />
        <n-text depth="3">{{ formatTime(article.publishTime) }}</n-text>
      </div>
      <!-- 最近浏览时间（仅浏览历史页传入时展示） -->
      <div v-if="browseTimeText" class="flex items-center gap-1">
        <n-text depth="3">浏览于 {{ browseTimeText }}</n-text>
      </div>
      <div class="flex items-center gap-1">
        <n-icon :component="EyeOutline" />
        <n-text depth="3">{{ article.views }}</n-text>
      </div>
      <n-button text size="tiny" class="!m-0" :disabled="isLiking" @click.stop="onLike">
        <template #icon><n-icon :component="ThumbsUpOutline" /></template>
        <span>{{ likeCount }}</span>
      </n-button>
      <n-button text size="tiny" class="!m-0" :disabled="isFavoriting" @click.stop="onFavorite">
        <template #icon><n-icon :component="StarOutline" /></template>
        <span>{{ favoriteCount }}</span>
      </n-button>
      <div class="flex items-center gap-1">
        <n-icon :component="ChatbubbleOutline" />
        <n-text depth="3">{{ article.comments }}</n-text>
      </div>
    </div>

    <!-- 底部操作栏插槽（我的文章页传入状态标签/编辑/删除，默认不渲染） -->
    <slot name="actions" />
  </n-card>
</template>