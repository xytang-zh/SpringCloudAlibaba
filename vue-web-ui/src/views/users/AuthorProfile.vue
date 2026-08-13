<script setup lang="ts">
/**
 * 作者主页（独立布局：顶栏 + 内容主体，无左侧菜单）。
 * - 作者信息卡：头像/昵称/@用户名/简介/关注数/粉丝数/文章数 + 关注按钮
 * - 公开文章列表：该作者已发布文章卡片流（无限滚动）
 * - 关注按钮：已登录可关注/取消（幂等）；未登录点击引导登录
 */
import { computed, ref, watch, onActivated } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { createDiscreteApi } from 'naive-ui'
import { articleApi, userApi } from '@sca/api'
import { useUserStore } from '@/store/user'
import { useInfiniteScroll } from '@/hooks/useInfiniteScroll'
import ArticleCard from '@/components/ArticleCard.vue'
import type { ArticleVO, UserVO } from '@sca/types'

const { message } = createDiscreteApi(['message'])
const route = useRoute()
const router = useRouter()
const userStore = useUserStore()

/** 作者公开信息（后端公开用户接口未就绪时降级为 null 占位） */
const author = ref<UserVO | null>(null)
/** 作者信息卡加载态（独立于文章列表 loading） */
const loadingAuthor = ref(false)
/** 关注状态（后端未返回 followed 字段，本地维护，刷新后重置为未关注） */
const followed = ref(false)
/** 是否已登录 */
const isLoggedIn = computed(() => userStore.token !== '')

/** 该作者的公开文章卡片流（无限滚动）。每次拉取动态读取 route.params.id，避免闭包捕获旧 id */
const { list, total, loading, hasMore, reset: resetArticles, loadMore } = useInfiniteScroll<ArticleVO>(
  (page, size) => articleApi.pageArticles({ page, size, sort: 'time', authorIds: String(route.params.id) })
)

/**
 * 加载指定作者的公开信息，包含竞态保护：
 * 若请求发起后 route.params.id 已变化，直接丢弃旧响应避免覆盖新数据。
 */
async function loadAuthor(id: string) {
  const requestId = id
  author.value = null
  loadingAuthor.value = true
  try {
    const result = await userApi.getUser(id, { skipErrorHandler: true })
    if (requestId !== String(route.params.id)) return
    author.value = result
    if (typeof result.isFollowed === 'boolean') {
      followed.value = result.isFollowed
    }
  } catch (_e) {
    console.warn('拉取作者信息失败:', _e)
  } finally {
    if (requestId === String(route.params.id)) {
      loadingAuthor.value = false
    }
  }
}

/** 监听路由 params.id 变化，首帧 immediate 执行，切 id 时重载作者信息与文章列表 */
watch(
  () => route.params.id,
  (newId) => {
    if (!newId) return
    const id = String(newId)
    loadAuthor(id)
    resetArticles()
    loadMore()
  },
  { immediate: true, flush: 'pre' }
)

/** 关注/取消关注：未登录引导登录，已登录 toggleFollow 并更新按钮状态 */
async function onToggleFollow() {
  if (!isLoggedIn.value) {
    router.push({ path: '/login', query: { redirect: route.fullPath } })
    return
  }
  const currentAuthorId = String(route.params.id)
  const result = await userApi.toggleFollow(currentAuthorId)
  followed.value = result
  if (author.value) {
    const before = author.value.followerCount ?? 0
    author.value.followerCount = Math.max(0, before + (result ? 1 : -1))
  }
  message.success(result ? '已关注' : '已取消关注')
}

onActivated(() => {
  if (isLoggedIn.value && author.value) {
    loadAuthor(String(route.params.id))
  }
})
</script>

<template>
  <div class="w-full px-4 py-6 space-y-6">
    <!-- 作者信息卡 -->
    <template v-if="author">
      <n-card :bordered="true">
        <div class="flex items-center gap-5">
          <n-avatar round :size="72" :src="author.avatar">
            {{ (author.nickname ?? author.username).charAt(0) }}
          </n-avatar>
          <div class="flex-1 min-w-0">
            <h1 class="text-h2 font-bold text-text1">
              {{ author.nickname ?? author.username }}
            </h1>
            <n-text depth="3" class="text-body block mt-1">@{{ author.username }}</n-text>
            <n-text v-if="author.bio" depth="2" class="text-body block mt-2">{{ author.bio }}</n-text>
          </div>
          <n-button
            :type="followed ? 'default' : 'primary'"
            :ghost="followed"
            @click="onToggleFollow"
          >
            {{ followed ? '已关注' : '关注' }}
          </n-button>
        </div>
        <div class="flex gap-8 mt-6 pt-6 border-t border-neutral-light">
          <div>
            <n-text class="text-body-lg font-bold text-text1 block">{{ author.followCount ?? 0 }}</n-text>
            <n-text depth="3" class="text-xs">关注</n-text>
          </div>
          <div>
            <n-text class="text-body-lg font-bold text-text1 block">{{ author.followerCount ?? 0 }}</n-text>
            <n-text depth="3" class="text-xs">粉丝</n-text>
          </div>
          <div>
            <n-text class="text-body-lg font-bold text-text1 block">{{ total }}</n-text>
            <n-text depth="3" class="text-xs">文章</n-text>
          </div>
        </div>
      </n-card>
    </template>
    <n-card v-else-if="loadingAuthor" :bordered="true">
      <div class="flex items-center gap-5">
        <div class="w-[72px] h-[72px] rounded-full bg-neutral-border-light animate-pulse" />
        <div class="flex-1 min-w-0 space-y-2">
          <n-skeleton text :repeat="1" class="w-1/3" />
          <n-skeleton text :repeat="1" class="w-1/4" />
          <n-skeleton text :repeat="1" class="w-2/3" />
        </div>
        <n-skeleton text :repeat="1" class="w-20" />
      </div>
      <div class="flex gap-8 mt-6 pt-6 border-t border-neutral-light">
        <div>
          <n-skeleton text :repeat="2" class="w-16" />
        </div>
        <div>
          <n-skeleton text :repeat="2" class="w-16" />
        </div>
        <div>
          <n-skeleton text :repeat="2" class="w-16" />
        </div>
      </div>
    </n-card>

    <!-- 文章列表 -->
    <div>
      <h2 class="page-title mb-4">文章</h2>
      <div v-if="list.length" class="space-y-4">
        <ArticleCard v-for="article in list" :key="article.id" :article="article" />
      </div>
      <n-empty v-else-if="!loading" description="该作者还没有发布文章" class="blank-page" />
      <div v-if="list.length" class="py-6 text-center text-body text-text3">
        <template v-if="loading">加载中...</template>
        <template v-else-if="!hasMore">— 没有更多内容了 —</template>
      </div>
    </div>
  </div>
</template>