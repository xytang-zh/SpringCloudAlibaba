import { defineConfig } from 'vite'
import vue from '@vitejs/plugin-vue'
import UnoCSS from 'unocss/vite'
import AutoImport from 'unplugin-auto-import/vite'
import Components from 'unplugin-vue-components/vite'
import { NaiveUiResolver } from 'unplugin-vue-components/resolvers'
import path from 'node:path'

export default defineConfig({
  // 插件链：Vue SFC 编译 + UnoCSS 原子样式 + API 自动导入 + Naive UI 组件自动注册
  // 生效：Vite 构建与 dev server 装配阶段｜链路：按声明顺序执行「SFC 编译 → 原子 CSS → API 自动导入 → Naive UI 组件自动注册」
  plugins: [
    vue(), // 构建期作用：将 .vue 单文件（SFC）编译为 JS 渲染函数与样式，位于插件链首位
    UnoCSS(), // 构建期作用：扫描模板/脚本中的原子类，生成对应 CSS 产物
    // 自动导入 vue/vue-router/pinia/@vueuse 的 API，组件中无需手动 import
    AutoImport({
      imports: ['vue', 'vue-router', 'pinia', '@vueuse/core'],
      dts: 'src/auto-imports.d.ts'
    }),
    // 自动注册 Naive UI 组件（按需引入），并生成组件类型声明
    Components({
      resolvers: [NaiveUiResolver()],
      dts: 'src/components.d.ts'
    })
  ],
  resolve: {
    // 生效：Vite 打包器与 TypeScript 路径解析｜链路：@/xxx → <repo>/src/xxx，组件与 import 统一用 @/ 前缀
    alias: { '@': path.resolve(__dirname, 'src') }
  },
  server: {
    port: 5173,
    host: '0.0.0.0',
    proxy: {
      // 生效：Vite dev server 中间件（http-proxy）｜链路：当 request.ts 的 VITE_API_BASE_URL 为空时，
      // 前端请求走同源 /api，由 dev server 转发到网关 8080（changeOrigin 改写 Host），解决开发跨域；
      // 注意：生产构建（vite build）不带此代理，必须由 .env.production 注入 VITE_API_BASE_URL 指向真实网关
      '/api': {
        target: 'http://localhost:8080',
        changeOrigin: true
      }
    }
  },
  build: {
    target: 'es2022',
    sourcemap: false
  }
})
