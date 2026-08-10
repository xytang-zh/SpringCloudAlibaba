<template>
  <div class="h-screen flex flex-col bg-gray-50 p-2.5 gap-2.5 overflow-hidden">
    <!-- 顶栏（全站统一卡片，固定高度不参与滚动） -->
    <n-card>
      <NavBar class="shrink-0" />
    </n-card>

    <!-- 主体：左侧菜单卡片 + 右侧内容卡片（卡片间 10px 间距，左右各自独立垂直滚动） -->
    <div class="flex flex-1 min-h-0 gap-2.5">
      <n-card>
        <aside class="w-52 shrink-0 bg-white rounded-lg border border-gray-200 shadow-sm py-4 flex flex-col min-h-0">
          <div class="flex-1 overflow-y-auto">
            <SideMenu :menus="userStore.menus" />
          </div>
          <div class="px-4 py-3 border-t border-gray-100">
            <n-text depth="3" class="text-xs block mb-2 truncate">
              {{ userStore.userInfo?.nickname ?? userStore.userInfo?.username }}
            </n-text>
            <n-button size="small" block @click="handleLogout">退出登录</n-button>
          </div>
        </aside>
      </n-card>

      <n-card>
        <main class="flex-1 min-w-0 flex flex-col overflow-y-auto">

          <!-- 面包屑（目录/菜单两级，卡片外层导航） -->
          <BreadcrumbBar class="shrink-0" />

          <!-- 普通页面：统一卡片承载内容（宽度 max-w-6xl 居中，高度填满剩余可视区避免空荡）；
             撰写文章/草稿箱（meta.noCard）例外，保持宽幅布局 -->
          <n-card v-if="!route.meta.noCard" class="max-w-6xl w-full mx-auto flex-1 min-h-0" :bordered="true">
            <router-view />
          </n-card>
          <router-view v-else />
        </main>
      </n-card>
    </div>
  </div>
</template>
<script setup lang="ts">
/**
 * 个人主页布局：顶栏（NavBar）+ 左侧分组菜单 + 右侧内容（三段式固定布局）。
 * - 三段式：顶栏固定高度、左侧菜单固定显示、右侧内容区独立垂直滚动（左右互不联动）
 * - 右侧内容区左上角展示面包屑（目录/菜单两级，BreadcrumbBar）
 * - 左侧菜单由后端 /menus/my 返回的菜单树驱动（userStore.menus，两级分组）
 * - 侧栏底部保留当前用户昵称与退出登录入口
 */
import NavBar from '@/components/NavBar.vue'
import SideMenu from '@/components/SideMenu.vue'
import BreadcrumbBar from '@/components/BreadcrumbBar.vue'
import { useRoute } from 'vue-router'
import { useUserStore } from '@/store/user'

const route = useRoute()
const userStore = useUserStore()

/** 退出登录并返回首页 */
async function handleLogout() {
  await userStore.logout()
  window.location.href = '/'
}
</script>
<style scoped lang="scss"></style>