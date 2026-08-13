<script setup lang="ts">
/**
 * 404 页面：兜底路由未匹配到时渲染（替代原 redirect:'/' 造成的重定向死循环）。
 * - 风格对齐 PublicLayout 公开页单栏卡片（路由 '/' 已把 NotFound 包在 PublicLayout 外层面板内）
 * - 提供返回首页按钮，5 秒后自动 router.replace('/') 跳转（不产生历史记录，防后退死循环）
 */
import { onMounted, onUnmounted, ref } from 'vue'
import { useRouter } from 'vue-router'
import { navigateBack } from '@/utils/navigation'

const router = useRouter()
const countdown = ref(5)
let timer: number | null = null

/** 用户主动点击返回首页（立即跳转） */
function goHome(e?: MouseEvent) {
  if (e) e.preventDefault()
  if (timer) {
    clearInterval(timer)
    timer = null
  }
  router.replace('/')
}

/** 倒计时：每秒 -1，0 时自动 replace 首页（避免后退后回到 404 死循环） */
onMounted(() => {
  timer = window.setInterval(() => {
    countdown.value -= 1
    if (countdown.value <= 0) {
      goHome()
    }
  }, 1000)
})

onUnmounted(() => {
  if (timer) clearInterval(timer)
  timer = null
})
</script>

<template>
  <!-- A-P2-02 空态语义化：原 padding 档位 → blank-page（页面级空态档），保留居中/间距修饰 -->
  <div class="w-full blank-page justify-center gap-4">
    <!-- 大号 404 标题（品牌色 + 粗体） -->
    <div class="text-display-xl font-bold text-brand select-none">404</div>

    <!-- 文案 -->
    <p class="text-body text-text2 text-center max-w-md leading-relaxed">
      页面不存在或已被移动。你可以返回首页继续浏览，
      <span class="text-text3">或等待 <span class="font-semibold text-text1">{{ countdown }}</span> 秒后自动跳转。</span>
    </p>

    <!-- 操作按钮：返回首页 -->
    <div class="pt-2 flex items-center gap-3">
      <n-button type="primary" size="medium" @click="goHome">
        <template #icon>
          <n-icon><component :is="ArrowLeftIcon" /></n-icon>
        </template>
        返回首页
      </n-button>
      <n-button size="medium" @click="navigateBack(router, '/')">返回上一页</n-button>
    </div>
  </div>
</template>

<script lang="ts">
/**
 * 兜底图标：ArrowLeft16（来自 @vicons 组件是否存在未知，不存在就降级内联 SVG，
 * 避免引入新 npm 包（符合 B-P0-01 技术要求 L533 「不引入任何新增 npm 包」）。
 */
import { h, type Component } from 'vue'

const ArrowLeftIcon: Component = {
  render() {
    return h(
      'svg',
      {
        xmlns: 'http://www.w3.org/2000/svg',
        width: '16',
        height: '16',
        viewBox: '0 0 24 24',
        fill: 'none',
        stroke: 'currentColor',
        'stroke-width': '2',
        'stroke-linecap': 'round',
        'stroke-linejoin': 'round'
      },
      [h('line', { x1: '19', y1: '12', x2: '5', y2: '12' }), h('polyline', { points: '12 19 5 12 12 5' })]
    )
  }
}
</script>
