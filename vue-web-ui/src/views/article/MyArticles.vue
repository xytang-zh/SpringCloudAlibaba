<script setup lang="ts">
/**
 * 我的文章页（用户中心）：分页展示当前用户已发布的文章，支持编辑/删除。
 */
import { onMounted, ref } from 'vue'
import { useRouter } from 'vue-router'
import { createDiscreteApi } from 'naive-ui'
import { articleApi } from '@sca/api'
import ArticleCard from '@/components/ArticleCard.vue'
import type { ArticleVO } from '@sca/types'

const { message } = createDiscreteApi(['message'])
const router = useRouter()

/** 我的文章列表 */
const articles = ref<ArticleVO[]>([])
/** 总数（分页用） */
const total = ref(0)
/** 加载中标识 */
const loading = ref(false)
/** 当前页码 */
const page = ref(1)
/** 每页条数 */
const size = 10

/** 分页加载我发布的文章 */
async function load() {
  loading.value = true
  try {
    const data = await articleApi.myArticles(page.value, size)
    articles.value = data.records
    total.value = data.total
  } finally {
    loading.value = false
  }
}

/** 删除文章并刷新列表 */
async function handleDelete(article: ArticleVO) {
  await articleApi.deleteArticle(article.id)
  message.success('已删除')
  load()
}

/** 精选/取消精选（幂等，作者本人或管理员），成功后刷新列表 */
async function toggleFeature(article: ArticleVO) {
  const next = await articleApi.featureArticle(article.id)
  message.success(next ? '已精选' : '已取消精选')
  load()
}

/** 隐藏/取消隐藏（幂等，作者本人或管理员），隐藏后文章退出公开浏览与搜索，成功后刷新列表 */
async function toggleHide(article: ArticleVO) {
  const next = await articleApi.hideArticle(article.id)
  message.success(next ? '已隐藏' : '已取消隐藏')
  load()
}

/** 状态展示 Tag 类型（按字符码映射：草稿中性 / 待审核警告 / 已发布成功 / 已驳回错误） */
function statusType(status?: string): 'default' | 'warning' | 'success' | 'error' {
  const map: Record<string, 'default' | 'warning' | 'success' | 'error'> = {
    DRAFT: 'default',
    PENDING: 'warning',
    PUBLISHED: 'success',
    REJECTED: 'error'
  }
  return status ? (map[status] ?? 'success') : 'success'
}

/** 跳转编辑器并携带文章 ID 编辑 */
function goEdit(article: ArticleVO) {
  router.push({ path: '/home/write', query: { id: article.id } })
}

onMounted(load)
</script>

<template>
  <div class="w-full">
    <div class="flex items-center justify-end mb-4">
      <n-button type="primary" size="small" @click="router.push('/home/write')">写文章</n-button>
    </div>

    <n-spin :show="loading">
      <!-- 响应式网格：窄屏 1 列 / 中屏 2 列 / 宽屏 3 列，浏览器缩放自动调整 -->
      <div v-if="articles.length" class="grid grid-cols-1 md:grid-cols-2 xl:grid-cols-3 gap-4">
        <ArticleCard v-for="article in articles" :key="article.id" :article="article">
          <template #actions>
            <!-- 底部操作栏：状态/精选/隐藏标签 + 精选/隐藏/编辑/删除 -->
            <div class="flex items-center justify-between gap-2 px-5 pb-4 pt-3 border-t border-gray-100 mt-1">
              <div class="flex items-center gap-1 overflow-hidden">
                <n-tag :type="statusType(article.status)" size="small" round>{{ article.statusText ?? article.status ?? '已发布' }}</n-tag>
                <n-tag v-if="article.featured" type="success" size="small" round>精选</n-tag>
                <n-tag v-if="article.hidden" type="warning" size="small" round>隐藏</n-tag>
              </div>
              <div class="flex gap-2">
                <n-button size="tiny" @click="toggleFeature(article)">
                  {{ article.featured ? '取消精选' : '精选' }}
                </n-button>
                <n-button size="tiny" @click="toggleHide(article)">
                  {{ article.hidden ? '取消隐藏' : '隐藏' }}
                </n-button>
                <n-button size="tiny" @click="goEdit(article)">编辑</n-button>
                <n-button size="tiny" type="error" quaternary @click="handleDelete(article)">删除</n-button>
              </div>
            </div>
          </template>
        </ArticleCard>
      </div>
      <n-empty v-else description="还没有发布文章" class="py-16" />
    </n-spin>

    <div v-if="total > size" class="mt-4 flex justify-center">
      <n-pagination v-model:page="page" :page-size="size" :item-count="total" @update:page="load" />
    </div>
  </div>
</template>