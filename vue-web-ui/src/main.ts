import { createApp } from 'vue'
import { createPinia } from 'pinia'
import App from './App.vue'
import router, { ensureDynamicRoutes } from './router'
import { getToken } from '@sca/utils'
import { registerMessageHandler, registerRedirectHandler } from '@sca/api'
import { createDiscreteApi } from 'naive-ui'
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

/** B-P0-05 注入 SPA 跳转回调：会话过期登录跳转走 router.push，保留 Pinia/滚动/半填表单状态 */
registerRedirectHandler((path) => {
  router.push(path)
})

const app = createApp(App)
app.use(createPinia())
app.use(router)
app.mount('#app')

// 已登录则预注册 /home 个人主页动态路由：避免首次点击 /home/* 入口（头像/写文章加号/
// 我的主页/我的关注/我的收藏）时，因动态路由未注册命中兜底重定向，被 vue-router 判定为
// 重复导航短路（守卫不执行）而无反应。异步执行，不阻塞首屏渲染。
if (getToken()) {
  ensureDynamicRoutes()
}
