<script setup lang="ts">
/**
 * 我的订阅页（个人主页·内容管理）：分页展示我订阅的专栏。
 */
import { onMounted, ref } from 'vue'
import { articleApi } from '@sca/api'
import type { ColumnVO } from '@sca/types'

/** 订阅的专栏列表 */
const columns = ref<ColumnVO[]>([])
/** 总数（分页用） */
const total = ref(0)
/** 加载中标识 */
const loading = ref(false)
/** 当前页码 */
const page = ref(1)
/** 每页条数 */
const size = 10

/** 分页加载我订阅的专栏 */
async function load() {
  loading.value = true
  try {
    const data = await articleApi.myColumnSubscriptions(page.value, size)
    columns.value = data.records
    total.value = data.total
  } finally {
    loading.value = false
  }
}

onMounted(load)
</script>

<template>
  <div class="max-w-4xl mx-auto">
    <h2 class="text-xl font-semibold text-gray-800 mb-4">我的订阅</h2>
    <n-spin :show="loading">
      <div v-if="columns.length" class="space-y-3">
        <div
          v-for="column in columns"
          :key="column.id"
          class="bg-white rounded-xl border border-gray-100 p-4 flex items-center justify-between"
        >
          <div class="min-w-0">
            <n-text class="font-medium text-gray-800 block truncate">{{ column.name }}</n-text>
            <n-text v-if="column.description" depth="3" class="text-xs line-clamp-1 block">
              {{ column.description }}
            </n-text>
          </div>
          <n-text depth="3" class="text-xs shrink-0 ml-4">{{ column.articleCount }} 篇文章</n-text>
        </div>
      </div>
      <n-empty v-else description="还没有订阅专栏" class="py-16" />
    </n-spin>
    <div v-if="total > size" class="mt-4 flex justify-center">
      <n-pagination v-model:page="page" :page-size="size" :item-count="total" @update:page="load" />
    </div>
  </div>
</template>