<script setup lang="ts">
/**
 * 我的收藏页（用户中心）：分页展示当前用户收藏的文章，复用首页 ArticleCard（视觉与交互一致）。
 */
import { onMounted, ref } from 'vue'
import { articleApi } from '@sca/api'
import ArticleCard from '@/components/ArticleCard.vue'
import type { ArticleVO } from '@sca/types'

/** 收藏文章列表 */
const articles = ref<ArticleVO[]>([])
/** 总数（分页用） */
const total = ref(0)
/** 加载中标识 */
const loading = ref(false)
/** 当前页码 */
const page = ref(1)
/** 每页条数 */
const size = 10

/** 分页加载我收藏的文章 */
async function load() {
  loading.value = true
  try {
    const data = await articleApi.myFavorites(page.value, size)
    articles.value = data.records
    total.value = data.total
  } finally {
    loading.value = false
  }
}

onMounted(load)
</script>

<template>
  <div class="w-full">
    <n-spin :show="loading">
      <!-- 响应式网格：窄屏 1 列 / 中屏 2 列 / 宽屏 3 列，浏览器缩放自动调整 -->
      <div v-if="articles.length" class="grid grid-cols-1 md:grid-cols-2 xl:grid-cols-3 gap-4">
        <ArticleCard v-for="article in articles" :key="article.id" :article="article" />
      </div>
      <n-empty v-else description="还没有收藏文章" class="blank-page" />
    </n-spin>
    <div v-if="total > size" class="mt-4 flex justify-center">
      <n-pagination
        v-model:page="page"
        :page-size="size"
        :item-count="total"
        @update:page="(p: number) => { if (p >= 1) page = p; load() }"
      />
    </div>
  </div>
</template>