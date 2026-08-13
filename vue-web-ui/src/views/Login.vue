<script setup lang="ts">
/**
 * 登录/注册二合一卡片页（渐变背景 + 居中卡片）。
 * - 登录态：账号 + 密码 + 图形验证码，可记住登录
 * - 注册态：账号 + 密码 + 确认密码，注册成功自动登录
 * 通过 URL 参数 ?mode=register 可直接切换到注册态。
 */
import { onMounted, reactive, ref, watch } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { createDiscreteApi } from 'naive-ui'
import type { FormInst, FormRules } from 'naive-ui'
import { useUserStore } from '@/store/user'
import { authApi } from '@sca/api'
import type { CaptchaVO } from '@sca/types'
import { PASSWORD_PATTERN, PASSWORD_RULE_MESSAGE } from '@sca/utils'
import { ImageOutline, LockClosedOutline, MoonOutline, PersonOutline, SunnyOutline } from '@/components/icons'
import { isDark, toggleTheme } from '@/hooks/useTheme'

const { message } = createDiscreteApi(['message'])

const route = useRoute()
const router = useRouter()
const userStore = useUserStore()

type Mode = 'login' | 'register'
/** 当前模式：login=登录  register=注册 */
const mode = ref<Mode>('login')
/** 图形验证码数据（登录模式加载） */
const captcha = ref<CaptchaVO | null>(null)
/** 提交中标识（防重复提交） */
const submitting = ref(false)

/** 登录表单 */
const loginForm = reactive({ account: '', password: '', captchaCode: '', rememberMe: false })
/** 注册表单 */
const registerForm = reactive({ account: '', password: '', confirmPassword: '' })

/** 注册账号规则：字母开头，后接 5-17 位字母/数字，共 6-18 位 */
const ACCOUNT_PATTERN = /^[a-zA-Z][a-zA-Z0-9]{5,17}$/
/** 密码规则：8-20 位，且大小写字母/数字/特殊符号至少三种（来自 @sca/utils validation，单一数据源） */
/** 图形验证码规则：4 位字母数字 */
const CAPTCHA_PATTERN = /^[a-zA-Z0-9]{4}$/

/** 登录表单 ref（Naive UI rules 校验用） */
const loginFormRef = ref<FormInst | null>(null)
/** 注册表单 ref */
const registerFormRef = ref<FormInst | null>(null)

/** 登录表单 Naive UI rules：6 条声明式校验 */
const loginRules: FormRules = {
  account: [
    { required: true, message: '请输入账号', trigger: 'blur' },
    { min: 3, max: 20, message: '账号长度 3-20 位', trigger: 'blur' },
    { pattern: ACCOUNT_PATTERN, message: '账号须字母开头，6-18 位字母或数字', trigger: 'blur' }
  ],
  password: [
    { required: true, message: '请输入密码', trigger: 'blur' },
    { min: 8, max: 20, message: '密码长度 8-20 位', trigger: 'blur' },
    { pattern: PASSWORD_PATTERN, message: PASSWORD_RULE_MESSAGE, trigger: 'blur' }
  ],
  captchaCode: [
    { required: true, message: '请输入验证码', trigger: 'blur' },
    { pattern: CAPTCHA_PATTERN, message: '验证码为 4 位字母或数字', trigger: 'blur' }
  ]
}

/** 注册表单 Naive UI rules：5 条声明式校验 */
const registerRules: FormRules = {
  account: [
    { required: true, message: '请输入账号', trigger: 'blur' },
    { min: 6, max: 18, message: '账号长度 6-18 位', trigger: 'blur' },
    { pattern: ACCOUNT_PATTERN, message: '账号须字母开头，6-18 位字母或数字', trigger: 'blur' }
  ],
  password: [
    { required: true, message: '请输入密码', trigger: 'blur' },
    { min: 8, max: 20, message: '密码长度 8-20 位', trigger: 'blur' },
    { pattern: PASSWORD_PATTERN, message: PASSWORD_RULE_MESSAGE, trigger: 'blur' }
  ],
  confirmPassword: [
    { required: true, message: '请再次输入密码', trigger: 'blur' },
    {
      validator: (_rule, value) => {
        if (value !== registerForm.password) {
          return new Error('两次输入的密码不一致')
        }
        return true
      },
      trigger: 'blur'
    }
  ]
}

/** 加载图形验证码：失败时置空（登录页校验会提示刷新） */
async function loadCaptcha() {
  try {
    captcha.value = await authApi.getCaptcha()
    loginForm.captchaCode = ''
  } catch (_e) {
    captcha.value = null
  }
}

/** 切换登录/注册模式：切回登录时重新加载验证码（旧验证码可能已过期） */
function switchMode(next: Mode) {
  mode.value = next
  if (next === 'login') {
    loadCaptcha()
  }
}

/** 提交登录：Naive UI rules 校验通过后调用登录接口，成功按 redirect 回跳，失败刷新验证码 */
async function submitLogin() {
  if (!captcha.value) {
    message.error('验证码加载失败，请点击图片刷新')
    return
  }
  try {
    await loginFormRef.value?.validate()
  } catch (err) {
    console.warn('登录表单校验失败:', err)
    message.error('请检查输入')
    return
  }
  submitting.value = true
  try {
    await userStore.loginByAccount({
      account: loginForm.account,
      password: loginForm.password,
      captchaKey: captcha.value.captchaKey,
      captchaCode: loginForm.captchaCode,
      rememberMe: loginForm.rememberMe
    })
    const redirect = (route.query.redirect as string) || '/'
    router.replace(redirect)
  } catch (err) {
    console.warn('登录请求失败:', err)
    // 登录失败（密码错误/验证码错误）时刷新验证码，避免用户重复输入已失效的验证码
    await loadCaptcha()
  } finally {
    submitting.value = false
  }
}

/** 提交注册：Naive UI rules 校验通过后调用注册接口，成功后进入首页 */
async function submitRegister() {
  try {
    await registerFormRef.value?.validate()
  } catch (err) {
    console.warn('注册表单校验失败:', err)
    message.error('请检查输入')
    return
  }
  submitting.value = true
  try {
    await userStore.register({
      account: registerForm.account,
      password: registerForm.password,
      confirmPassword: registerForm.confirmPassword
    })
    router.replace('/')
  } catch (err) {
    console.warn('注册请求失败:', err)
  } finally {
    submitting.value = false
  }
}

/** 支持 ?mode=register 直链进入注册态（分享注册链接场景） */
watch(
  () => route.query.mode,
  (val) => {
    if (val === 'register') {
      mode.value = 'register'
    }
  },
  { immediate: true }
)

watch(
  () => route.query.reason,
  (val) => {
    if (val === 'passwordChanged') {
      message.info('密码已修改，请重新登录')
    }
  },
  { immediate: true }
)

onMounted(() => {
  if (mode.value === 'login') {
    loadCaptcha()
  }
})
</script>

<template>
  <div class="login-page">
    <!-- 主题开关（frontend-ui-refine）：登录页无 NavBar，固定右上角悬浮入口，渐变底上用白字图标。
         浅色显月亮（切深色）、深色显太阳（切浅色），语义与 NavBar 开关一致 -->
    <n-button
      quaternary
      circle
      size="small"
      :title="isDark ? '切换到浅色' : '切换到深色'"
      class="login-theme-toggle"
      @click="toggleTheme"
    >
      <template #icon>
        <n-icon :component="isDark ? SunnyOutline : MoonOutline" :size="20" />
      </template>
    </n-button>
    <!-- A-P1-01 padding 语义化：40px → p-10（scoped 内 padding 裸值已移除） -->
    <div class="login-card p-10">
      <!-- 登录态卡片 -->
      <template v-if="mode === 'login'">
        <div class="login-title">
          <h1 class="text-display">个人博客</h1>
          <p class="text-body">登录后开启完整的博客体验</p>
        </div>
        <n-form
          label-placement="top"
          size="large"
          :model="loginForm"
          :rules="loginRules"
          ref="loginFormRef"
        >
          <n-form-item label="账号" path="account">
            <n-input
              v-model:value="loginForm.account"
              placeholder="请输入账号"
              maxlength="18"
              :input-props="{ autocomplete: 'username' }"
              @keyup.enter="submitLogin"
            >
              <template #prefix><n-icon :component="PersonOutline" /></template>
            </n-input>
          </n-form-item>
          <n-form-item label="密码" path="password">
            <n-input
              v-model:value="loginForm.password"
              type="password"
              show-password-on="click"
              placeholder="请输入密码"
              :input-props="{ autocomplete: 'current-password' }"
              @keyup.enter="submitLogin"
            >
              <template #prefix><n-icon :component="LockClosedOutline" /></template>
            </n-input>
          </n-form-item>
          <n-form-item label="验证码" path="captchaCode">
            <div class="flex w-full gap-2">
              <n-input
                v-model:value="loginForm.captchaCode"
                placeholder="请输入验证码"
                maxlength="4"
                class="flex-1"
                @keyup.enter="submitLogin"
              >
                <template #prefix><n-icon :component="ImageOutline" /></template>
              </n-input>
              <n-image
                v-if="captcha"
                :src="captcha.imageBase64"
                alt="验证码"
                preview-disabled
                class="w-24 h-10 cursor-pointer shrink-0 rounded"
                object-fit="cover"
                @click="loadCaptcha"
              />
            </div>
          </n-form-item>
          <n-form-item>
            <n-checkbox v-model:checked="loginForm.rememberMe">7 天免登录</n-checkbox>
          </n-form-item>
          <n-button type="primary" block size="large" :loading="submitting" @click="submitLogin">
            登 录
          </n-button>
        </n-form>
        <div class="login-switch">
          <n-text depth="3" class="text-body">还没有账号？</n-text>
          <n-button text type="primary" class="text-body" @click="switchMode('register')">
            立即注册
          </n-button>
        </div>
      </template>

      <!-- 注册态卡片 -->
      <template v-else>
        <div class="login-title">
          <h1 class="text-display">注册账号</h1>
          <p class="text-body">注册后开启完整的博客体验</p>
        </div>
        <n-form
          label-placement="top"
          size="large"
          :model="registerForm"
          :rules="registerRules"
          ref="registerFormRef"
        >
          <n-form-item label="账号" path="account">
            <n-input
              v-model:value="registerForm.account"
              placeholder="6-18 位，字母或数字，以字母开头"
              maxlength="18"
              :input-props="{ autocomplete: 'username' }"
              @keyup.enter="submitRegister"
            >
              <template #prefix><n-icon :component="PersonOutline" /></template>
            </n-input>
          </n-form-item>
          <n-form-item label="密码" path="password">
            <n-input
              v-model:value="registerForm.password"
              type="password"
              show-password-on="click"
              placeholder="8-32 位，含大小写字母数字特殊字符"
              :input-props="{ autocomplete: 'new-password' }"
              @keyup.enter="submitRegister"
            >
              <template #prefix><n-icon :component="LockClosedOutline" /></template>
            </n-input>
          </n-form-item>
          <n-form-item label="确认密码" path="confirmPassword">
            <n-input
              v-model:value="registerForm.confirmPassword"
              type="password"
              show-password-on="click"
              placeholder="请再次输入密码"
              :input-props="{ autocomplete: 'new-password' }"
              @keyup.enter="submitRegister"
            >
              <template #prefix><n-icon :component="LockClosedOutline" /></template>
            </n-input>
          </n-form-item>
          <n-button type="primary" block size="large" :loading="submitting" @click="submitRegister">
            注 册
          </n-button>
        </n-form>
        <div class="login-switch">
          <n-text depth="3" class="text-body">已有账号？</n-text>
          <n-button text type="primary" class="text-body" @click="switchMode('login')">
            去登录
          </n-button>
        </div>
      </template>
    </div>
  </div>
</template>

<style scoped>
.login-page {
  min-height: 100vh;
  display: flex;
  align-items: center;
  justify-content: center;
  background: linear-gradient(135deg, var(--color-login-gradient-start) 0%, var(--color-login-gradient-end) 100%);
}
.login-theme-toggle {
  /* 渐变底上悬浮：白字图标 + 轻白底，明暗两态渐变上均可辨识 */
  position: fixed;
  top: 16px;
  right: 16px;
  color: rgba(255, 255, 255, 0.9);
  background: rgba(255, 255, 255, 0.12);
  backdrop-filter: blur(4px);
}
.login-theme-toggle:hover {
  background: rgba(255, 255, 255, 0.22);
}
.login-card {
  width: 420px;
  max-width: calc(100vw - 32px);
  /* A-P1-01：padding 已语义化为模板 p-10（40px），此处不再保留裸值 */
  background: var(--color-card);
  border-radius: 12px;
  box-shadow: var(--shadow-pop);
}
.login-title {
  text-align: center;
  margin-bottom: 24px;
}
.login-title h1 {
  margin: 0;
  color: var(--color-text1);
}
.login-title p {
  margin: 6px 0 0;
  color: var(--color-text3);
}
.login-switch {
  margin-top: 16px;
  text-align: center;
}
</style>