<script setup lang="ts">
/**
 * 文章详情页：标题/元信息 + Markdown 正文渲染 + 右侧目录导航 + 底部评论区。
 * - 目录由 ArticleMarkdown 渲染时提取，经 useArticleToc 联动高亮
 * - 窄屏（<1024px）自动收起目录侧栏
 */
import { onBeforeUnmount, onMounted, ref } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import {
  MenuOutline,
  ThumbsUp,
  ThumbsUpOutline,
  Star,
  StarOutline
} from '@/components/icons'
import { articleApi, browseHistoryApi, userApi } from '@sca/api'
import { useUserStore } from '@/store/user'
import type { ArticleDetailVO, UserVO } from '@sca/types'
import ArticleMarkdown from '@/components/ArticleMarkdown.vue'
import TocNav from '@/components/TocNav.vue'
import CommentPanel from '@/components/CommentPanel.vue'
import { useArticleToc, type TocItem } from '@/hooks/useArticleToc'

const route = useRoute()
const router = useRouter()
const userStore = useUserStore()

/** 文章详情数据 */
const article = ref<ArticleDetailVO | null>(null)
/** 作者公开信息（拉取后填充，失败降级为 null 占位） */
const authorBrief = ref<UserVO | null>(null)
/** 加载中标识 */
const loading = ref(false)
/** 目录项列表（ArticleMarkdown 渲染时回传） */
const toc = ref<TocItem[]>([])
/** 目录侧栏是否收起（窄屏默认收起） */
const tocCollapsed = ref(false)
/** 视口是否宽屏（≥1024px） */
const isWide = ref(true)
/** 点赞进行中（防并发） */
const isLiking = ref(false)
/** 收藏进行中（防并发） */
const isFavoriting = ref(false)

/** 当前激活章节 id（由 useArticleToc 计算，驱动 TocNav 高亮） */
const { activeId } = useArticleToc(toc)

/** 视口尺寸监听：宽屏阈值 1024px（对应 tailwind lg 断点） */
function onResize() {
  isWide.value = window.innerWidth >= 1024
}

/** 接收 ArticleMarkdown 渲染出的目录项 */
function onTocUpdated(items: TocItem[]) {
  toc.value = items
}

function onCommentDeleted() {
  if (article.value && typeof article.value.comments === 'number' && article.value.comments > 0) {
    article.value.comments--
  }
}

/** 加载作者信息：优先 userApi.getUser，失败降级不阻塞正文展示 */
async function loadAuthorBrief(authorId: string) {
  try {
    authorBrief.value = await userApi.getUser(authorId, { skipErrorHandler: true })
  } catch (err) {
    console.warn('getUserBrief 拉取作者信息失败:', err)
    authorBrief.value = null
  }
}

/** 加载文章详情（按路由参数 id） */
async function load() {
  loading.value = true
  try {
    article.value = await articleApi.getArticle(route.params.id as string)
    if (article.value?.authorId) {
      loadAuthorBrief(article.value.authorId)
    }
  } finally {
    loading.value = false
  }
}

/** 时间格式化：ISO 时间裁剪为 "YYYY-MM-DD HH:mm" */
function formatTime(value?: string): string {
  if (!value) {
    return ''
  }
  return value.replace('T', ' ').slice(0, 16)
}

/** 登录守卫：未登录携带 redirect 跳登录页 */
function requireLogin(): boolean {
  if (userStore.token) {
    return true
  }
  router.push({ path: '/login', query: { redirect: route.fullPath } })
  return false
}

/** 点赞/取消点赞：CAS 锁防并发 + 旧值缓存 + 失败回滚不负数 + 响应驱动覆盖 */
async function toggleLike() {
  if (!article.value || !requireLogin()) {
    return
  }
  if (isLiking.value) {
    return
  }
  isLiking.value = true
  const oldLiked = article.value.liked
  const oldLikes = article.value.likes
  article.value.liked = !oldLiked
  article.value.likes = Math.max(oldLikes + (article.value.liked ? 1 : -1), 0)
  try {
    const result = await articleApi.toggleLike(article.value.id)
    if (typeof result === 'object' && result !== null) {
      const obj = result as any
      if (typeof obj.liked === 'boolean') {
        article.value.liked = obj.liked
      }
      if (typeof obj.likes === 'number') {
        article.value.likes = Math.max(obj.likes, 0)
      } else if (typeof obj.likeCount === 'number') {
        article.value.likes = Math.max(obj.likeCount, 0)
      } else {
        article.value.likes = Math.max(oldLikes + (article.value.liked ? 1 : -1), 0)
      }
    } else {
      const liked = Boolean(result)
      article.value.liked = liked
      article.value.likes = Math.max(oldLikes + (liked ? 1 : -1), 0)
    }
  } catch (_e) {
    article.value.liked = oldLiked
    article.value.likes = Math.max(oldLikes, 0)
  } finally {
    isLiking.value = false
  }
}

/** 收藏/取消收藏：CAS 锁防并发 + 旧值缓存 + 失败回滚不负数 + 响应驱动覆盖 */
async function toggleFavorite() {
  if (!article.value || !requireLogin()) {
    return
  }
  if (isFavoriting.value) {
    return
  }
  isFavoriting.value = true
  const oldFavorited = article.value.favorited
  const oldFavorites = article.value.favorites
  article.value.favorited = !oldFavorited
  article.value.favorites = Math.max(oldFavorites + (article.value.favorited ? 1 : -1), 0)
  try {
    const result = await articleApi.toggleFavorite(article.value.id)
    if (typeof result === 'object' && result !== null) {
      const obj = result as any
      if (typeof obj.favorited === 'boolean') {
        article.value.favorited = obj.favorited
      }
      if (typeof obj.favorites === 'number') {
        article.value.favorites = Math.max(obj.favorites, 0)
      } else if (typeof obj.favoriteCount === 'number') {
        article.value.favorites = Math.max(obj.favoriteCount, 0)
      } else {
        article.value.favorites = Math.max(oldFavorites + (article.value.favorited ? 1 : -1), 0)
      }
    } else {
      const favorited = Boolean(result)
      article.value.favorited = favorited
      article.value.favorites = Math.max(oldFavorites + (favorited ? 1 : -1), 0)
    }
  } catch (_e) {
    article.value.favorited = oldFavorited
    article.value.favorites = Math.max(oldFavorites, 0)
  } finally {
    isFavoriting.value = false
  }
}

onMounted(() => {
  onResize()
  tocCollapsed.value = !isWide.value
  window.addEventListener('resize', onResize)
  load()
  // 浏览历史上报（需登录，失败静默不影响浏览）
  if (userStore.token) {
    browseHistoryApi.recordBrowse(route.params.id as string).catch((err) => {
      console.warn('记录浏览历史失败:', err)
    })
  }
})

onBeforeUnmount(() => window.removeEventListener('resize', onResize))
</script>

<template>
  <!-- A-P2-03 断点 token 化：原 @media(max-width:1023px)/@media(max-width:767px) 已改为移动优先原子类 -->
  <!-- 断点语义（uno-preset screens）：默认 <768px 单列 / md(768px) 两栏(content+comment) / lg(1024px) 三栏(toc 回流) -->
  <!-- A-P1-01 padding 语义化：1rem 1rem 3rem → pt-4 px-4 pb-12；1.5rem 2rem 4rem → md:pt-6 md:px-8 md:pb-16 -->
  <div class="detail-page pt-4 px-4 pb-12 md:pt-6 md:px-8 md:pb-16">
    <div
      class="detail-layout grid grid-cols-1 gap-8 items-start transition-none md:grid-cols-[minmax(0,2fr)_minmax(0,1fr)] md:gap-10 lg:transition-[grid-template-columns] lg:duration-[250ms]"
      :class="tocCollapsed ? 'lg:grid-cols-[0fr_minmax(0,2fr)_minmax(0,1fr)]' : 'lg:grid-cols-[minmax(0,1fr)_minmax(0,2fr)_minmax(0,1fr)]'"
    >
      <!-- toc 侧栏：<lg 为 fixed 抽屉（默认隐藏，tocCollapsed 控制 translateX）；lg 回流为网格第三列 -->
      <!-- A-P2-01 层级语义化：z-[25] → z-dropdown（uno-preset zIndex token，抽屉浮层档 500） -->
      <aside
        class="toc-sidebar fixed left-0 top-14 bottom-0 w-60 z-dropdown bg-card shadow-drawer transition-transform duration-200 lg:static lg:min-w-0 lg:overflow-hidden lg:w-auto lg:bg-transparent lg:shadow-none lg:transition-none lg:translate-x-0"
        :class="tocCollapsed ? '-translate-x-full' : 'translate-x-0'"
      >
        <div
          class="toc-sidebar__inner static h-full max-h-none border-r-0 px-5 py-6 lg:sticky lg:top-[88px] lg:max-h-[calc(100vh-112px)] lg:overflow-y-auto lg:h-auto lg:pr-2 lg:pt-4 lg:pl-0 lg:pb-0 lg:border-r lg:border-neutral-border-light"
        >
          <TocNav :toc="toc" :active-id="activeId" />
        </div>
      </aside>

      <main class="content-col">
        <div class="content-col__inner">
          <n-button quaternary size="small" class="mb-4 px-0" @click="router.back()">
            ← 返回列表
          </n-button>

          <n-spin :show="loading">
            <template v-if="article">
              <h1 class="article-title">{{ article.title }}</h1>

              <div class="article-meta">
                <router-link
                  :to="`/users/${article.authorId}`"
                  class="flex items-center gap-3 no-underline text-text1 hover:text-brand transition-colors article-meta__author-link"
                >
                  <n-avatar
                    round
                    size="large"
                    class="article-meta__avatar"
                    :src="authorBrief?.avatar || undefined"
                  >
                    {{ (authorBrief?.nickname ?? authorBrief?.username ?? article.authorId.slice(0, 2)).charAt(0).toUpperCase() }}
                  </n-avatar>
                  <div class="flex flex-col min-w-0">
                    <span class="article-meta__author-name">
                      {{ authorBrief?.nickname ?? authorBrief?.username ?? `#${article.authorId.slice(0, 8)}` }}
                    </span>
                    <span v-if="authorBrief?.bio" class="article-meta__author-bio line-clamp-1">
                      {{ authorBrief.bio }}
                    </span>
                  </div>
                </router-link>
                <span class="article-meta__divider">/</span>
                <span class="article-meta__tag">发布于 {{ formatTime(article.publishTime) }}</span>
                <span class="article-meta__divider">/</span>
                <span class="article-meta__tag">阅读 {{ article.views }}</span>
              </div>

              <ArticleMarkdown
                :content-md="article.contentMd"
                @toc-updated="onTocUpdated"
              />

              <div class="article-actions">
                <n-button
                  class="article-actions__btn"
                  :class="{ 'article-actions__btn--active': article.liked }"
                  :disabled="isLiking"
                  @click="toggleLike"
                >
                  <n-icon :component="article.liked ? ThumbsUp : ThumbsUpOutline" />
                  赞 {{ article.likes }}
                </n-button>
                <n-button
                  class="article-actions__btn"
                  :class="{ 'article-actions__btn--active': article.favorited }"
                  :disabled="isFavoriting"
                  @click="toggleFavorite"
                >
                  <n-icon :component="article.favorited ? Star : StarOutline" />
                  收藏 {{ article.favorites }}
                </n-button>
              </div>
            </template>

            <n-empty
              v-else-if="!loading"
              class="blank-card"
              description="文章不存在或已下架"
            />
          </n-spin>
        </div>

        <!-- A-P2-01：目录开关按钮必须高于移动端抽屉（z-dropdown=500），否则抽屉展开时自身被遮挡
          无法收起（抽屉内无其他关闭入口）→ 用应用级最高档 z-modal（1000，仍低于 Naive overlay 2000+） -->
        <n-button
          circle
          type="primary"
          class="toc-toggle left-4 bottom-4 md:left-5 md:bottom-6 z-modal"
          :title="tocCollapsed ? '显示目录' : '隐藏目录'"
          @click="tocCollapsed = !tocCollapsed"
        >
          <template #icon>
            <n-icon :component="MenuOutline" />
          </template>
        </n-button>
      </main>

      <aside class="comment-col">
        <!-- A-P2-03：<md 不 sticky（单列堆叠评论），md+ 恢复 sticky 吸顶 -->
        <div class="comment-col__inner static max-h-none pl-0 md:sticky md:top-[88px] md:max-h-[calc(100vh-112px)] md:overflow-y-auto md:pl-2">
          <CommentPanel
            v-if="article"
            :article-id="article.id"
            :article-title="article.title"
            @comment-deleted="onCommentDeleted"
          />
        </div>
      </aside>
    </div>
  </div>
</template>

<style scoped>
/* A-P1-05 说明：以下 .article-title/.article-meta__* 的裸 font-size（1.9rem/0.95rem/0.75rem/0.8rem）为
   详情页标题/元信息的专用字号，不在 text-* 语义档位内，保留待 A-P1-04 markdown 统一时一并收敛 */
.content-col {
  position: relative;
  min-width: 0;
}
.content-col__inner {
  max-width: 760px;
  margin: 0 auto;
}
.article-title {
  /* 待 A-P1-04 markdown 统一 */
  font-size: 1.9rem;
  font-weight: 700;
  line-height: 1.35;
  color: var(--color-text1);
  margin: 0.25rem 0 1rem;
}
.article-meta {
  display: flex;
  align-items: center;
  gap: 0.6rem;
  padding-bottom: 1.25rem;
  margin-bottom: 1.5rem;
  border-bottom: 1px solid var(--color-border-light);
  flex-wrap: wrap;
}
.article-meta__author-link {
  border-radius: 8px;
  padding: 2px 4px;
  margin: -2px -4px;
}
.article-meta__avatar {
  background: var(--color-brand);
  color: #fff;
  font-weight: 600;
}
.article-meta__author-name {
  /* 待 A-P1-04 markdown 统一 */
  font-size: 0.95rem;
  font-weight: 600;
  color: inherit;
}
.article-meta__author-bio {
  /* 待 A-P1-04 markdown 统一 */
  font-size: 0.75rem;
  color: var(--color-text3);
  max-width: 260px;
  display: -webkit-box;
  -webkit-line-clamp: 1;
  -webkit-box-orient: vertical;
  overflow: hidden;
}
.article-meta__author {
  font-family: ui-monospace, 'JetBrains Mono', Consolas, monospace;
  /* 待 A-P1-04 markdown 统一 */
  font-size: 0.8rem;
  color: var(--color-brand);
  font-weight: 600;
}
.article-meta__divider {
  color: var(--color-text3);
}
.article-meta__tag {
  font-family: ui-monospace, 'JetBrains Mono', Consolas, monospace;
  /* 待 A-P1-04 markdown 统一 */
  font-size: 0.75rem;
  color: var(--color-text3);
}
.article-actions {
  display: flex;
  gap: 0.75rem;
  margin-top: 2.5rem;
  padding-top: 1.5rem;
  border-top: 1px solid var(--color-border-light);
}
.article-actions__btn {
  min-width: 7rem;
}
.article-actions__btn--active {
  color: var(--color-like);
  border-color: var(--color-like);
}

/* 布局类（grid 列数/gap/抽屉位置）已 token 化为模板原子类（A-P2-03），
   此处仅保留无断点依赖的定位/阴影样式 */
.toc-toggle {
  /* A-P2-01：z-index 已由模板原子类 z-modal（1000）承担（须高于抽屉 z-dropdown=500），此处仅保留定位/阴影 */
  position: fixed;
  box-shadow: 0 4px 12px rgba(99, 102, 241, 0.35);
}

.comment-col {
  min-width: 0;
}
</style>
