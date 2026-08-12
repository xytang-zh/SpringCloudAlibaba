<script setup lang="ts">
/**
 * 文章评论区（知乎风格）：一级评论 + 二级回复嵌套，发表/回复/点赞/删除均需登录。
 * - 评论创建即对外可见（移除审核环节），发表后列表立即刷新展示
 * - 点赞/回复带图标，点赞态黄色高亮；删除入口仅本人或管理员可见
 * - 未登录操作时提示并跳转登录页（携带 redirect 回跳）
 */
import { computed, onMounted, ref } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { createDiscreteApi } from 'naive-ui'
import { ChatbubbleOutline, ThumbsUp, ThumbsUpOutline, TrashOutline } from '@/components/icons'
import { commentApi } from '@sca/api'
import { useUserStore } from '@/store/user'
import type { CommentVO } from '@sca/types'

const { message, dialog } = createDiscreteApi(['message', 'dialog'])

const props = defineProps<{
  /** 所属文章 ID */
  articleId: string
  /** 文章标题（冗余存储，便于后台展示） */
  articleTitle?: string
}>()

const emit = defineEmits<{
  (e: 'comment-deleted'): void
}>()

const route = useRoute()
const router = useRouter()
const userStore = useUserStore()

/** 每页评论条数 */
const PAGE_SIZE = 10
/** 评论列表（平铺，含一级与二级，渲染时按 parentId 分组） */
const comments = ref<CommentVO[]>([])
/** 评论总数（用于分页与"加载更多"判断） */
const total = ref(0)
/** 列表加载中标识 */
const loading = ref(false)
/** 提交中标识（防重复提交） */
const submitting = ref(false)
/** 新评论输入内容 */
const newContent = ref('')
/** 当前正在回复的评论（null 表示未在回复态） */
const replyTarget = ref<CommentVO | null>(null)
/** 回复输入内容 */
const replyContent = ref('')
/** 正在点赞的评论 ID 列表（防并发重复点击） */
const liking = ref<string[]>([])
/** 正在删除的评论 ID（防重复点击） */
const deleting = ref('')

/** 是否已登录 */
const isLoggedIn = computed(() => userStore.token !== '')

/** 是否管理员（ADMIN/super_admin 角色，可删除任意评论） */
const isAdmin = computed(
  () => userStore.roles.includes('admin') || userStore.roles.includes('super_admin')
)

/** 评论按父级分组：roots 为一级评论，replies 按 parentId 归集二级回复 */
const grouped = computed(() => {
  const roots: CommentVO[] = []
  const replies: Record<string, CommentVO[]> = {}
  comments.value.forEach((c) => {
    if (c.parentId) {
      ;(replies[c.parentId] ??= []).push(c)
    } else {
      roots.push(c)
    }
  })
  return { roots, replies }
})

/** 是否还有更多评论（已加载数 < 总数） */
const hasMore = computed(() => comments.value.length < total.value)

/** 时间格式化：ISO 时间裁剪为 "YYYY-MM-DD HH:mm" */
function formatTime(value: string): string {
  return value.replace('T', ' ').slice(0, 16)
}

/** 登录守卫：未登录提示并跳登录页，返回是否可继续操作 */
function requireLogin(): boolean {
  if (isLoggedIn.value) {
    return true
  }
  message.warning('请先登录后再操作')
  router.push({ path: '/login', query: { redirect: route.fullPath } })
  return false
}

/** 加载评论列表：append=false 重置第一页，true 追加下一页（"加载更多"） */
async function load(append = false) {
  loading.value = true
  try {
    const page = append ? Math.ceil(comments.value.length / PAGE_SIZE) + 1 : 1
    const data = await commentApi.pageComments(props.articleId, {
      page,
      size: PAGE_SIZE
    })
    comments.value = append ? [...comments.value, ...data.records] : data.records
    total.value = data.total
  } finally {
    loading.value = false
  }
}

/** 发表一级评论：校验登录与内容非空，成功后清空输入并刷新列表（创建即对外可见） */
async function submitComment() {
  if (!requireLogin()) {
    return
  }
  const content = newContent.value.trim()
  if (!content) {
    message.warning('评论内容不能为空')
    return
  }
  submitting.value = true
  try {
    await commentApi.createComment({
      articleId: props.articleId,
      articleTitle: props.articleTitle,
      content,
      nickname: userStore.userInfo?.nickname ?? userStore.userInfo?.username,
      avatar: userStore.userInfo?.avatar
    })
    newContent.value = ''
    message.success('评论发表成功')
    await load()
  } finally {
    submitting.value = false
  }
}

/** 提交回复：指向 replyTarget 评论，成功后退出回复态并刷新列表 */
async function submitReply() {
  if (!replyTarget.value) {
    return
  }
  if (!requireLogin()) {
    return
  }
  const content = replyContent.value.trim()
  if (!content) {
    message.warning('回复内容不能为空')
    return
  }
  submitting.value = true
  try {
    await commentApi.replyComment(replyTarget.value.id, {
      articleId: props.articleId,
      articleTitle: props.articleTitle,
      parentId: replyTarget.value.id,
      replyTo: replyTarget.value.nickname,
      content,
      nickname: userStore.userInfo?.nickname ?? userStore.userInfo?.username,
      avatar: userStore.userInfo?.avatar
    })
    replyContent.value = ''
    replyTarget.value = null
    message.success('回复成功')
    await load()
  } finally {
    submitting.value = false
  }
}

/** 点赞/取消点赞（乐观更新）：CAS 锁防重入 + 旧值缓存 + 失败回滚不负数 + 响应驱动覆盖 */
async function toggleLike(comment: CommentVO) {
  if (!requireLogin()) {
    return
  }
  if (liking.value.includes(comment.id)) {
    return
  }
  liking.value = [...liking.value, comment.id]
  const prev = { liked: comment.liked, likeCount: comment.likeCount }
  comment.liked = !prev.liked
  comment.likeCount = Math.max(prev.likeCount + (comment.liked ? 1 : -1), 0)
  try {
    const result = await commentApi.toggleCommentLike(comment.id)
    if (typeof result === 'object' && result !== null) {
      const obj = result as any
      if (typeof obj.liked === 'boolean') {
        comment.liked = obj.liked
      }
      if (typeof obj.likeCount === 'number') {
        comment.likeCount = Math.max(obj.likeCount, 0)
      } else {
        comment.likeCount = Math.max(prev.likeCount + (comment.liked ? 1 : -1), 0)
      }
    } else {
      const liked = Boolean(result)
      comment.liked = liked
      if (liked !== prev.liked) {
        comment.likeCount = Math.max(prev.likeCount + (liked ? 1 : -1), 0)
      }
    }
  } catch {
    comment.liked = prev.liked
    comment.likeCount = Math.max(prev.likeCount, 0)
  } finally {
    liking.value = liking.value.filter((id) => id !== comment.id)
  }
}

/** 进入回复态：设置回复目标并清空回复输入 */
function startReply(comment: CommentVO) {
  if (!requireLogin()) {
    return
  }
  replyTarget.value = comment
  replyContent.value = ''
}

/** 删除评论（本人或管理员），确认后调用接口并刷新列表 */
function confirmDelete(comment: CommentVO) {
  dialog.warning({
    title: '删除评论',
    content: `确定删除「${comment.nickname}」的这条评论吗？若为一级评论，其下全部回复将一并删除。`,
    positiveText: '删除',
    negativeText: '取消',
    onPositiveClick: () => deleteComment(comment)
  })
}

/** 执行删除：成功后刷新列表 */
async function deleteComment(comment: CommentVO) {
  if (deleting.value) {
    return
  }
  deleting.value = comment.id
  try {
    await commentApi.deleteComment(comment.id)
    message.success('评论已删除')
    if (total.value > 0) {
      total.value--
    }
    emit('comment-deleted')
    await load()
  } finally {
    deleting.value = ''
  }
}

onMounted(() => load())
</script>

<template>
  <div class="comment-panel">
    <h3 class="comment-panel__title">
      评论
      <span class="comment-panel__count">{{ total }}</span>
    </h3>

    <n-input
      v-model:value="newContent"
      type="textarea"
      :autosize="{ minRows: 3, maxRows: 6 }"
      placeholder="写下你的评论…"
      class="comment-panel__editor"
    />
    <div class="comment-panel__actions">
      <n-button
        type="primary"
        size="small"
        :loading="submitting"
        :disabled="!newContent.trim()"
        @click="submitComment"
      >
        发表评论
      </n-button>
    </div>

    <n-spin :show="loading">
      <div class="comment-panel__list">
        <div v-if="!comments.length && !loading" class="comment-panel__empty">
          暂无评论，来抢沙发
        </div>

        <div v-for="root in grouped.roots" :key="root.id" class="comment-item">
          <div class="comment-item__meta">
            <n-avatar round size="small" :src="root.avatar">
              {{ root.nickname.charAt(0) }}
            </n-avatar>
            <span class="comment-item__nick">{{ root.nickname }}</span>
            <span class="comment-item__time">{{ formatTime(root.createdAt) }}</span>
          </div>
          <p class="comment-item__content">{{ root.content }}</p>
          <div class="comment-item__bar">
            <n-button
              text
              size="tiny"
              class="bar-btn"
              :class="{ 'bar-btn--active': root.liked }"
              :disabled="liking.includes(root.id)"
              @click="toggleLike(root)"
            >
              <template #icon>
                <n-icon :component="root.liked ? ThumbsUp : ThumbsUpOutline" />
              </template>
              {{ root.likeCount || '赞' }}
            </n-button>
            <n-button text size="tiny" class="bar-btn" @click="startReply(root)">
              <template #icon>
                <n-icon :component="ChatbubbleOutline" />
              </template>
              回复
            </n-button>
            <n-button
              v-if="root.mine || isAdmin"
              text
              size="tiny"
              class="bar-btn bar-btn--danger"
              :disabled="deleting === root.id"
              @click="confirmDelete(root)"
            >
              <template #icon>
                <n-icon :component="TrashOutline" />
              </template>
              删除
            </n-button>
          </div>

          <div v-if="replyTarget?.id === root.id" class="comment-item__reply-editor">
            <n-input
              v-model:value="replyContent"
              type="textarea"
              :autosize="{ minRows: 2, maxRows: 4 }"
              :placeholder="`回复 @${root.nickname}`"
              size="small"
            />
            <div class="comment-item__reply-actions">
              <n-button size="tiny" @click="replyTarget = null">取消</n-button>
              <n-button
                size="tiny"
                type="primary"
                :loading="submitting"
                :disabled="!replyContent.trim()"
                @click="submitReply"
              >
                回复
              </n-button>
            </div>
          </div>

          <div v-if="grouped.replies[root.id]?.length" class="comment-item__replies">
            <div v-for="reply in grouped.replies[root.id]" :key="reply.id" class="reply-item">
              <div class="reply-item__meta">
                <n-avatar round size="small" :src="reply.avatar">
                  {{ reply.nickname.charAt(0) }}
                </n-avatar>
                <span class="reply-item__nick">
                  {{ reply.nickname }}
                  <template v-if="reply.replyTo">
                    <span class="reply-item__at">回复</span>@{{ reply.replyTo }}
                  </template>
                </span>
                <span class="reply-item__time">{{ formatTime(reply.createdAt) }}</span>
              </div>
              <p class="reply-item__content">{{ reply.content }}</p>
              <div class="reply-item__bar">
                <n-button
                  text
                  size="tiny"
                  class="bar-btn"
                  :class="{ 'bar-btn--active': reply.liked }"
                  :disabled="liking.includes(reply.id)"
                  @click="toggleLike(reply)"
                >
                  <template #icon>
                    <n-icon :component="reply.liked ? ThumbsUp : ThumbsUpOutline" />
                  </template>
                  {{ reply.likeCount || '赞' }}
                </n-button>
                <n-button text size="tiny" class="bar-btn" @click="startReply(reply)">
                  <template #icon>
                    <n-icon :component="ChatbubbleOutline" />
                  </template>
                  回复
                </n-button>
                <n-button
                  v-if="reply.mine || isAdmin"
                  text
                  size="tiny"
                  class="bar-btn bar-btn--danger"
                  :disabled="deleting === reply.id"
                  @click="confirmDelete(reply)"
                >
                  <template #icon>
                    <n-icon :component="TrashOutline" />
                  </template>
                  删除
                </n-button>
              </div>
              <div v-if="replyTarget?.id === reply.id" class="comment-item__reply-editor">
                <n-input
                  v-model:value="replyContent"
                  type="textarea"
                  :autosize="{ minRows: 2, maxRows: 4 }"
                  :placeholder="`回复 @${reply.nickname}`"
                  size="small"
                />
                <div class="comment-item__reply-actions">
                  <n-button size="tiny" @click="replyTarget = null">取消</n-button>
                  <n-button
                    size="tiny"
                    type="primary"
                    :loading="submitting"
                    :disabled="!replyContent.trim()"
                    @click="submitReply"
                  >
                    回复
                  </n-button>
                </div>
              </div>
            </div>
          </div>
        </div>

        <n-button
          v-if="hasMore"
          block
          quaternary
          size="small"
          class="comment-panel__more"
          @click="load(true)"
        >
          加载更多
        </n-button>
      </div>
    </n-spin>
  </div>
</template>

<style scoped>
.comment-panel {
  display: flex;
  flex-direction: column;
  gap: 0.75rem;
  min-height: 0;
}
.comment-panel__title {
  font-size: 1rem;
  font-weight: 600;
  color: var(--color-text1);
  display: flex;
  align-items: center;
  gap: 0.5rem;
}
.comment-panel__count {
  font-family: ui-monospace, 'JetBrains Mono', Consolas, monospace;
  font-size: 0.75rem;
  color: var(--color-text3);
  background: var(--color-border-light);
  border-radius: 999px;
  padding: 0.05rem 0.5rem;
}
.comment-panel__actions {
  display: flex;
  justify-content: flex-end;
  margin-bottom: 0.5rem;
}
.comment-panel__list {
  display: flex;
  flex-direction: column;
  gap: 1rem;
}
.comment-panel__empty {
  color: var(--color-text3);
  font-size: 0.875rem;
  text-align: center;
  padding: 2rem 0;
}
.comment-item {
  border-top: 1px solid var(--color-border-light);
  padding-top: 1rem;
}
.comment-item__meta {
  display: flex;
  align-items: center;
  gap: 0.5rem;
}
.comment-item__nick {
  font-size: 0.875rem;
  font-weight: 600;
  color: var(--color-text1);
}
.comment-item__time {
  font-family: ui-monospace, 'JetBrains Mono', Consolas, monospace;
  font-size: 0.75rem;
  color: var(--color-text3);
}
.comment-item__content {
  font-size: 0.9rem;
  color: var(--color-text2);
  line-height: 1.7;
  margin: 0.5rem 0;
  white-space: pre-wrap;
  word-break: break-word;
}
.bar-btn {
  color: var(--color-text3);
  font-size: 0.8rem;
}
.bar-btn:hover {
  color: var(--color-brand);
}
.bar-btn--active {
  color: var(--color-like);
}
.bar-btn--danger:hover {
  color: var(--color-danger-deep);
  background: #fef2f2;
}
.comment-item__reply-editor {
  margin-top: 0.6rem;
}
.comment-item__reply-actions {
  display: flex;
  justify-content: flex-end;
  gap: 0.5rem;
  margin-top: 0.4rem;
}
.comment-item__replies {
  margin: 0.75rem 0 0;
  padding: 0.25rem 0 0.25rem 1rem;
  border-left: 2px solid var(--color-border);
}
.reply-item {
  padding: 0.6rem 0 0.6rem 0.75rem;
  border-top: 1px dashed var(--color-border-light);
}
.reply-item:first-child {
  border-top: none;
}
.reply-item__meta {
  display: flex;
  align-items: center;
  gap: 0.5rem;
}
.reply-item__nick {
  font-size: 0.8rem;
  font-weight: 600;
  color: var(--color-text1);
}
.reply-item__at {
  font-size: 0.75rem;
  color: var(--color-text3);
  margin: 0 0.2rem;
}
.reply-item__time {
  font-family: ui-monospace, 'JetBrains Mono', Consolas, monospace;
  font-size: 0.7rem;
  color: var(--color-text3);
}
.reply-item__content {
  font-size: 0.85rem;
  color: var(--color-text2);
  line-height: 1.6;
  margin: 0.4rem 0;
  white-space: pre-wrap;
  word-break: break-word;
}
.reply-item__bar {
  display: flex;
  gap: 0.25rem;
}
.comment-panel__more {
  margin-top: 0.5rem;
}
</style>