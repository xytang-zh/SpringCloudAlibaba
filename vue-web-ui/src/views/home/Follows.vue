<script setup lang="ts">
/**
 * 关注页（用户中心）：Tab 切换展示我关注的人 / 关注我的人。
 * - 头像/昵称可点击进入作者主页（与首页文章卡作者区行为一致）
 * - 卡片右侧提供关注管理：following Tab「取消关注」/ followers Tab「回关」（未互关时展示）
 * - toggleFollow 复用作者主页接口，带防重入锁，成功后本地更新列表与计数
 */
import { computed, ref, watch } from 'vue'
import { createDiscreteApi } from 'naive-ui'
import { useRouter } from 'vue-router'
import { userApi } from '@sca/api'
import { useUserStore } from '@/store/user'
import type { UserVO } from '@sca/types'

const { message } = createDiscreteApi(['message'])
const router = useRouter()
const userStore = useUserStore()

type Tab = 'following' | 'followers'
/** 当前 Tab：following=我关注的人 followers=关注我的人 */
const tab = ref<Tab>('following')
/** 用户列表（关注/粉丝 Tab 共用） */
const users = ref<UserVO[]>([])
/** 总数（分页用） */
const total = ref(0)
/** 加载中标识 */
const loading = ref(false)
/** 当前页码 */
const page = ref(1)
/** 每页条数 */
const size = 10
/** 当前登录用户 ID（响应式依赖 userInfo，就绪后自动触发加载） */
const myId = computed(() => userStore.userInfo?.id)
/** 关系写操作防重入：key=userId（关注/取消关注进行中禁止再点） */
const actionLoading = ref<Record<string, boolean>>({})

/** Tab 配置 */
const tabs = [
  { key: 'following' as Tab, label: '我关注的人' },
  { key: 'followers' as Tab, label: '关注我的人' }
]

/** 加载当前 Tab 数据（userInfo 未就绪时直接返回，避免空串请求） */
async function load() {
  if (!myId.value) {
    loading.value = false
    return
  }
  loading.value = true
  try {
    const data =
      tab.value === 'following'
        ? await userApi.following(myId.value, page.value, size)
        : await userApi.followers(myId.value, page.value, size)
    users.value = data.records
    total.value = data.total
  } finally {
    loading.value = false
  }
}

/** myId 就绪后自动加载；Tab 切换重置页码并加载 */
watch(myId, (v) => v && load(), { immediate: true })
watch(tab, () => {
  page.value = 1
  load()
})

/** 进入作者主页 */
function goAuthor(user: UserVO) {
  router.push(`/users/${user.id}`)
}

/**
 * 关注/取消关注（幂等）：防重入锁 + 失败不动列表。
 * followers Tab 点击「回关」→ 关注对方；following Tab 点击「取消关注」→ 移除关系。
 */
async function toggleRelation(user: UserVO) {
  if (actionLoading.value[user.id]) {
    return
  }
  actionLoading.value[user.id] = true
  try {
    const target = users.value.find((u) => u.id === user.id)
    if (!target) {
      return
    }
    // 当前交互方向：followers Tab 下未互关视为「未关注」→ 执行关注；following Tab 下视为已关注 → 取消关注
    const shouldFollow = tab.value === 'followers' ? !(target.isFollowed ?? false) : !(target.isFollowed ?? true)
    const result = await userApi.toggleFollow(target.id)
    // 只更新点击行与关注数，不整页刷新（避免丢失滚动位置与分页状态）
    target.isFollowed = result
    if (target.followerCount != null) {
      target.followerCount = Math.max(0, target.followerCount + (shouldFollow ? 1 : -1))
    }
    message.success(result ? '已关注' : '已取消关注')
  } catch {
    message.error('操作失败，请稍后重试')
  } finally {
    actionLoading.value[user.id] = false
  }
}

/** 按钮文案：followers Tab 未互关显示「回关」，互关显示「互相关注」；following Tab 显示「取消关注」 */
function relationText(user: UserVO): string {
  if (tab.value === 'following') {
    return '取消关注'
  }
  return user.isFollowed ? '互相关注' : '回关'
}
</script>

<template>
  <div class="w-full">
    <n-tabs v-model:value="tab" type="line" class="mb-4">
      <n-tab-pane v-for="t in tabs" :key="t.key" :name="t.key" :tab="t.label" />
    </n-tabs>

    <n-spin :show="loading">
      <div v-if="users.length" class="space-y-3">
        <n-card
          v-for="user in users"
          :key="user.id"
          :bordered="true"
          :content-style="{ padding: '16px', display: 'flex', alignItems: 'center', gap: '16px' }"
        >
          <n-button text class="!p-0" @click="goAuthor(user)">
            <n-avatar round :size="44" :src="user.avatar">
              {{ (user.nickname ?? user.username).charAt(0) }}
            </n-avatar>
          </n-button>
          <div class="min-w-0 flex-1">
            <n-button text class="!p-0" @click="goAuthor(user)">
              <n-text class="font-medium text-text1 block">{{ user.nickname ?? user.username }}</n-text>
            </n-button>
            <n-text depth="3" class="text-xs block truncate">
              @{{ user.username }} · 关注 {{ user.followCount ?? 0 }} · 粉丝 {{ user.followerCount ?? 0 }}
            </n-text>
          </div>
          <n-button
            v-if="user.id !== myId"
            size="small"
            :type="tab === 'following' ? 'default' : 'primary'"
            :ghost="tab === 'following'"
            :loading="actionLoading[user.id]"
            @click="toggleRelation(user)"
          >
            {{ relationText(user) }}
          </n-button>
        </n-card>
      </div>
      <n-empty v-else description="暂无用户" class="blank-page" />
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