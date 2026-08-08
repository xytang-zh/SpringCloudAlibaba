<script setup lang="ts">
/**
 * 个人资料页（个人主页默认菜单）：展示并修改头像、昵称、个人简介；用户 ID 只读。
 * - 性别、出生日期：后端 User 实体暂缺字段，置灰并标注待后端扩展
 * - 头像上传依赖文件服务（未接入），先占位，保存时仅提交昵称/简介
 */
import { onMounted, reactive, ref } from 'vue'
import { createDiscreteApi } from 'naive-ui'
import { userApi } from '@sca/api'
import { useUserStore } from '@/store/user'
import type { UserVO } from '@sca/types'

const { message } = createDiscreteApi(['message'])
const userStore = useUserStore()

/** 个人资料（后端返回） */
const profile = ref<UserVO | null>(null)
/** 编辑中表单 */
const form = reactive({
  nickname: '',
  bio: '',
  gender: null as null | 'male' | 'female' | 'secret',
  birthday: null as number | null
})
/** 保存中标识 */
const saving = ref(false)

onMounted(async () => {
  profile.value = await userApi.getMyProfile()
  form.nickname = profile.value.nickname ?? profile.value.username
  form.bio = profile.value.bio ?? ''
})

/** 保存资料：仅提交后端支持的字段（昵称/简介） */
async function save() {
  if (!profile.value) {
    return
  }
  if (!form.nickname.trim()) {
    message.warning('昵称不能为空')
    return
  }
  saving.value = true
  try {
    await userApi.updateProfile(profile.value.id, {
      nickname: form.nickname.trim(),
      bio: form.bio.trim()
    })
    message.success('已保存')
    // 同步顶栏/缓存中的昵称展示
    if (userStore.userInfo) {
      userStore.userInfo.nickname = form.nickname.trim()
    }
  } finally {
    saving.value = false
  }
}
</script>

<template>
  <div class="max-w-3xl mx-auto">
    <h2 class="text-xl font-semibold text-gray-800 mb-4">个人资料</h2>

    <n-card class="rounded-2xl">
      <template v-if="profile">
        <div class="space-y-5">
          <!-- 头像 -->
          <div class="flex items-center gap-5">
            <n-avatar round :size="72" :src="profile.avatar">
              {{ (form.nickname || profile.username).charAt(0) }}
            </n-avatar>
            <div>
              <n-text depth="3" class="text-xs block">头像上传依赖文件服务，接入后开放</n-text>
            </div>
          </div>

          <!-- 用户昵称（可修改） -->
          <n-form-item label="昵称">
            <n-input v-model:value="form.nickname" maxlength="32" placeholder="请输入昵称" />
          </n-form-item>

          <!-- 用户 ID（只读） -->
          <n-form-item label="用户 ID">
            <n-input :value="profile.id" readonly />
          </n-form-item>

          <!-- 性别（后端字段待扩展，暂置灰） -->
          <n-form-item label="性别">
            <n-radio-group v-model:value="form.gender" disabled>
              <n-radio-button value="male">男</n-radio-button>
              <n-radio-button value="female">女</n-radio-button>
              <n-radio-button value="secret">保密</n-radio-button>
            </n-radio-group>
            <n-text depth="3" class="text-xs mt-1 block">待后端扩展用户性别字段后开放</n-text>
          </n-form-item>

          <!-- 出生日期（后端字段待扩展，暂置灰） -->
          <n-form-item label="出生日期">
            <n-date-picker v-model:value="form.birthday" type="date" disabled />
            <n-text depth="3" class="text-xs mt-1 block">待后端扩展用户出生日期字段后开放</n-text>
          </n-form-item>

          <!-- 个人简介（可修改） -->
          <n-form-item label="个人简介">
            <n-input
              v-model:value="form.bio"
              type="textarea"
              :autosize="{ minRows: 2, maxRows: 5 }"
              maxlength="200"
              placeholder="介绍一下自己（可选）"
            />
          </n-form-item>

          <div class="flex justify-end">
            <n-button type="primary" :loading="saving" @click="save">保存</n-button>
          </div>
        </div>
      </template>
      <n-skeleton v-else text :repeat="6" />
    </n-card>
  </div>
</template>