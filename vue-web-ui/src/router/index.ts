import { createRouter, createWebHistory, type RouteRecordRaw } from 'vue-router'
import { getToken } from '@sca/utils'
import type { MenuVO } from '@sca/types'

/**
 * 路由表（CSDN 风格单栏，个人主页采用动态路由）：
 * - 公开单栏页（PublicLayout：顶栏 + 内容）：首页/搜索
 * - 独立布局页（PublicLayout 内，保留顶栏）：详情/作者主页
 * - 登录页独立布局
 * - 个人主页（DashboardLayout，requiresAuth）为动态路由：登录后按 /menus/my 返回的菜单树
 *   addRoute 注册为 /home 前缀，未分配的角色无法访问对应页面
 * - 关注/收藏/历史已收敛到个人主页（/home/follows 等），不再提供公开路由
 * 页面组件一律懒加载（() => import），保证首屏只加载所需 chunk。
 */
const routes: RouteRecordRaw[] = [
  // ============ 公开布局：博客前台（单栏），游客可访问 ============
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
        path: 'search',
        name: 'Search',
        component: () => import('@/views/Search.vue'),
        meta: { title: '搜索' }
      },
      // ============ 独立布局页：保留顶栏 ============
      {
        path: 'articles/:id',
        name: 'ArticleDetail',
        component: () => import('@/views/ArticleDetail.vue'),
        // hideFooter：详情页为固定视口布局（整页禁滚），PublicLayout 据此隐藏页脚；其他公开页不设该标记
        meta: { title: '文章详情', hideFooter: true }
      },
      {
        path: 'users/:id',
        name: 'AuthorProfile',
        component: () => import('@/views/users/AuthorProfile.vue'),
        meta: { title: '作者主页' }
      },
      {
        path: 'messages',
        name: 'Messages',
        component: () => import('@/views/Messages.vue'),
        meta: {
          title: '消息中心',
          requiresAuth: true
        }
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
  // ============ 兜底路由：未匹配路径渲染 404（B-P0-01：替代原 redirect '/' 造成死循环） ============
  {
    path: '/:pathMatch(.*)*',
    name: 'NotFound',
    component: () => import('@/views/NotFound.vue'),
    meta: { title: '页面未找到' }
  }
]

/** 路由实例：HTML5 History 模式，路由切换时滚动回顶部 */
const router = createRouter({
  history: createWebHistory(),
  routes,
  scrollBehavior: () => ({ top: 0 })
})

/**
 * 个人主页视图组件懒加载映射（import.meta.glob 静态收集 views 下所有业务域页面，
 * 供动态路由按后端菜单的 component 字段（如 home/Profile）懒加载对应组件）。
 */
const serviceViewLoaders = import.meta.glob('../views/**/*.vue')

/**
 * 按菜单 component 字段返回懒加载函数。
 * @param component 后端菜单的组件路径（如 home/Profile）
 * @returns 懒加载组件；未命中时回退到个人资料页，避免动态路由指向不存在组件
 */
function lazyServiceView(component: string) {
  const viewKey = `../views/${component}.vue`
  const loader = serviceViewLoaders[viewKey]
  return loader ?? (() => import('@/views/home/Profile.vue'))
}

/**
 * 由后端菜单完整 path 生成个人中心路由名（PascalCase 层级前缀）。
 * @example /home/profile → HomeProfile; /home/favorites → HomeFavorites
 * @note 去掉 /home 命名空间前缀，各段大写首字母后拼接，保证 name 唯一且可读
 *       （对齐企业级 Route Name 规范：PascalCase，不以连字符拼接）。
 */
function toRouteName(path: string): string {
  const seg = path
    .replace(/^\/+/, '')
    .replace(/^home\/?/i, '')
    .split(/[/-]+/)
    .filter(Boolean)
    .map((part) => part.charAt(0).toUpperCase() + part.slice(1))
    .join('')
  return seg ? `Home${seg}` : 'HomeCenter'
}

/**
 * 从个人主页菜单树中提取叶子菜单（menuType='MENU'），生成 /home 子路由。
 * 目录（menuType='DIRECTORY'）仅作为分组渲染，不生成路由。
 */
function buildDashboardChildren(menus: MenuVO[]): RouteRecordRaw[] {
  const children: RouteRecordRaw[] = []
  // 编辑器类页面：不套统一卡片，保持宽幅（对应 DashboardLayout 的 meta.noCard 判断）
  const noCardComponents = new Set(['article/Write', 'article/Drafts'])
  const walk = (nodes: MenuVO[]): void => {
    for (const node of nodes) {
      if (node.menuType === 'MENU' && node.component && node.path) {
        children.push({
          // 后端 path 为完整 /home/xxx，作为父路由子路由取相对部分
          path: node.path.replace(/^\/home\/?/, ''),
          name: toRouteName(node.path),
          component: lazyServiceView(node.component),
          meta: {
            title: node.menuName,
            requiresAuth: true,
            noCard: noCardComponents.has(node.component)
          }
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
 * /home/profile 兜底静态子路由：当 /menus/my 返回空列表或菜单拉取失败时，
 * 保证「个人资料页」仍可访问，避免 /home/* 全部命中 NotFound（B-P0-02 防死循环兜底）。
 * HomeProfileFallback 命名与正常 profile 路径的 name 区分，确保冲突时 addRoute 不覆盖。
 */
const profileFallbackRoute: RouteRecordRaw = {
  path: 'profile',
  name: 'HomeProfileFallback',
  component: lazyServiceView('home/Profile'),
  meta: {
    title: '个人资料',
    requiresAuth: true,
    noCard: false
  }
}

/**
 * ensureDynamicRoutes 连续失败标记：首次失败后不再调 fetchMenus，防止循环打接口
 *（B-P0-02：/menus/my 挂时反复刷新 → 调一次失败 → 兜底 → 成功 hasRoute 后清零）
 */
let _dynRouteFailOnce = false

/**
 * 确保个人主页动态路由已注册（幂等）：
 * 未注册时拉取当前用户菜单树并 addRoute 注入 /home 父路由与其子路由。
 * 路由 name 用 HomeCenter，避开公开首页已占用的 Home。
 *
 * B-P0-02 兜底策略：
 * 1. fetchMenus 抛错 / 返回空 / 构建 children 为空：强制挂 profileFallbackRoute
 * 2. 成功后清零 _dynRouteFailOnce，下次再注册（hasRoute= true 会直接 return 幂等跳过）
 */
export async function ensureDynamicRoutes() {
  if (router.hasRoute('HomeCenter')) {
    return
  }
  const { useUserStore } = await import('@/store/user')
  const userStore = useUserStore()
  let children: RouteRecordRaw[] = []
  let fetchOk = false
  if (!_dynRouteFailOnce && userStore.menus.length === 0) {
    try {
      await userStore.fetchMenus()
      fetchOk = true
    } catch (err) {
      // B-P0-02：菜单拉取失败标记 _dynRouteFailOnce 防循环；console.warn 留排查线索
      _dynRouteFailOnce = true
      console.warn('[router] 拉取个人主页菜单失败，降级到兜底子路由（profile 兜底）: menus_error=1 err=', err)
    }
  } else if (userStore.menus.length > 0) {
    // 菜单已在 store 中（Pinia 持久化或已拉过），直接使用
    fetchOk = true
  }
  if (fetchOk) {
    children = buildDashboardChildren(userStore.menus)
    if (children.length === 0) {
      console.warn('[router] 菜单拉取成功但为空（新用户/无角色），降级挂载 profile 兜底子路由')
      children = [profileFallbackRoute]
    }
    // 成功路径清零失败标记（下次万一登出换角色可重新注册）
    _dynRouteFailOnce = false
  } else {
    // fetchMenus 抛错 → 兜底挂 profile fallback 唯一子路由
    children = [profileFallbackRoute]
  }
  router.addRoute({
    path: '/home',
    name: 'HomeCenter',
    component: () => import('@/layouts/DashboardLayout.vue'),
    meta: { requiresAuth: true },
    redirect: '/home/profile',
    children
  })
}

/**
 * 全局前置守卫：按「登录态 → 动态路由 → 角色」三级拦截。
 * - 进受保护页（requiresAuth）但无 Token → 跳登录页并携带 redirect 便于登录后回跳
 * - 进入个人主页（/home）时确保动态路由已注册（登录后首次进入才注册），
 *   未分配菜单的角色不会注册对应路由，直接输 URL 会命中 NotFound 渲染（不再 redirect '/'
 *   B-P0-01 兜底策略：守卫二次匹配 replace true，避免 redirectedFrom 与历史冲突）
 * - 公开页（首页/搜索/详情/作者主页）无 requiresAuth，游客直接可达
 */
router.beforeEach(async (to) => {
  document.title = to.meta.title ? `${to.meta.title} - Sca 博客` : 'Sca 博客'

  // 1. 登录态拦截：未登录访问受保护页一律重定向登录页（双保险：meta.requiresAuth || /messages* 路径前缀）
  if ((to.meta.requiresAuth || to.path.startsWith('/messages')) && !getToken()) {
    return { path: '/login', query: { redirect: to.fullPath } }
  }

  // 2. 进入个人主页前确保动态路由已注册（登录后首次进入才注册）
  //    B-P0-01 守卫二次匹配：originalPath 优先取 redirectedFrom 还原（兜底路由不再 redirect 到 '/'）
  const originalPath = to.redirectedFrom?.path ?? to.path
  const originalFullPath = to.redirectedFrom?.fullPath ?? to.fullPath
  // /home 前缀且 /home 的父路由 HomeCenter 还没注册 → 先注册再 replace 重新匹配
  if (getToken() && originalPath.startsWith('/home') && !router.hasRoute('HomeCenter')) {
    try {
      await ensureDynamicRoutes()
    } catch (err) {
      // 极端兜底：ensureDynamicRoutes 内部异常（预注册未覆盖的边界），降级到登录页
      console.error('[router] 动态路由注册失败，跳转登录页：', err)
      return { path: '/login', query: { redirect: originalFullPath } }
    }
    // replace true: 避免浏览器历史产生「/ → /home/xxx」两条（后退不再回到 NotFound/首页，防死循环）
    return { path: originalPath, query: to.query, hash: to.hash, replace: true }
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
      return { path: '/home/profile' }
    }
  }

  return true
})

export default router
