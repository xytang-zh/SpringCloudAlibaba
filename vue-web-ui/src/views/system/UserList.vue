<script setup lang="ts">
/**
 * 用户管理页（管理员）：数据表格展示系统用户，支持查询过滤与完整管理操作
 * （新增/修改/删除/重置密码/解锁/踢下线）。
 */
import { computed, h, onMounted, reactive, ref } from 'vue'
import { NAvatar, NButton, NModal, NPopconfirm, NTag } from 'naive-ui'
import { createDiscreteApi } from 'naive-ui'
import type { DataTableColumns } from 'naive-ui'
import { enumApi, roleApi, userApi } from '@sca/api'
import { PASSWORD_PATTERN, PASSWORD_RULE_MESSAGE } from '@sca/utils'
import type { RoleEntity, UserCreateDTO, UserVO } from '@sca/types'

const { message } = createDiscreteApi(['message'])

/** 当前页用户列表 */
const users = ref<UserVO[]>([])
/** 加载中标识 */
const loading = ref(false)
/** 行级写操作 loading 防双击：key=userId, value=动作名 delete/kick/reset/unlock */
const actionLoading = ref<Record<string, string>>({})
/** 查询条件：账号/昵称模糊 + 状态过滤（状态为枚举字符码，如 NORMAL/DISABLE） */
const query = reactive({ username: '', nickname: '', status: null as string | null })
/** 表格分页状态（远程分页） */
const pagination = reactive({ page: 1, pageSize: 10, itemCount: 0, showSizePicker: false })

/** 角色下拉数据（新增/修改表单用） */
const roles = ref<RoleEntity[]>([])

/** 状态过滤下拉选项（从枚举元数据接口动态拉取，避免硬编码） */
const statusOptions = ref<{ label: string; value: string }[]>([])

/** 状态展示 Tag 类型（按字符码映射，NORMAL 成功色、待激活警告色、其余错误色） */
const statusTagType: Record<string, 'default' | 'success' | 'warning' | 'error'> = {
  TO_BE_ACTIVATED: 'warning',
  NORMAL: 'success',
  DISABLE: 'error',
  LOCK: 'error',
  DELETED: 'error'
}

/** 是否处于锁定中：lock_until 非空且未过期（锁定判定以 auth 落库为准） */
function isLocked(user: UserVO): boolean {
  if (!user.lockUntil) {
    return false
  }
  return new Date(user.lockUntil).getTime() > Date.now()
}

// ===== 新增/修改弹窗（共用） =====
const showModal = ref(false)
const modalMode = ref<'create' | 'edit'>('create')
const submitting = ref(false)
const form = reactive({
  id: '',
  username: '',
  password: '',
  nickname: '',
  email: '',
  phone: '',
  bio: '',
  roleId: null as string | null
})

/** 角色下拉选项（label 用角色名，value 用角色 ID） */
const roleOptions = computed(() =>
  roles.value.map((r) => ({ label: r.roleName, value: r.id }))
)

/** 新增用户：清空表单并打开弹窗 */
function openCreate() {
  modalMode.value = 'create'
  Object.assign(form, {
    id: '',
    username: '',
    password: '',
    nickname: '',
    email: '',
    phone: '',
    bio: '',
    roleId: null
  })
  showModal.value = true
}

/** 修改用户：回填当前行数据并打开弹窗（账号只读） */
function openEdit(user: UserVO) {
  modalMode.value = 'edit'
  Object.assign(form, {
    id: user.id,
    username: user.username,
    password: '',
    nickname: user.nickname ?? '',
    email: user.email ?? '',
    phone: user.phone ?? '',
    bio: user.bio ?? '',
    roleId: user.roleId ?? null
  })
  showModal.value = true
}

/** 提交新增/修改：新增必填账号与初始密码，修改仅更新传入字段 */
async function submitForm() {
  if (modalMode.value === 'create') {
    if (!form.username.trim() || !form.password) {
      message.warning('账号与初始密码不能为空')
      return
    }
    if (!PASSWORD_PATTERN.test(form.password)) {
      message.warning(PASSWORD_RULE_MESSAGE)
      return
    }
    const dto: UserCreateDTO = {
      username: form.username.trim(),
      password: form.password,
      nickname: form.nickname.trim() || undefined,
      email: form.email.trim() || undefined,
      phone: form.phone.trim() || undefined,
      roleId: form.roleId ?? undefined
    }
    submitting.value = true
    try {
      await userApi.createUser(dto)
      message.success('新增成功')
      showModal.value = false
      load()
    } finally {
      submitting.value = false
    }
    return
  }
  submitting.value = true
  try {
    await userApi.updateUser(form.id, {
      nickname: form.nickname.trim() || undefined,
      email: form.email.trim() || undefined,
      phone: form.phone.trim() || undefined,
      bio: form.bio.trim() || undefined,
      roleId: form.roleId ?? undefined
    })
    message.success('修改成功')
    showModal.value = false
    load()
  } finally {
    submitting.value = false
  }
}

// ===== 重置密码弹窗 =====
const showReset = ref(false)
const resetTargetId = ref('')
const resetUsername = ref('')
const newPassword = ref('')
const resetting = ref(false)

/** 打开重置密码弹窗 */
function openReset(user: UserVO) {
  resetTargetId.value = user.id
  resetUsername.value = user.username
  newPassword.value = ''
  showReset.value = true
}

/** 确认重置密码 */
async function confirmReset() {
  if (!newPassword.value) {
    message.warning('请输入新密码')
    return
  }
  if (!PASSWORD_PATTERN.test(newPassword.value)) {
    message.warning(PASSWORD_RULE_MESSAGE)
    return
  }
  resetting.value = true
  try {
    await userApi.resetPassword(resetTargetId.value, newPassword.value)
    message.success('密码已重置')
    showReset.value = false
  } finally {
    resetting.value = false
  }
}

/** 分页加载用户列表（带查询条件） */
async function load() {
  loading.value = true
  try {
    const data = await userApi.pageUsers({
      page: pagination.page,
      size: pagination.pageSize,
      username: query.username.trim() || undefined,
      nickname: query.nickname.trim() || undefined,
      status: query.status ?? undefined
    })
    users.value = data.records
    pagination.itemCount = data.total
  } finally {
    loading.value = false
  }
}

/** 查询：重置页码后重新加载 */
function search() {
  pagination.page = 1
  load()
}

/** 重置：清空查询条件并重新加载 */
function reset() {
  query.username = ''
  query.nickname = ''
  query.status = null
  pagination.page = 1
  load()
}

/** 翻页：更新页码并重新加载（guard：页码小于 1 时不更新，防越界请求） */
function onPageChange(page: number) {
  if (page >= 1) {
    pagination.page = page
  }
  load()
}

/** 删除用户（软删除），确认后刷新列表 */
async function handleDelete(user: UserVO) {
  if (actionLoading.value[user.id]) return
  actionLoading.value[user.id] = 'delete'
  try {
    await userApi.deleteUser(user.id)
    message.success(`已删除 ${user.nickname ?? user.username}`)
    load()
  } finally {
    actionLoading.value[user.id] = ''
  }
}

/** 解锁用户：清除登录风控锁定，恢复可登录 */
async function handleUnlock(user: UserVO) {
  if (actionLoading.value[user.id]) return
  actionLoading.value[user.id] = 'unlock'
  try {
    await userApi.unlockUser(user.id)
    message.success(`已解锁 ${user.nickname ?? user.username}`)
    load()
  } finally {
    actionLoading.value[user.id] = ''
  }
}

/** 踢用户下线 */
async function kick(user: UserVO) {
  if (actionLoading.value[user.id]) return
  actionLoading.value[user.id] = 'kick'
  try {
    await userApi.kickOffline(user.id)
    message.success(`已将 ${user.nickname ?? user.username} 踢下线`)
  } finally {
    actionLoading.value[user.id] = ''
  }
}

/** 重置密码确认后开弹窗（由 NPopconfirm onPositiveClick 调用，已过二次确认） */
function onResetConfirmed(user: UserVO) {
  openReset(user)
}

/** 时间格式化：ISO 时间转 "YYYY-MM-DD HH:mm"，缺省显示 "-" */
function formatTime(value?: string): string {
  if (!value) {
    return '-'
  }
  const date = new Date(value)
  const pad = (n: number) => String(n).padStart(2, '0')
  return `${date.getFullYear()}-${pad(date.getMonth() + 1)}-${pad(date.getDate())} ${pad(date.getHours())}:${pad(date.getMinutes())}`
}

/** 表格列定义：账号/昵称/头像/邮箱/手机号/简介/角色/状态/锁定截止/最后登录 IP/最近登录/创建时间/操作 */
const columns: DataTableColumns<UserVO> = [
  { title: '账号', key: 'username', width: 120 },
  { title: '昵称', key: 'nickname', render: (row) => row.nickname ?? '-' },
  {
    title: '头像',
    key: 'avatar',
    width: 60,
    render: (row) =>
      h(NAvatar, { round: true, size: 32, src: row.avatar || undefined }, {
        default: () => (row.nickname ?? row.username).charAt(0)
      })
  },
  { title: '邮箱', key: 'email', width: 150, render: (row) => row.email ?? '-' },
  { title: '手机号', key: 'phone', width: 120, render: (row) => row.phone ?? '-' },
  { title: '个人简介', key: 'bio', ellipsis: { tooltip: true }, render: (row) => row.bio ?? '-' },
  { title: '角色', key: 'roleCode', width: 90, render: (row) => row.roleCode ?? '-' },
  {
    title: '状态',
    key: 'status',
    width: 90,
    render: (row) => {
      // 展示优先用后端冗余的 statusText；锁定态以 lockUntil 判定为准
      const label = isLocked(row) ? '锁定' : (row.statusText ?? row.status ?? '-')
      const type = isLocked(row)
        ? (statusTagType.LOCK ?? 'default')
        : (statusTagType[row.status] ?? 'default')
      return h(NTag, { size: 'small', type }, { default: () => label })
    }
  },
  {
    title: '锁定截止',
    key: 'lockUntil',
    width: 150,
    render: (row) => (isLocked(row) ? formatTime(row.lockUntil) : '-')
  },
  { title: '最后登录 IP', key: 'lastLoginIp', width: 130, render: (row) => row.lastLoginIp ?? '-' },
  { title: '最近登录', key: 'lastLoginTime', width: 150, render: (row) => formatTime(row.lastLoginTime) },
  { title: '创建时间', key: 'createTime', width: 150, render: (row) => formatTime(row.createTime) },
  {
    title: '操作',
    key: 'actions',
    width: 400,
    render: (row) => {
      const isAdmin = row.roleCode === 'admin'
      const isActing = (action: string) => actionLoading.value[row.id] === action
      const btn = (
        label: string,
        onClick: () => void,
        type: 'default' | 'error' = 'default',
        disabled = false,
        loading = false,
        title?: string
      ) =>
        h(
          NButton,
          {
            size: 'tiny',
            quaternary: true,
            type,
            disabled,
            loading,
            onClick,
            title
          },
          { default: () => label }
        )
      const actions: ReturnType<typeof h>[] = [
        btn('修改', () => openEdit(row)),
        h(
          NPopconfirm,
          { onPositiveClick: () => onResetConfirmed(row) },
          {
            trigger: () => btn('重置密码', () => {}, 'default', false, isActing('reset')),
            default: () => `确认重置用户 ${row.nickname ?? row.username} 的密码？`
          }
        )
      ]
      if (isLocked(row)) {
        actions.push(
          h(
            NPopconfirm,
            { onPositiveClick: () => handleUnlock(row) },
            {
              trigger: () => btn('解锁', () => {}, 'default', false, isActing('unlock')),
              default: () => `确认解锁用户 ${row.nickname ?? row.username}？解除风控锁定后可重新登录`
            }
          )
        )
      }
      actions.push(
        h(
          NPopconfirm,
          { onPositiveClick: () => kick(row) },
          {
            trigger: () => btn('踢下线', () => {}, 'default', false, isActing('kick')),
            default: () => `确认将 ${row.nickname ?? row.username} 踢下线？该用户将在下次请求时被要求重新登录`
          }
        )
      )
      actions.push(
        h(
          NPopconfirm,
          { onPositiveClick: () => handleDelete(row) },
          {
            trigger: () =>
              btn(
                '删除（永久）',
                () => {},
                'error',
                isAdmin,
                isActing('delete'),
                isAdmin ? '管理员不可删除，请先降级角色' : '删除后无法恢复'
              ),
            default: () =>
              isAdmin
                ? '⚠️ 管理员不可删除，请先将其角色降级为普通账号后再操作'
                : `⚠️ 确认永久删除用户 ${row.nickname ?? row.username}？此操作不可回退`
          }
        )
      )
      return h('div', { class: 'flex gap-1 flex-wrap' }, actions)
    }
  }
]

onMounted(async () => {
  load()
  try {
    roles.value = await roleApi.listRoles()
  } catch {
    // 角色拉取失败不阻断列表，新增/修改表单角色下拉为空
  }
  try {
    // 状态筛选下拉从枚举元数据接口动态拉取（UserStatus），text 用 label
    const enums = await enumApi.fetchSystemEnums()
    statusOptions.value = enumApi.filterEnumsByType(enums, 'UserStatus').map((item) => ({
      label: item.label,
      value: item.code
    }))
  } catch {
    // 枚举拉取失败不影响列表，下拉为空
  }
})
</script>

<template>
  <div class="w-full">
    <!-- 顶部操作：新增用户 -->
    <div class="flex items-center justify-end mb-4">
      <n-button type="primary" size="small" @click="openCreate">新增用户</n-button>
    </div>

    <!-- 查询表单：账号/昵称模糊 + 状态过滤 -->
    <n-card class="mb-4 rounded-lg">
      <n-form inline label-placement="left" :show-feedback="false" @submit.prevent="search">
        <n-form-item label="账号">
          <n-input
            v-model:value="query.username"
            placeholder="账号模糊匹配"
            clearable
            style="width: 180px"
            @keyup.enter="search"
          />
        </n-form-item>
        <n-form-item label="昵称">
          <n-input
            v-model:value="query.nickname"
            placeholder="昵称模糊匹配"
            clearable
            style="width: 180px"
            @keyup.enter="search"
          />
        </n-form-item>
        <n-form-item label="状态">
          <n-select
            v-model:value="query.status"
            :options="statusOptions"
            placeholder="全部"
            clearable
            style="width: 120px"
          />
        </n-form-item>
        <n-form-item>
          <n-button type="primary" attr-type="submit" class="mr-2">查询</n-button>
          <n-button @click="reset">重置</n-button>
        </n-form-item>
      </n-form>
    </n-card>

    <!-- 用户表格 -->
    <n-data-table
      :columns="columns"
      :data="users"
      :loading="loading"
      :pagination="pagination"
      :row-key="(row: UserVO) => row.id"
      @update:page="onPageChange"
    />

    <!-- 新增/修改用户弹窗 -->
    <n-modal
      v-model:show="showModal"
      :title="modalMode === 'create' ? '新增用户' : '修改用户'"
      preset="card"
      style="width: 560px"
    >
      <n-form label-placement="top">
        <n-form-item label="账号">
          <n-input
            v-model:value="form.username"
            :disabled="modalMode === 'edit'"
            placeholder="登录账号（唯一，修改时不可变更）"
          />
        </n-form-item>
        <n-form-item v-if="modalMode === 'create'" label="初始密码">
          <n-input
            v-model:value="form.password"
            type="password"
            show-password-on="click"
            placeholder="初始密码（后端 Argon2id 加密存储）"
          />
        </n-form-item>
        <n-form-item label="昵称">
          <n-input v-model:value="form.nickname" placeholder="显示昵称" maxlength="32" />
        </n-form-item>
        <n-form-item label="邮箱">
          <n-input v-model:value="form.email" placeholder="邮箱" />
        </n-form-item>
        <n-form-item label="手机号">
          <n-input v-model:value="form.phone" placeholder="手机号" />
        </n-form-item>
        <n-form-item label="个人简介">
          <n-input
            v-model:value="form.bio"
            type="textarea"
            :autosize="{ minRows: 2, maxRows: 4 }"
            placeholder="个人简介"
          />
        </n-form-item>
        <n-form-item label="角色">
          <n-select v-model:value="form.roleId" :options="roleOptions" placeholder="选择角色" clearable />
        </n-form-item>
      </n-form>
      <template #footer>
        <div class="flex justify-end gap-2">
          <n-button @click="showModal = false">取消</n-button>
          <n-button type="primary" :loading="submitting" @click="submitForm">保存</n-button>
        </div>
      </template>
    </n-modal>

    <!-- 重置密码弹窗 -->
    <n-modal v-model:show="showReset" preset="card" title="重置密码" style="width: 420px">
      <p class="mb-2 text-body text-gray-500">为账号「{{ resetUsername }}」设置新明文密码</p>
      <n-input
        v-model:value="newPassword"
        type="password"
        show-password-on="click"
        placeholder="输入新明文密码"
      />
      <template #footer>
        <div class="flex justify-end gap-2">
          <n-button @click="showReset = false">取消</n-button>
          <n-button type="primary" :loading="resetting" @click="confirmReset">确认重置</n-button>
        </div>
      </template>
    </n-modal>
  </div>
</template>