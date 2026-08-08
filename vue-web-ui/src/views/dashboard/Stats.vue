<script setup lang="ts">
/**
 * 数据统计页（管理员）：用户数/当前在线数/新增文章数（可按时间范围），默认当天。
 * - getStatsSummary 为接口约定先行（后端实现后生效），未实现时数据为 0 占位
 * - 保留现有文章统计卡片（articleStats）
 */
import { onMounted, ref } from 'vue'
import { articleApi, userApi } from '@sca/api'

type Range = 'today' | '7d' | '30d'
/** 当前时间范围：today=当天 7d=近7天 30d=近30天 */
const range = ref<Range>('today')

/** 用户维度统计（约定接口，未实现时占位） */
const summary = ref<{ userCount: number; onlineCount: number; newArticleCount: number }>({
  userCount: 0,
  onlineCount: 0,
  newArticleCount: 0
})

/** 文章统计（现有接口） */
interface ArticleStats {
  totalArticles: number
  publishedArticles: number
  pendingArticles: number
  draftArticles: number
  totalLikes: number
  totalFavorites: number
}
const stats = ref<ArticleStats | null>(null)

/** 时间范围选项 */
const rangeOptions = [
  { value: 'today' as Range, label: '今天' },
  { value: '7d' as Range, label: '近 7 天' },
  { value: '30d' as Range, label: '近 30 天' }
]

/** 用户统计卡片配置 */
const summaryCards = [
  { key: 'userCount', label: '用户总数', color: 'text-indigo-600' },
  { key: 'onlineCount', label: '当前在线', color: 'text-green-600' },
  { key: 'newArticleCount', label: '新增文章', color: 'text-amber-600' }
] as const

/** 文章统计卡片配置 */
const articleCards = [
  { key: 'totalArticles', label: '文章总数', color: 'text-indigo-600' },
  { key: 'publishedArticles', label: '已发布', color: 'text-green-600' },
  { key: 'pendingArticles', label: '待审核', color: 'text-amber-600' },
  { key: 'draftArticles', label: '草稿', color: 'text-gray-600' },
  { key: 'totalLikes', label: '总点赞', color: 'text-rose-600' },
  { key: 'totalFavorites', label: '总收藏', color: 'text-sky-600' }
] as const

/** 时间范围切换：重新拉取用户统计 */
async function loadSummary() {
  try {
    summary.value = await userApi.getStatsSummary(range.value)
  } catch {
    // 约定接口未实现时保持占位 0，不阻断页面
  }
}

onMounted(async () => {
  loadSummary()
  try {
    stats.value = await articleApi.articleStats()
  } catch {
    stats.value = null
  }
})
</script>

<template>
  <div class="max-w-4xl mx-auto">
    <div class="flex items-center justify-between mb-4">
      <h2 class="text-xl font-semibold text-gray-800">数据统计</h2>
      <n-radio-group :value="range" @update:value="loadSummary">
        <n-radio-button v-for="opt in rangeOptions" :key="opt.value" :value="opt.value">
          {{ opt.label }}
        </n-radio-button>
      </n-radio-group>
    </div>

    <!-- 用户维度统计 -->
    <div class="grid grid-cols-2 md:grid-cols-3 gap-4 mb-8">
      <div
        v-for="card in summaryCards"
        :key="card.key"
        class="bg-white rounded-xl border border-gray-100 p-5 text-center"
      >
        <n-text class="text-3xl font-bold block mb-1" :class="card.color">
          {{ summary[card.key] }}
        </n-text>
        <n-text depth="3" class="text-sm">{{ card.label }}</n-text>
      </div>
    </div>

    <!-- 文章维度统计 -->
    <h3 class="text-base font-semibold text-gray-700 mb-3">文章统计</h3>
    <div v-if="stats" class="grid grid-cols-2 md:grid-cols-3 gap-4">
      <div
        v-for="card in articleCards"
        :key="card.key"
        class="bg-white rounded-xl border border-gray-100 p-5 text-center"
      >
        <n-text class="text-3xl font-bold block mb-1" :class="card.color">
          {{ stats[card.key] }}
        </n-text>
        <n-text depth="3" class="text-sm">{{ card.label }}</n-text>
      </div>
    </div>
    <n-skeleton v-else text :repeat="6" class="mt-4" />
  </div>
</template>