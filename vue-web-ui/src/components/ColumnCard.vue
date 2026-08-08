<script setup lang="ts">
/**
 * 专栏卡片：展示专栏名称、简介、文章数与订阅数。
 * - 点击整卡 emit select，由父组件决定跳转（如进入订阅页「专栏文章」列表）
 */
import type { ColumnVO } from '@sca/types'

defineProps<{
  /** 专栏数据 */
  column: ColumnVO
}>()

const emit = defineEmits<{
  /** 点击专栏卡片 */
  select: [column: ColumnVO]
}>()
</script>

<template>
  <div
    class="bg-white rounded-xl border border-gray-100 shadow-sm hover:shadow-md transition-all cursor-pointer p-5"
    @click="emit('select', column)"
  >
    <h3 class="text-lg font-semibold text-gray-800 line-clamp-1" :title="column.name">
      {{ column.name }}
    </h3>
    <n-text v-if="column.description" depth="2" class="text-sm line-clamp-2 mt-2 block">
      {{ column.description }}
    </n-text>
    <div class="flex items-center gap-4 text-xs text-gray-400 mt-4">
      <span>{{ column.articleCount }} 篇文章</span>
      <span>{{ column.subscribeCount }} 订阅</span>
    </div>
  </div>
</template>