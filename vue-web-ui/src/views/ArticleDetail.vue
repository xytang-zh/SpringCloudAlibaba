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

/** 详情页期间 html/body 禁滚的旧 overflow 值（卸载时恢复，保证只影响详情页） */
const savedBodyOverflow = { html: '', body: '' }

onMounted(() => {
  // 整页禁滚的强约束：fixed 视口层已让文档流塌缩，此处再兜底锁死 html/body 滚动，
  // 防止布局层细节（padding/border 合计）残留少量溢出而在详情页出现页面级滚动条
  savedBodyOverflow.html = document.documentElement.style.overflowY
  savedBodyOverflow.body = document.body.style.overflowY
  document.documentElement.style.overflowY = 'hidden'
  document.body.style.overflowY = 'hidden'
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

onBeforeUnmount(() => {
  document.documentElement.style.overflowY = savedBodyOverflow.html
  document.body.style.overflowY = savedBodyOverflow.body
  window.removeEventListener('resize', onResize)
})
</script>

<template>
  <!-- A-P2-03 断点 token 化：原 @media(max-width:1023px)/@media(max-width:767px) 已改为移动优先原子类 -->
  <!-- 断点语义（uno-preset screens）：默认 <768px 单列 / md(768px) 两栏(content+comment) / lg(1024px) 三栏(toc 回流) -->
  <!-- A-P1-01 padding 语义化：1rem 1rem 3rem → pt-4 px-4 pb-12；1.5rem 2rem 4rem → md:pt-6 md:px-8 md:pb-16 -->
  <!-- 固定视口层（本页整页禁滚的关键）：fixed 对齐 PublicLayout 内容留白（top = 外层 padding 10px + NavBar 56px = 66px，
       左右/底部同为 2.5=10px），脱离文档流后 main 塌缩、页面总高不超视口 → 整页不产生滚动条；
       bg-card/rounded/border 补偿塌缩 n-card 的卡片观感（对齐 PublicLayout 内 n-card 的视觉） -->
  <div
    class="detail-page fixed left-2.5 right-2.5 top-[66px] bottom-2.5 overflow-hidden bg-card rounded-lg border border-neutral pt-4 px-4 pb-12 md:pt-6 md:px-8 md:pb-16"
  >
    <!-- 行高约束：auto-rows-[minmax(0,1fr)] 使 <md 两行均分（内容行/评论行，各自内部滚动），
         md+ 单行占满容器高；各列 min-h-0 + overflow-y-auto 保证滚动只发生在列内，内容不会撑破固定容器 -->
    <div
      class="detail-layout h-full grid grid-cols-1 auto-rows-[minmax(0,1fr)] gap-8 transition-none md:grid-cols-[minmax(0,2fr)_22rem] md:gap-10 lg:transition-[grid-template-columns] lg:duration-[250ms]"
      :class="tocCollapsed ? 'lg:grid-cols-[0fr_minmax(0,2fr)_22rem]' : 'lg:grid-cols-[minmax(0,1fr)_minmax(0,2fr)_22rem]'"
    >
      <!-- toc 侧栏：<lg 为 fixed 抽屉（默认隐藏，tocCollapsed 控制 translateX）；lg 回流为网格第三列 -->
      <!-- A-P2-01 层级语义化：z-[25] → z-dropdown（uno-preset zIndex token，抽屉浮层档 500） -->
      <!-- 移动端抽屉遮罩：展开时点击抽屉外任意区域收起（frontend-ui-audit：原仅开关按钮可收起，
           遮罩 z-nav(100) 低于抽屉 z-dropdown(500)，lg+ 隐藏不遮挡内容） -->
      <div
        v-if="!isWide && !tocCollapsed"
        class="toc-overlay fixed inset-0 z-nav lg:hidden"
        @click="tocCollapsed = true"
      />
      <aside
        class="toc-sidebar fixed left-0 top-14 bottom-0 w-60 z-dropdown bg-card shadow-drawer transition-transform duration-200 lg:static lg:min-w-0 lg:overflow-hidden lg:w-auto lg:bg-transparent lg:shadow-none lg:transition-none lg:translate-x-0"
        :class="tocCollapsed ? '-translate-x-full' : 'translate-x-0'"
      >
        <!-- 固定视口布局：inner 撑满列高（<lg 抽屉 = 视口减顶栏 / lg 静态列 = grid 行高），目录过长时仅在列内滚动，
             移除了旧整页滚动时代的 lg:sticky + calc(100vh-112px) 约束，高度统一由布局链提供 -->
        <div
          class="toc-sidebar__inner flex h-full min-h-0 overflow-y-auto border-r-0 px-5 py-6 lg:pr-2 lg:pt-4 lg:pl-0 lg:pb-0 lg:border-r lg:border-neutral-border-light"
        >
          <TocNav :toc="toc" :active-id="activeId" />
        </div>
      </aside>

      <main class="content-col min-h-0 overflow-y-auto">
        <div class="content-col__inner">
          <n-spin :show="loading">
            <template v-if="article">
              <h1 class="article-title text-h1">{{ article.title }}</h1>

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
                    <span class="article-meta__author-name text-body-lg">
                      {{ authorBrief?.nickname ?? authorBrief?.username ?? `#${article.authorId.slice(0, 8)}` }}
                    </span>
                    <span v-if="authorBrief?.bio" class="article-meta__author-bio text-small line-clamp-1">
                      {{ authorBrief.bio }}
                    </span>
                  </div>
                </router-link>
                <span class="article-meta__divider">/</span>
                <span class="article-meta__tag text-small">发布于 {{ formatTime(article.publishTime) }}</span>
                <span class="article-meta__divider">/</span>
                <span class="article-meta__tag text-small">阅读 {{ article.views }}</span>
              </div>

              <ArticleMarkdown
                :content-md="article.contentMd"
                @toc-updated="onTocUpdated"
              />

              <div class="article-actions gap-3">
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
        <!-- 固定视口布局：评论列高度由 grid 行模板约束（<md 行 2 均分 / md+ 单行全高），inner 撑满列高，
             CommentPanel 内部"标题+输入框固定/列表滚动"的 flex 压缩链在两种断点下均生效 -->
        <div class="comment-col__inner h-full min-h-0 flex flex-col pl-0 md:pl-2">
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
/* A-P1-05 说明：.article-title 字号已收敛为模板语义类 text-h1（frontend-ui-audit 3.2）；
   其余裸字号（0.95/0.75/0.8rem）已在 frontend-ui-refine 迁移为模板语义类 text-body-lg / text-small */
.content-col {
  position: relative;
  min-width: 0;
  /* 固定视口布局：内容列在列内滚动（min-h-0 放行 grid 行高约束），滚到边界不带动页面其他区域 */
  min-height: 0;
  overflow-y: auto;
  overscroll-behavior: contain;
}
.content-col__inner {
  max-width: 760px;
  margin: 0 auto;
}
.article-title {
  /* 字号已收敛为语义类 text-h1（32px，frontend-ui-audit 3.2：原 1.9rem≈30.4px，视觉差 ≤2px 验收内），
     此处仅保留行高/间距/颜色，字号由模板原子类承担 */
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
  /* 品牌底上前景色走 token（双档同值白字，dark 下品牌底提亮仍保证可读） */
  background: var(--color-brand);
  color: var(--color-brand-foreground);
  font-weight: 600;
}
.article-meta__author-name {
  font-weight: 600;
  color: inherit;
}
.article-meta__author-bio {
  color: var(--color-text3);
  max-width: 260px;
  display: -webkit-box;
  -webkit-line-clamp: 1;
  -webkit-box-orient: vertical;
  overflow: hidden;
}
.article-meta__divider {
  color: var(--color-text3);
}
.article-meta__tag {
  font-family: ui-monospace, 'JetBrains Mono', Consolas, monospace;
  color: var(--color-text3);
}
.article-actions {
  display: flex;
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

/* 抽屉遮罩：半透明黑 dim 语境（非语义色，不强行造 token；与 markdown 代码块 rgba 处理一致） */
.toc-overlay {
  background: rgba(0, 0, 0, 0.3);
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
