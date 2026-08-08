import { createRouter, createWebHistory, type RouteRecordRaw } from 'vue-router'
import { getToken } from '@sca/utils'
import type { MenuVO } from '@sca/types'

/**
 * 路由表（CSDN 风格重构后，个人主页采用动态路由）：
 * - 公开两栏页（PublicLayout：顶栏 + 左侧菜单 + 内容）：首页/订阅/关注/收藏/历史/搜索
 * - 独立布局页（PublicLayout 内，meta.showSideMenu=false 隐藏左侧菜单，保留顶栏）：详情/作者主页/消息/私信
 * - 登录页独立布局
 * - 个人主页（DashboardLayout，requiresAuth）为动态路由：登录后按 /menus/my 返回的菜单树
 *   addRoute 注册，未分配的角色无法访问对应页面
 * 页面组件一律懒加载（() => import），保证首屏只加载所需 chunk。
 */
const routes: RouteRecordRaw[] = [
  // ============ 公开布局：博客前台（两栏），游客可访问 ============
  {
    path: '/',
    component: () => import('@/layouts/PublicLayout.vue'),
    children: [
      {
        path: '',
        name: 'Home',
        component: () => import('@/views/Home.vue'),
        meta: { title: '首页' }
      },
      {
        path: 'subscriptions',
        name: 'Subscriptions',
        component: () => import('@/views/Subscriptions.vue'),
        meta: { title: '订阅' }
      },
      {
        path: 'follows',
        name: 'Follows',
        component: () => import('@/views/Follows.vue'),
        meta: { title: '关注' }
      },
      {
        path: 'favorites',
        name: 'Favorites',
        component: () => import('@/views/Favorites.vue'),
        meta: { title: '收藏' }
      },
      {
        path: 'history',
        name: 'History',
        component: () => import('@/views/History.vue'),
        meta: { title: '历史' }
      },
      {
        path: 'search',
        name: 'Search',
        component: () => import('@/views/Search.vue'),
        meta: { title: '搜索' }
      },
      // ============ 独立布局页：保留顶栏，隐藏公开左侧菜单 ============
      {
        path: 'articles/:id',
        name: 'ArticleDetail',
        component: () => import('@/views/ArticleDetail.vue'),
        meta: { title: '文章详情', showSideMenu: false }
      },
      {
        path: 'users/:id',
        name: 'AuthorProfile',
        component: () => import('@/views/users/AuthorProfile.vue'),
        meta: { title: '作者主页', showSideMenu: false }
      },
      {
        path: 'messages',
        name: 'Messages',
        component: () => import('@/views/Messages.vue'),
        meta: { title: '消息通知', showSideMenu: false }
      },
      {
        path: 'chats',
        name: 'Chats',
        component: () => import('@/views/Chats.vue'),
        meta: { title: '私信', showSideMenu: false }
      }
    ]
  },
  // ============ 登录/注册页 ============
  {
    path: '/login',
    name: 'Login',
    component: () => import('@/views/Login.vue'),
    meta: { title: '登录' }
  },
  // ============ 兜底路由：未匹配路径重定向首页 ============
  {
    path: '/:pathMatch(.*)*',
    name: 'NotFound',
    redirect: '/'
  }
]

/** 路由实例：HTML5 History 模式，路由切换时滚动回顶部 */
const router = createRouter({
  history: createWebHistory(),
  routes,
  scrollBehavior: () => ({ top: 0 })
})

/**
 * 个人主页视图组件懒加载映射（import.meta.glob 静态收集 dashboard 下所有页面，
 * 供动态路由按后端菜单的 component 字段（如 dashboard/Profile）懒加载对应组件）。
 */
const dashboardViews = import.meta.glob('../views/dashboard/*.vue')

/**
 * 按菜单 component 字段返回懒加载函数。
 * @param component 后端菜单的组件路径（如 dashboard/Profile）
 * @returns 懒加载组件；未命中时回退到个人资料页，避免动态路由指向不存在组件
 */
function lazyDashboardView(component: string) {
  const viewKey = `../views/${component}.vue`
  const loader = dashboardViews[viewKey]
  return loader ?? (() => import('@/views/dashboard/Profile.vue'))
}

/** 由路由 path 生成唯一路由名（如 /dashboard/profile → Dashboard-profile） */
function toRouteName(path: string): string {
  const seg = path.replace(/^\/+/, '').replace(/\/+/g, '-')
  return `Dashboard-${seg}`
}

/**
 * 从个人主页菜单树中提取叶子菜单（menu_type=2），生成 dashboard 子路由。
 * 目录（menu_type=1）仅作为分组渲染，不生成路由。
 */
function buildDashboardChildren(menus: MenuVO[]): RouteRecordRaw[] {
  const children: RouteRecordRaw[] = []
  const walk = (nodes: MenuVO[]): void => {
    for (const node of nodes) {
      if (node.menuType === 2 && node.component && node.path) {
        children.push({
          // 后端 path 为完整 /dashboard/xxx，作为父路由子路由取相对部分
          path: node.path.replace(/^\/dashboard\/?/, ''),
          name: toRouteName(node.path),
          component: lazyDashboardView(node.component),
          meta: { title: node.menuName, requiresAuth: true }
        })
      }
      if (node.children?.length) {
        walk(node.children)
      }
    }
  }
  walk(menus)
  return children
}

/**
 * 确保个人主页动态路由已注册（幂等）：
 * 未注册时拉取当前用户菜单树并 addRoute 注入 dashboard 父路由与其子路由。
 */
async function ensureDynamicRoutes() {
  if (router.hasRoute('Dashboard')) {
    return
  }
  const { useUserStore } = await import('@/store/user')
  const userStore = useUserStore()
  if (userStore.menus.length === 0) {
    await userStore.fetchMenus()
  }
  router.addRoute({
    path: '/dashboard',
    name: 'Dashboard',
    component: () => import('@/layouts/DashboardLayout.vue'),
    meta: { requiresAuth: true },
    redirect: '/dashboard/profile',
    children: buildDashboardChildren(userStore.menus)
  })
}

/**
 * 全局前置守卫：按「登录态 → 动态路由 → 角色」三级拦截。
 * - 进受保护页（requiresAuth）但无 Token → 跳登录页并携带 redirect 便于登录后回跳
 * - 进入个人主页（/dashboard）时确保动态路由已注册（登录后首次进入才注册），
 *   未分配菜单的角色不会注册对应路由，直接输 URL 会命中兜底重定向
 * - 公开菜单页（首页/订阅/关注/收藏/历史/搜索）无 requiresAuth，游客直接可达
 */
router.beforeEach(async (to) => {
  document.title = to.meta.title ? `${to.meta.title} - Sca 博客` : 'Sca 博客'

  // 1. 登录态拦截：未登录访问受保护页一律重定向登录页
  if (to.meta.requiresAuth && !getToken()) {
    return { path: '/login', query: { redirect: to.fullPath } }
  }

  // 2. 进入个人主页前确保动态路由已注册（登录后首次进入才注册）
  if (getToken() && to.path.startsWith('/dashboard') && !router.hasRoute('Dashboard')) {
    await ensureDynamicRoutes()
    // 动态路由刚注册，重新导航一次让新路由生效
    return to.fullPath
  }

  // 3. 角色拦截：带 meta.roles 的页面（存量静态路由）校验用户角色
  if (to.meta.roles) {
    const roles = to.meta.roles as string[]
    const { useUserStore } = await import('@/store/user')
    const userStore = useUserStore()
    // 用户信息未加载过则拉取；拉取失败视为登录态失效，清空并回登录页
    if (!userStore.userInfo) {
      try {
        await userStore.fetchUserInfo()
      } catch {
        userStore.reset()
        return { path: '/login', query: { redirect: to.fullPath } }
      }
    }
    const hasRole = userStore.roles.some((r) => roles.includes(r))
    if (!hasRole) {
      // 无权限：回退到个人资料页，避免停留在无权限页面
      return { path: '/dashboard/profile' }
    }
  }

  return true
})

export default router