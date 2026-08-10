import { defineConfig } from 'vitest/config'

// Vitest 配置（packages/api 单测）：happy-dom 模拟 DOM 环境，globals 免显式 import describe/it
export default defineConfig({
  test: {
    environment: 'happy-dom',
    globals: true
  }
})
