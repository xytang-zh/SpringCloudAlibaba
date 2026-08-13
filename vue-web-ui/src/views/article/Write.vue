<script setup lang="ts">
/**
 * 撰写/编辑文章页（用户中心）：基于 md-editor-v3 的 Markdown 编辑器。
 * - 分屏预览（preview 工具栏切换）、内置目录/大纲（catalog 按钮）、图片上传（复用 /api/system/files/upload）
 * - 通过 ?id= 参数进入编辑态，加载已有文章内容；meta.noCard 宽幅布局
 */
import { onBeforeUnmount, onMounted, reactive, ref } from 'vue'
import { onBeforeRouteLeave, useRoute, useRouter } from 'vue-router'
import { createDiscreteApi } from 'naive-ui'
import { MdEditor, type UploadImgEvent } from 'md-editor-v3'
import 'md-editor-v3/lib/style.css'
import { articleApi, fileApi } from '@sca/api'
import { isDark } from '@/hooks/useTheme'

const { message } = createDiscreteApi(['message'])
const route = useRoute()
const router = useRouter()

/** 编辑态文章 ID（来自 ?id=，存在即编辑否则新建） */
const editId = route.query.id as string | undefined
/** 提交中标识（防重复提交） */
const submitting = ref(false)
/** 文章表单（摘要字段已移除，内容预览由正文自动生成） */
const form = reactive({
  title: '',
  contentMd: ''
})
/** 脏位标志：标题/正文是否有未保存的用户修改 */
const isDirty = ref(false)

onMounted(async () => {
  window.addEventListener('beforeunload', handleBeforeUnload)
  if (editId) {
    const article = await articleApi.getArticleForEdit(editId)
    form.title = article.title
    form.contentMd = article.contentMd
  }
})

onBeforeUnmount(() => {
  window.removeEventListener('beforeunload', handleBeforeUnload)
})

onBeforeRouteLeave((_to, _from) => {
  if (isDirty.value) {
    return window.confirm('当前文章未保存，离开将丢失内容，确认离开？')
  }
  return true
})

function handleBeforeUnload(e: BeforeUnloadEvent) {
  if (isDirty.value) {
    e.preventDefault()
    e.returnValue = '未保存确认'
    return e.returnValue
  }
}

/**
 * 编辑器图片上传回调：逐个上传到 /api/system/files/upload，成功后以 Markdown 图片语法回填。
 * 单个失败仅提示，不中断其余图片与正文编辑。
 */
const handleUploadImg: UploadImgEvent = async (files, callback) => {
  const uploaded: { url: string; alt: string; title: string }[] = []
  for (const file of files) {
    try {
      const url = await fileApi.uploadImage(file)
      uploaded.push({ url, alt: file.name, title: file.name })
    } catch (e: unknown) {
      const code = e instanceof Error ? e.message : ''
      if (code === 'FILE_TOO_LARGE') {
        message.error(`图片「${file.name}」不可超过 5MB`)
      } else if (code === 'INVALID_IMAGE_TYPE') {
        message.error(`图片「${file.name}」仅支持 JPG/PNG/GIF/WebP`)
      } else {
        message.error(`图片「${file.name}」上传失败`)
      }
    }
  }
  if (uploaded.length) {
    callback(uploaded)
  }
}

/** 保存（DRAFT=草稿 PUBLISHED=发布）：校验标题/正文非空后提交，成功后跳转对应列表页 */
async function save(status: 'DRAFT' | 'PUBLISHED') {
  if (!form.title.trim()) {
    message.warning('请输入标题')
    return
  }
  if (!form.contentMd.trim()) {
    message.warning('请输入正文')
    return
  }
  submitting.value = true
  try {
    const dto = {
      title: form.title.trim(),
      contentMd: form.contentMd,
      status
    }
    if (editId) {
      await articleApi.updateArticle(editId, dto)
    } else {
      await articleApi.createArticle(dto)
    }
    isDirty.value = false
    message.success(status === 'PUBLISHED' ? '发布成功' : '已保存草稿')
    router.push(status === 'PUBLISHED' ? '/home/articles' : '/home/drafts')
  } finally {
    submitting.value = false
  }
}
</script>

<template>
  <div class="w-full flex flex-col gap-3">
    <n-input
      v-model:value="form.title"
      size="large"
      placeholder="请输入标题"
      maxlength="128"
      @update:value="() => (isDirty = true)"
    />
    <!-- md-editor-v3：分屏预览 + 内置目录大纲 + 图片上传；高度填满剩余可视区 -->
    <MdEditor
      v-model="form.contentMd"
      :style="{ height: 'calc(100vh - 260px)' }"
      preview-theme="github"
      :theme="isDark ? 'dark' : 'light'"
      placeholder="支持 Markdown 语法，开始写作…"
      :on-upload-img="handleUploadImg"
      @update:modelValue="() => (isDirty = true)"
    />
    <div class="flex justify-end gap-3">
      <n-button :loading="submitting" @click="save('DRAFT')">保存草稿</n-button>
      <n-button type="primary" :loading="submitting" @click="save('PUBLISHED')">发布</n-button>
    </div>
  </div>
</template>