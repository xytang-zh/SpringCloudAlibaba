<script setup lang="ts">
/**
 * 作者主页（独立布局：顶栏 + 内容主体，无左侧菜单）。
 * - 作者信息卡：头像/昵称/@用户名/简介/关注数/粉丝数/文章数 + 关注按钮
 * - 公开文章列表：该作者已发布文章卡片流（无限滚动）
 * - 关注按钮：已登录可关注/取消（幂等）；未登录点击引导登录
 */
import { computed, onMounted, ref } from 'vue'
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

/** 作者 ID（来自路由参数） */
const authorId = route.params.id as string

/** 作者公开信息（后端公开用户接口未就绪时降级为 null 占位） */
const author = ref<UserVO | null>(null)
/** 关注状态（后端未返回 followed 字段，本地维护，刷新后重置为未关注） */
const followed = ref(false)
/** 是否已登录 */
const isLoggedIn = computed(() => userStore.token !== '')

/** 该作者的公开文章卡片流（无限滚动） */
const { list, loading, hasMore } = useInfiniteScroll<ArticleVO>(
  (page, size) => articleApi.pageArticles({ page, size, sort: 'time', authorIds: authorId })
)

onMounted(async () => {
  try {
    // skipErrorHandler：游客场景用户详情接口 401 时跳过拦拦截器跳登录，
    // 交由下方 catch 静默降级为 null 占位，不阻塞公开文章列表展示
    author.value = await userApi.getUser(authorId, { skipErrorHandler: true })
  } catch {
    // 后端公开用户接口未就绪或游客无权限时静默降级，不阻塞文章列表展示
  }
})

/** 关注/取消关注：未登录引导登录，已登录 toggleFollow 并更新按钮状态 */
async function onToggleFollow() {
  if (!isLoggedIn.value) {
    router.push({ path: '/login', query: { redirect: route.fullPath } })
    return
  }
  const result = await userApi.toggleFollow(authorId)
  followed.value = result
  message.success(result ? '已关注' : '已取消关注')
}
</script>

<template>
  <div class="max-w-5xl mx-auto px-4 py-6 space-y-6">
    <!-- 作者信息卡 -->
    <template v-if="author">
      <div class="bg-white rounded-lg border border-border shadow-card p-6">
        <div class="flex items-center gap-5">
          <n-avatar round :size="72" :src="author.avatar">
            {{ (author.nickname ?? author.username).charAt(0) }}
          </n-avatar>
          <div class="flex-1 min-w-0">
            <h1 class="text-2xl font-bold text-gray-900">
              {{ author.nickname ?? author.username }}
            </h1>
            <n-text depth="3" class="text-sm block mt-1">@{{ author.username }}</n-text>
            <n-text v-if="author.bio" depth="2" class="text-sm block mt-2">{{ author.bio }}</n-text>
          </div>
          <n-button
            :type="followed ? 'default' : 'primary'"
            :ghost="followed"
            @click="onToggleFollow"
          >
            {{ followed ? '已关注' : '关注' }}
          </n-button>
        </div>
        <div class="flex gap-8 mt-6 pt-6 border-t border-gray-100">
          <div>
            <n-text class="text-lg font-bold text-gray-800 block">{{ author.followCount ?? 0 }}</n-text>
            <n-text depth="3" class="text-xs">关注</n-text>
          </div>
          <div>
            <n-text class="text-lg font-bold text-gray-800 block">{{ author.followerCount ?? 0 }}</n-text>
            <n-text depth="3" class="text-xs">粉丝</n-text>
          </div>
          <div>
            <n-text class="text-lg font-bold text-gray-800 block">{{ list.length }}</n-text>
            <n-text depth="3" class="text-xs">已加载文章</n-text>
          </div>
        </div>
      </div>
    </template>

    <!-- 文章列表 -->
    <div>
      <h2 class="page-title mb-4">文章</h2>
      <div v-if="list.length" class="space-y-4">
        <ArticleCard v-for="article in list" :key="article.id" :article="article" />
      </div>
      <n-empty v-else-if="!loading" description="该作者还没有发布文章" class="py-16" />
      <div v-if="list.length" class="py-6 text-center text-sm text-gray-400">
        <template v-if="loading">加载中...</template>
        <template v-else-if="!hasMore">— 没有更多内容了 —</template>
      </div>
    </div>
  </div>
</template>