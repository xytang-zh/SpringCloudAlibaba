/**
 * 全站功能图标统一出口（xicons / @vicons/ionicons5）。
 * @description 页面与组件一律从这里导入图标，禁止在 .vue 中散落 import '@vicons/ionicons5'。
 * 菜单/导航图标另经 icon-map.ts 按 key 映射（数据驱动），本文件仅承载页面内功能图标。
 */
export {
  // 顶栏/导航
  Menu,
  MenuOutline,
  Add,
  Notifications,
  Search,
  // 主题切换（明暗两态的图标语义随当前主题翻转：浅色显月亮=切深色，深色显太阳=切浅色）
  MoonOutline,
  SunnyOutline,
  // 文章卡片/详情互动
  TimeOutline,
  EyeOutline,
  ThumbsUpOutline,
  ThumbsUp,
  StarOutline,
  Star,
  ChatbubbleOutline,
  TrashOutline,
  // 登录/资料
  PersonOutline,
  LockClosedOutline,
  ImageOutline
} from '@vicons/ionicons5'