<script setup lang="ts">
/**
 * 个人资料页（个人主页默认菜单）：展示并修改头像、昵称、个人简介；用户 ID 只读。
 * - 性别、出生日期：后端 User 实体暂缺字段，置灰并标注待后端扩展
 * - 头像上传走文件服务（POST /api/system/files/upload），成功后回填预览并随保存提交
 */
import { onMounted, reactive, ref } from 'vue'
import { createDiscreteApi, type UploadCustomRequestOptions } from 'naive-ui'
import { fileApi, userApi } from '@sca/api'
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
  avatar: '',
  gender: null as null | 'male' | 'female' | 'secret',
  birthday: null as number | null
})
/** 保存中标识 */
const saving = ref(false)

onMounted(async () => {
  profile.value = await userApi.getMyProfile()
  form.nickname = profile.value.nickname ?? profile.value.username
  form.bio = profile.value.bio ?? ''
  form.avatar = profile.value.avatar ?? ''
})

/** 头像上传：调文件服务上传图片，成功后回填预览地址 */
async function uploadAvatar({ file }: UploadCustomRequestOptions) {
  try {
    const url = await fileApi.uploadImage(file.file as File)
    form.avatar = url
    message.success('头像已上传，保存后生效')
  } catch (e: unknown) {
    const code = e instanceof Error ? e.message : ''
    if (code === 'FILE_TOO_LARGE') {
      message.error('头像不可超过 5MB')
    } else if (code === 'INVALID_IMAGE_TYPE') {
      message.error('头像仅支持 JPG/PNG/GIF/WebP')
    } else {
      message.error('头像上传失败，请重试')
    }
  }
}

/** 保存资料：提交昵称/简介/头像（后端 USER 更新接口已支持 avatar） */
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
      bio: form.bio.trim(),
      avatar: form.avatar || undefined
    })
    message.success('已保存')
    // 同步顶栏/缓存中的昵称与头像展示
    if (userStore.userInfo) {
      userStore.userInfo.nickname = form.nickname.trim()
      userStore.userInfo.avatar = form.avatar
    }
  } finally {
    saving.value = false
  }
}
</script>

<template>
  <div class="w-full">
    <n-card class="rounded-lg">
      <template v-if="profile">
        <div class="space-y-5">
          <!-- 头像：点击上传，预览新头像（未上传时展示当前头像） -->
          <div class="flex items-center gap-5">
            <n-upload
              :show-file-list="false"
              accept="image/jpeg,image/png,image/webp"
              :custom-request="uploadAvatar"
            >
              <n-avatar round :size="72" :src="form.avatar || profile.avatar">
                {{ (form.nickname || profile.username).charAt(0) }}
              </n-avatar>
            </n-upload>
            <div>
              <n-text class="text-body block">点击头像上传（JPG/PNG/WebP，≤5MB）</n-text>
              <n-text depth="3" class="text-xs block">上传后需点击下方「保存」生效</n-text>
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