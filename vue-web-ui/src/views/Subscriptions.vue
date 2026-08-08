<script setup lang="ts">
/**
 * 订阅页（公开菜单）：Tab 切换「订阅专栏 / 专栏文章」。
 * - 订阅专栏：我订阅的专栏卡片流（ColumnCard，无限滚动）
 * - 专栏文章：依赖后端按专栏过滤文章的接口（columnId），后端补齐前展示占位说明
 * - 未登录：空态 + 登录引导
 */
import { computed, ref } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { articleApi } from '@sca/api'
import { useUserStore } from '@/store/user'
import { useInfiniteScroll } from '@/hooks/useInfiniteScroll'
import ColumnCard from '@/components/ColumnCard.vue'
import type { ColumnVO, PageResult } from '@sca/types'

const route = useRoute()
const router = useRouter()
const userStore = useUserStore()

type Tab = 'columns' | 'articles'
/** 当前 Tab：columns=订阅专栏 articles=专栏文章 */
const tab = ref<Tab>('columns')

/** 是否已登录 */
const isLoggedIn = computed(() => userStore.token !== '')

/** 未登录时的空分页（避免触发 401 跳登录页） */
const EMPTY_PAGE: PageResult<ColumnVO> = {
  records: [],
  total: 0,
  page: 1,
  size: 10,
  pages: 0,
  hasPrevious: false,
  hasNext: false
}

/** 订阅专栏卡片流：未登录返回空页，登录后拉取我订阅的专栏 */
const { list, loading, hasMore } = useInfiniteScroll<ColumnVO>(
  (page, size) => {
    if (!isLoggedIn.value) {
      return Promise.resolve(EMPTY_PAGE)
    }
    return articleApi.myColumnSubscriptions(page, size)
  }
)

/** 跳转登录页（携带 redirect 回跳） */
function goLogin() {
  router.push({ path: '/login', query: { redirect: route.fullPath } })
}

/** 点击专栏卡片：无专栏文章列表页，暂不跳转（后端补齐后进入专栏文章列表） */
function onSelectColumn() {
  /* 预留：后端提供按专栏查文章接口后，跳转专栏文章列表 */
}
</script>

<template>
  <div class="max-w-5xl mx-auto px-4 py-6">
    <!-- Tab 栏 -->
    <n-tabs v-model:value="tab" type="line" class="mb-6">
      <n-tab-pane name="columns" tab="订阅专栏" />
      <n-tab-pane name="articles" tab="专栏文章" />
    </n-tabs>

    <!-- 未登录：空态 + 登录引导 -->
    <div v-if="!isLoggedIn" class="py-16 text-center">
      <n-empty description="登录后查看你订阅的专栏" class="mb-4">
        <template #extra>
          <n-button type="primary" @click="goLogin">立即登录</n-button>
        </template>
      </n-empty>
    </div>

    <!-- 订阅专栏：专栏卡片流 -->
    <template v-else-if="tab === 'columns'">
      <div v-if="list.length" class="grid grid-cols-1 md:grid-cols-2 gap-4">
        <ColumnCard
          v-for="column in list"
          :key="column.id"
          :column="column"
          @select="onSelectColumn"
        />
      </div>
      <n-empty v-else-if="!loading" description="还没有订阅专栏" class="py-16" />
      <div v-if="list.length" class="py-6 text-center text-sm text-gray-400">
        <template v-if="loading">加载中...</template>
        <template v-else-if="!hasMore">— 没有更多内容了 —</template>
      </div>
    </template>

    <!-- 专栏文章：后端接口补齐前占位说明 -->
    <template v-else>
      <n-empty
        description="该功能依赖「按专栏过滤文章」后端接口，待后端补充后开放"
        class="py-16"
      />
    </template>
  </div>
</template>