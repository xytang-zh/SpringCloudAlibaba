<script setup lang="ts">
/**
 * 关注页（用户中心）：Tab 切换展示我关注的人 / 关注我的人。
 */
import { computed, ref, watch } from 'vue'
import { userApi } from '@sca/api'
import { useUserStore } from '@/store/user'
import type { UserVO } from '@sca/types'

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
          <n-avatar round :size="44" :src="user.avatar">
            {{ (user.nickname ?? user.username).charAt(0) }}
          </n-avatar>
          <div class="min-w-0">
            <n-text class="font-medium text-gray-800 block">{{ user.nickname ?? user.username }}</n-text>
            <n-text depth="3" class="text-xs block truncate">
              @{{ user.username }} · 关注 {{ user.followCount ?? 0 }} · 粉丝 {{ user.followerCount ?? 0 }}
            </n-text>
          </div>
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