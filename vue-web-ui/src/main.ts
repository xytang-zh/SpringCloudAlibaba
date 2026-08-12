import { createApp } from 'vue'
import { createPinia } from 'pinia'
import App from './App.vue'
import router, { ensureDynamicRoutes } from './router'
import { getToken } from '@sca/utils'
import { registerMessageHandler, registerRedirectHandler } from '@sca/api'
import { createDiscreteApi } from 'naive-ui'
import { useUserStore } from '@/store/user'
import type { UserInfoVO } from '@sca/types'
import 'uno.css'
import '@/assets/global.css'

const { message } = createDiscreteApi(['message'])

registerMessageHandler((content, type = 'error') => {
  if (type === 'info') {
    message.info(content)
  } else if (type === 'warning') {
    message.warning(content)
  } else {
    message.error(content)
  }
})

registerRedirectHandler((path) => {
  router.push(path)
})

const app = createApp(App)
app.use(createPinia())
app.use(router)
app.mount('#app')

if (getToken()) {
  ensureDynamicRoutes()
}

window.addEventListener('storage', (e: StorageEvent) => {
  const userStore = useUserStore()
  if (e.key === 'access_token') {
    userStore.setToken(e.newValue ?? null)
  } else if (e.key === 'refresh_token') {
    userStore.setRefreshToken(e.newValue ?? null)
  } else if (e.key === 'user_info') {
    try {
      const parsed = e.newValue ? (JSON.parse(e.newValue) as UserInfoVO) : null
      userStore.setUserInfo(parsed)
    } catch (err) {
      console.warn('storage 事件 user_info JSON 解析失败:', err)
      userStore.setUserInfo(null)
    }
  }
  if (userStore.token) {
    ensureDynamicRoutes()
  }
})

window.addEventListener('auth:logout', () => {
  const userStore = useUserStore()
  userStore.reset()
})
