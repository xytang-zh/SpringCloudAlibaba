import { h } from 'vue'
import {
  HomeOutline,
  AlbumsOutline,
  PeopleOutline,
  StarOutline,
  TimeOutline,
  PersonOutline,
  LockClosedOutline,
  DocumentTextOutline,
  CreateOutline,
  ThumbsUpOutline,
  ChatbubbleOutline,
  GridOutline,
  PersonAddOutline,
  ReaderOutline,
  CheckmarkDoneOutline,
  BarChartOutline,
  PulseOutline
} from '@vicons/ionicons5'

/**
 * 菜单图标映射：菜单数据（constants/menu.ts）中的 icon 字符串 key → Naive UI 图标 VNode。
 * @description SideMenu 与 DashboardLayout 共用，图标 key 与菜单数据一一对应。
 */
export const iconMap: Record<string, ReturnType<typeof h>> = {
  home: h(HomeOutline),
  subscriptions: h(AlbumsOutline),
  follows: h(PeopleOutline),
  favorites: h(StarOutline),
  history: h(TimeOutline),
  person: h(PersonOutline),
  lock: h(LockClosedOutline),
  document: h(DocumentTextOutline),
  create: h(CreateOutline),
  edit: h(CreateOutline),
  'thumbs-up': h(ThumbsUpOutline),
  chatbubble: h(ChatbubbleOutline),
  grid: h(GridOutline),
  'user-manage': h(PersonAddOutline),
  audit: h(ReaderOutline),
  'comment-audit': h(CheckmarkDoneOutline),
  stats: h(BarChartOutline),
  monitor: h(PulseOutline)
}

/** 根据 icon key 取图标 VNode（未命中返回 undefined） */
export function getIcon(key: string): ReturnType<typeof h> | undefined {
  return iconMap[key]
}