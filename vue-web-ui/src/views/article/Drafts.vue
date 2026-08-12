<script setup lang="ts">
/**
 * 草稿箱（用户中心）：分页展示当前用户的草稿，支持继续编辑与删除。
 */
import { onMounted, ref } from 'vue'
import { useRouter } from 'vue-router'
import { createDiscreteApi } from 'naive-ui'
import { articleApi } from '@sca/api'
import type { ArticleVO } from '@sca/types'

const { message } = createDiscreteApi(['message'])
const router = useRouter()

/** 草稿列表 */
const drafts = ref<ArticleVO[]>([])
/** 总数（分页用） */
const total = ref(0)
/** 加载中标识 */
const loading = ref(false)
/** 当前页码 */
const page = ref(1)
/** 每页条数 */
const size = 10

/** 分页加载我的草稿 */
async function load() {
  loading.value = true
  try {
    const data = await articleApi.myDrafts(page.value, size)
    drafts.value = data.records
    total.value = data.total
  } finally {
    loading.value = false
  }
}

/** 删除草稿（NPopconfirm 确认后回调）：成功后本地过滤该条并同步总数，失败提示且列表不变 */
async function handleDelete(draft: ArticleVO) {
  try {
    await articleApi.deleteArticle(draft.id)
    message.success('草稿已删除')
    // 本地过滤代替整页刷新，避免丢失滚动位置
    drafts.value = drafts.value.filter((item) => item.id !== draft.id)
    total.value -= 1
  } catch (err) {
    // 删除失败：仅提示，列表保持原样
    message.error('删除失败，请稍后重试')
  }
}

/** 跳转编辑器并携带草稿 ID 继续编辑 */
function goEdit(draft: ArticleVO) {
  router.push({ path: '/home/write', query: { id: draft.id } })
}

onMounted(load)
</script>

<template>
  <div class="w-full">
    <div class="flex items-center justify-end mb-4">
      <n-button type="primary" size="small" @click="router.push('/home/write')">写文章</n-button>
    </div>

    <n-spin :show="loading">
      <div v-if="drafts.length" class="space-y-3">
        <n-card
          v-for="draft in drafts"
          :key="draft.id"
          :bordered="true"
          :content-style="{ padding: '16px', display: 'flex', alignItems: 'center', justifyContent: 'space-between' }"
        >
          <div class="min-w-0 cursor-pointer" @click="goEdit(draft)">
            <n-text class="font-medium text-gray-800 block truncate">{{ draft.title }}</n-text>
            <n-text depth="3" class="text-xs">
              更新于 {{ (draft.publishTime ?? '').replace('T', ' ').slice(0, 10) || '未知' }}
            </n-text>
          </div>
          <div class="flex gap-2 shrink-0 ml-4">
            <n-button size="tiny" @click="goEdit(draft)">继续编辑</n-button>
            <!-- 删除二次确认：确认回调内才执行删除（对齐 UserList NPopconfirm 模式） -->
            <n-popconfirm @positive-click="handleDelete(draft)">
              <template #trigger>
                <n-button size="tiny" type="error" quaternary>删除</n-button>
              </template>
              确认删除这篇文章？此操作不可恢复。
            </n-popconfirm>
          </div>
        </n-card>
      </div>
      <n-empty v-else description="暂无草稿" class="blank-page" />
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