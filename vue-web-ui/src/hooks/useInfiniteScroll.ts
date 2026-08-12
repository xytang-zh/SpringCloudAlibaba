import { onBeforeUnmount, onMounted, ref, type Ref } from 'vue'
import type { PageResult } from '@sca/types'

/** 无限滚动分页拉取函数：给定页码与每页条数，返回分页数据 */
export type InfiniteScrollFetcher<T> = (page: number, pageSize: number) => Promise<PageResult<T>>

/** useInfiniteScroll 选项 */
export interface UseInfiniteScrollOptions {
  /** 每页条数（默认 10） */
  pageSize?: number
  /** 滚动容器 ref（缺省监听 window 滚动） */
  container?: Ref<HTMLElement | null>
  /** 触底阈值（px，距底部小于该值触发加载，默认 300） */
  threshold?: number
}

/**
 * 无限滚动组合式函数：监听滚动容器接近底部时自动加载下一页并追加到列表。
 * @param fetchPage 分页拉取函数（页码从 1 开始）
 * @param options 配置项
 * @returns 列表/总数/加载态/是否还有更多/加载/重置
 */
export function useInfiniteScroll<T>(
  fetchPage: InfiniteScrollFetcher<T>,
  options: UseInfiniteScrollOptions = {}
) {
  /** 已加载的文章列表（追加式） */
  const list = ref<T[]>([])
  /** 数据总数（分页返回，用于判断是否还有更多） */
  const total = ref(0)
  /** 加载中标识（防并发加载） */
  const loading = ref(false)
  /** 是否还有更多数据（list 已满 total 时置 false） */
  const hasMore = ref(true)
  /** 当前页码（从 1 开始，加载成功后再 +1） */
  const page = ref(1)
  /** 每页条数 */
  const pageSize = options.pageSize ?? 10

  /**
   * 加载下一页并追加到列表；加载中或无更多时直接返回。
   * 并发安全：loading 锁 + hasMore 双守卫，滚动事件高频触发也不会重复请求。
   */
  async function loadMore() {
    if (loading.value || !hasMore.value) {
      return
    }
    loading.value = true
    try {
      const data = await fetchPage(page.value, pageSize)
      list.value = [...list.value, ...data.records] as T[]
      total.value = data.total
      hasMore.value = list.value.length < data.total
      page.value += 1
    } finally {
      loading.value = false
    }
  }

  /** 重置为初始状态（排序/关键词变化时调用，随后手动 loadMore 重新加载） */
  function reset() {
    list.value = []
    total.value = 0
    hasMore.value = true
    page.value = 1
  }

  /** 滚动监听：距容器底部小于阈值时触发加载 */
  function onScroll() {
    const el = options.container?.value
    const scrollHeight = el ? el.scrollHeight : document.documentElement.scrollHeight
    const scrollTop = el ? el.scrollTop : window.scrollY
    const clientHeight = el ? el.clientHeight : window.innerHeight
    // 阈值 300px：提前触发加载，给网络请求留出时间，减少触底等待感
    const threshold = options.threshold ?? 300
    if (scrollHeight - scrollTop - clientHeight < threshold) {
      loadMore()
    }
  }

  onMounted(() => {
    const target: Element | Window = options.container?.value ?? window
    target.addEventListener('scroll', onScroll, { passive: true })
    loadMore()
  })

  onBeforeUnmount(() => {
    const target: Element | Window = options.container?.value ?? window
    target.removeEventListener('scroll', onScroll)
  })

  return { list, total, loading, hasMore, loadMore, reset }
}