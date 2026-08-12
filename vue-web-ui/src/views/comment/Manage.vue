<script setup lang="ts">
/**
 * 评论管理页（管理员）：全量展示评论（含一级/二级），支持直接删除不当评论。
 * 评论创建即对外可见（无审核环节），故本页不提供通过/驳回，只提供删除处置。
 */
import { onMounted, ref } from 'vue'
import { useRouter } from 'vue-router'
import { createDiscreteApi } from 'naive-ui'
import { commentApi } from '@sca/api'
import type { CommentVO } from '@sca/types'

const router = useRouter()
const { message, dialog } = createDiscreteApi(['message', 'dialog'])
/** 评论列表 */
const comments = ref<CommentVO[]>([])
/** 总数（分页用） */
const total = ref(0)
/** 加载中标识 */
const loading = ref(false)
/** 删除中评论 ID */
const deleting = ref('')
/** 当前页码 */
const page = ref(1)
/** 每页条数 */
const size = 10

/** 时间格式化：ISO 时间裁剪为 "YYYY-MM-DD HH:mm" */
function formatTime(value?: string): string {
  return value ? value.replace('T', ' ').slice(0, 16) : ''
}

/** 分页加载全部评论 */
async function load() {
  loading.value = true
  try {
    const data = await commentApi.manageComments(page.value, size)
    comments.value = data.records
    total.value = data.total
  } finally {
    loading.value = false
  }
}

/** 确认删除：级联说明（一级评论删除会连带其回复） */
function confirmDelete(comment: CommentVO) {
  dialog.warning({
    title: '删除评论',
    content: `确定删除「${comment.nickname}」的这条评论吗？若为一级评论，其下全部回复将一并删除。`,
    positiveText: '删除',
    negativeText: '取消',
    onPositiveClick: () => remove(comment)
  })
}

/** 删除评论并刷新列表 */
async function remove(comment: CommentVO) {
  if (deleting.value) {
    return
  }
  deleting.value = comment.id
  try {
    await commentApi.deleteComment(comment.id)
    message.success('评论已删除')
    await load()
  } finally {
    deleting.value = ''
  }
}

/** 跳转评论所属文章 */
function goArticle(articleId: string) {
  router.push(`/articles/${articleId}`)
}

onMounted(load)
</script>

<template>
  <div class="w-full">
    <n-spin :show="loading">
      <div v-if="comments.length" class="space-y-3">
        <n-card
          v-for="comment in comments"
          :key="comment.id"
          :bordered="true"
          :content-style="{ padding: '16px' }"
        >
          <div class="flex items-start justify-between gap-4">
            <div class="min-w-0">
              <n-text depth="3" class="text-xs">
                「{{ comment.nickname }}」评论于
                <!-- !p-0 保留：内联文本按钮须覆盖 Naive UI 默认 padding 才能与 n-text 同行对齐 -->
          <n-button text size="tiny" class="text-indigo-500 !p-0" @click="goArticle(comment.articleId)">
                  #{{ comment.articleId }}
                </n-button>
              </n-text>
              <n-text class="text-body text-gray-700 block mt-1">{{ comment.content }}</n-text>
              <n-text depth="3" class="text-xs mt-2 block">
                {{ formatTime(comment.createdAt) }}
                <template v-if="comment.parentId"> · 回复级</template>
                <template v-else> · 一级评论</template>
              </n-text>
            </div>
            <div class="flex gap-2 shrink-0">
              <n-button
                size="tiny"
                type="error"
                quaternary
                :loading="deleting === comment.id"
                @click="confirmDelete(comment)"
              >
                删除
              </n-button>
            </div>
          </div>
        </n-card>
      </div>
      <n-empty v-else description="暂无评论" class="blank-page" />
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