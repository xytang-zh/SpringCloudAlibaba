<template>
  <div class="h-screen flex flex-col bg-page p-2.5 gap-2.5 overflow-hidden">
    <!-- 顶栏（全站统一：NavBar 组件已自带卡片样式，直接呈现，不再外包 n-card 避免双重边框/内边距） -->
    <NavBar class="shrink-0" />

    <!-- 主体：左菜单卡片 + 右内容卡片（卡片间 10px 间距，左右各自独立垂直滚动） -->
    <div class="flex flex-1 min-h-0 gap-2.5">
      <!-- 左菜单卡片：n-card 承载侧栏（圆角/边框经主题统一，阴影走 shadow-card token） -->
      <n-card
        class="w-52 shrink-0 min-h-0 flex flex-col overflow-hidden card"
        :bordered="true"
        :content-style="{ padding: '0', display: 'flex', flexDirection: 'column', flex: '1' }"
      >
        <div class="flex-1 overflow-y-auto py-2">
          <SideMenu :menus="userStore.menus" />
        </div>
        <div class="shrink-0 px-4 py-3 border-t border-neutral">
          <n-text depth="3" class="text-xs block mb-2 truncate">
            {{ userStore.userInfo?.nickname ?? userStore.userInfo?.username }}
          </n-text>
          <n-button size="small" block @click="handleLogout">退出登录</n-button>
        </div>
      </n-card>

      <!-- 右内容卡片（面板级卡片：无边框、去默认内边距，由内部 main 统一控制留白） -->
      <n-card
        class="flex-1 min-w-0 card"
        :bordered="false"
        :content-style="{ padding: '0', height: '100%' }"
      >
        <main class="h-full flex flex-col overflow-y-auto">
          <!-- 面包屑（目录/菜单两级，面板内导航层） -->
          <div class="shrink-0 px-5 pt-4">
            <BreadcrumbBar />
          </div>

          <!-- 页面内容：普通页面统一卡片承载（宽度撑满父容器，高度填满剩余可视区避免空荡）；
              撰写文章/草稿箱（meta.noCard）例外，保持宽幅布局 -->
          <div class="flex-1 min-h-0 flex flex-col px-5 pt-3 pb-5">
            <n-card v-if="!route.meta.noCard" class="w-full flex-1 min-h-0 rounded-lg" :bordered="true">
              <router-view />
            </n-card>
            <router-view v-else />
          </div>
        </main>
      </n-card>
    </div>
  </div>
</template>
<script setup lang="ts">
/**
 * 个人主页布局：顶栏（NavBar）+ 左侧分组菜单 + 右侧内容（三段式固定布局，全站卡片风格）。
 * - 三段式：顶栏固定高度、左侧菜单固定显示、右侧内容区独立垂直滚动（左右互不联动）
 * - 卡片化：NavBar 与 aside 组件本身已卡片化（白底圆角边框阴影），直接呈现；
 *   右侧内容区为面板级 n-card（bordered=false + 去默认内边距），内部统一 20px 留白
 * - 右侧面板内：面包屑（导航层）+ 普通页面统一 n-card 承载（max-w-6xl 居中），
 *   撰写文章/草稿箱（meta.noCard）保持宽幅
 * - 左侧菜单由后端 /menus/my 返回的菜单树驱动（userStore.menus，两级分组）
 * - 侧栏底部保留当前用户昵称与退出登录入口
 */
import NavBar from '@/components/NavBar.vue'
import SideMenu from '@/components/SideMenu.vue'
import BreadcrumbBar from '@/components/BreadcrumbBar.vue'
import { useRoute, useRouter } from 'vue-router'
import { useUserStore } from '@/store/user'

const route = useRoute()
const router = useRouter()
const userStore = useUserStore()

/** 退出登录并返回首页 */
async function handleLogout() {
  await userStore.logout()
  router.push('/')
  // 滚动归零：SPA 路由切换不自动重置滚动位置，手动回顶避免新页面停留在旧滚动位置
  window.scrollTo(0, 0)
}
</script>