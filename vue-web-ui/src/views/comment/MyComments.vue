<script setup lang="ts">
/**
 * 我的评论页（个人主页·内容管理）：分页展示当前用户发表/回复的评论（创建即对外可见，无审核状态）。
 */
import { onMounted, ref } from 'vue'
import { useRouter } from 'vue-router'
import { commentApi } from '@sca/api'
import type { CommentMyVO } from '@sca/types'

const router = useRouter()
/** 我的评论列表 */
const comments = ref<CommentMyVO[]>([])
/** 总数（分页用） */
const total = ref(0)
/** 加载中标识 */
const loading = ref(false)
/** 当前页码 */
const page = ref(1)
/** 每页条数 */
const size = 10

/** 分页加载我的评论 */
async function load() {
  loading.value = true
  try {
    const data = await commentApi.myComments(page.value, size)
    comments.value = data.records
    total.value = data.total
  } finally {
    loading.value = false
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
          class="card-hover cursor-pointer"
          :bordered="true"
          :content-style="{ padding: '16px' }"
          @click="goArticle(comment.articleId)"
        >
          <div class="mb-1">
            <n-text depth="3" class="text-xs">评论于「{{ comment.articleTitle }}」</n-text>
          </div>
          <n-text class="text-body text-gray-700 block">{{ comment.content }}</n-text>
          <n-text depth="3" class="text-xs mt-2 block">
            {{ (comment.createdAt ?? '').replace('T', ' ').slice(0, 16) }} · 赞 {{ comment.likeCount }}
          </n-text>
        </n-card>
      </div>
      <n-empty v-else description="还没有发表过评论" class="blank-page" />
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