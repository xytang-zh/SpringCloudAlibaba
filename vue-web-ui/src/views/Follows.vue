<script setup lang="ts">
/**
 * 关注页（公开菜单）：展示所关注作者的最新文章 Feed（无限滚动）。
 * - 先取我关注的用户，再按关注作者 ID 过滤拉取文章
 * - 未登录：空态 + 登录引导
 */
import { computed } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { articleApi, userApi } from '@sca/api'
import { useUserStore } from '@/store/user'
import { useInfiniteScroll } from '@/hooks/useInfiniteScroll'
import ArticleCard from '@/components/ArticleCard.vue'
import type { ArticleVO, PageResult } from '@sca/types'

const route = useRoute()
const router = useRouter()
const userStore = useUserStore()

/** 是否已登录 */
const isLoggedIn = computed(() => userStore.token !== '')

/** 未登录时的空分页 */
const EMPTY_PAGE: PageResult<ArticleVO> = {
  records: [],
  total: 0,
  page: 1,
  size: 10,
  pages: 0,
  hasPrevious: false,
  hasNext: false
}

/** 关注 Feed：未登录返回空页；登录后按关注作者 ID 过滤拉取文章 */
const { list, loading, hasMore } = useInfiniteScroll<ArticleVO>(
  async (page, size) => {
    if (!isLoggedIn.value) {
      return EMPTY_PAGE
    }
    const followingPage = await userApi.following(userStore.userInfo?.id ?? '', 1, 100)
    const authorIds = followingPage.records.map((u) => u.id).join(',')
    return articleApi.pageArticles({ page, size, sort: 'time', authorIds })
  }
)

/** 跳转登录页（携带 redirect 回跳） */
function goLogin() {
  router.push({ path: '/login', query: { redirect: route.fullPath } })
}
</script>

<template>
  <div class="max-w-5xl mx-auto px-4 py-6">
    <h2 class="text-xl font-semibold text-gray-800 mb-6">关注</h2>

    <!-- 未登录：空态 + 登录引导 -->
    <div v-if="!isLoggedIn" class="py-16 text-center">
      <n-empty description="登录后查看你关注的内容" class="mb-4">
        <template #extra>
          <n-button type="primary" @click="goLogin">立即登录</n-button>
        </template>
      </n-empty>
    </div>

    <!-- 关注 Feed 文章卡片流 -->
    <template v-else>
      <div v-if="list.length" class="space-y-4">
        <ArticleCard v-for="article in list" :key="article.id" :article="article" />
      </div>
      <n-empty v-else-if="!loading" description="关注后这里会展示内容" class="py-16" />
      <div v-if="list.length" class="py-6 text-center text-sm text-gray-400">
        <template v-if="loading">加载中...</template>
        <template v-else-if="!hasMore">— 没有更多内容了 —</template>
      </div>
    </template>
  </div>
</template>