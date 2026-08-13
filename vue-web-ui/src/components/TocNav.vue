<script setup lang="ts">
/**
 * 文章目录导航：展示标题目录（h2 编号、h3 缩进），点击平滑滚动到对应章节。
 */
import { computed } from 'vue'
import type { TocItem } from '@/hooks/useArticleToc'

const props = defineProps<{
  /** 目录项列表（含标题层级与 id） */
  toc: TocItem[]
  /** 当前激活章节 id（由 useArticleToc 计算，用于高亮） */
  activeId: string
}>()

/** 顶层序号（h2 出现顺序，真实阅读顺序），h3 缩进不编号 */
const numbered = computed(() => {
  let n = 0
  return props.toc.map((item) => ({
    ...item,
    no: item.level === 2 ? String(++n).padStart(2, '0') : ''
  }))
})

/** 平滑滚动到指定标题元素 */
function scrollTo(id: string) {
  document.getElementById(id)?.scrollIntoView({ behavior: 'smooth' })
}
</script>

<template>
  <!-- 目录容器：标题 + 目录项列表 -->
  <nav class="toc-nav">
    <div class="toc-nav__title">目录</div>
    <ul class="toc-nav__list">
      <!-- 目录项：h3 缩进显示，当前激活项高亮 -->
      <li
        v-for="item in numbered"
        :key="item.id"
        class="toc-nav__item"
        :class="[
          `toc-nav__item--lv${Math.min(Math.max(item.level, 2), 6)}`,
          { 'toc-nav__item--active': item.id === props.activeId }
        ]"
      >
        <n-button text class="toc-nav__link" @click="scrollTo(item.id)">
          <span class="toc-nav__index">{{ item.no }}</span>
          <span class="toc-nav__text">{{ item.text }}</span>
        </n-button>
      </li>
    </ul>
  </nav>
</template>

<style scoped>
.toc-nav {
  position: relative;
}
.toc-nav__title {
  font-family: ui-monospace, 'JetBrains Mono', Consolas, monospace;
  font-size: var(--font-size-small);
  letter-spacing: 0.15em;
  color: var(--color-text3);
  text-transform: uppercase;
  margin-bottom: 0.75rem;
}
.toc-nav__list {
  list-style: none;
  padding: 0;
  margin: 0;
}
.toc-nav__item {
  position: relative;
  border-left: 1px solid var(--color-border);
}
.toc-nav__link {
  display: flex;
  align-items: baseline;
  gap: 0.5rem;
  width: 100%;
  text-align: left;
  padding: 0.4rem 0.9rem;
  font-size: var(--font-size-body);
  color: var(--color-text3);
  cursor: pointer;
  transition: color 0.2s;
}
.toc-nav__link:hover {
  color: var(--color-brand);
}
.toc-nav__index {
  font-family: ui-monospace, 'JetBrains Mono', Consolas, monospace;
  font-size: var(--font-size-small);
  color: var(--color-text3);
  flex-shrink: 0;
}
/* 层级缩进档位：h3 起逐级递进（2.1/2.9/3.7/4.5rem），每级隐藏编号仅保留缩进；
   h1/h2（lv2）作为顶层不缩进，h2 编号逻辑见 numbered */
.toc-nav__item--lv3 .toc-nav__link {
  padding-left: 2.1rem;
}
.toc-nav__item--lv4 .toc-nav__link {
  padding-left: 2.9rem;
}
.toc-nav__item--lv5 .toc-nav__link {
  padding-left: 3.7rem;
}
.toc-nav__item--lv6 .toc-nav__link {
  padding-left: 4.5rem;
}
.toc-nav__item--lv3 .toc-nav__index,
.toc-nav__item--lv4 .toc-nav__index,
.toc-nav__item--lv5 .toc-nav__index,
.toc-nav__item--lv6 .toc-nav__index {
  display: none;
}
.toc-nav__item--active {
  border-left-color: var(--color-brand);
}
.toc-nav__item--active .toc-nav__link {
  color: var(--color-brand);
  font-weight: 600;
}
.toc-nav__item--active .toc-nav__index {
  color: var(--color-brand);
}
</style>
