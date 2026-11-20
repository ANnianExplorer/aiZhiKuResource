<template>
  <a-list v-if="!waterfall" :grid="regularGrid" :data-source="items" :loading="loading">
    <template #renderItem="{ item }">
      <a-list-item style="padding: 0">
        <slot :item="item as T" />
      </a-list-item>
    </template>
  </a-list>
  <a-spin v-else :spinning="loading">
    <div v-if="items.length" ref="waterfallGrid" class="resource-waterfall">
      <div v-for="(item, index) in items" :key="itemKey?.(item) ?? item.id ?? index" class="waterfall-item">
        <slot :item="item" />
      </div>
    </div>
    <a-empty
      v-else-if="!loading"
      :description="emptyDescription ?? '暂无符合条件的资源'"
      :image-style="{ height: '38px' }"
    />
    <div v-else class="waterfall-placeholder" />
  </a-spin>
</template>

<script setup lang="ts" generic="T extends { id?: string | number }">
import { ref, watchEffect } from 'vue'

const props = defineProps<{
  items: T[]
  loading?: boolean
  waterfall?: boolean
  emptyDescription?: string
  itemKey?: (item: T) => string | number | undefined
}>()

defineSlots<{ default(props: { item: T }): unknown }>()

const regularGrid = { gutter: 20, xs: 1, sm: 2, md: 2, lg: 3, xl: 4, xxl: 4 }
const waterfallGrid = ref<HTMLElement | null>(null)
const gap = 16

const positionItems = (grid: HTMLElement, items: HTMLElement[]) => {
  const width = grid.clientWidth
  if (!width) return

  const columnCount = width >= 1080 ? 4 : width >= 690 ? 3 : width >= 310 ? 2 : 1
  const columnWidth = (width - gap * (columnCount - 1)) / columnCount
  grid.style.setProperty('--waterfall-item-width', `${columnWidth}px`)

  const heights = items.map((item) => item.getBoundingClientRect().height)
  const columns = Array<number>(columnCount).fill(0)
  items.forEach((item, index) => {
    const column = columns.indexOf(Math.min(...columns))
    item.style.left = `${column * (columnWidth + gap)}px`
    item.style.top = `${columns[column]}px`
    columns[column] += heights[index] + gap
  })
  grid.style.height = `${Math.max(0, Math.max(...columns) - gap)}px`
}

watchEffect((onCleanup) => {
  const grid = waterfallGrid.value
  if (!grid || !props.items.length) return

  // Read the current children after Vue has patched the list for a new page or filter.
  const items = Array.from(grid.children) as HTMLElement[]
  let frame = 0
  const observer = new ResizeObserver(() => {
    cancelAnimationFrame(frame)
    frame = requestAnimationFrame(() => positionItems(grid, items))
  })
  observer.observe(grid)
  items.forEach((item) => observer.observe(item))
  positionItems(grid, items)
  onCleanup(() => {
    observer.disconnect()
    cancelAnimationFrame(frame)
  })
}, { flush: 'post' })
</script>

<style scoped>
.resource-waterfall {
  position: relative;
  --waterfall-item-width: 100%;
}

.waterfall-item {
  position: absolute;
  width: var(--waterfall-item-width);
}

.waterfall-placeholder {
  min-height: 96px;
}

.resource-waterfall :deep(.gallery-card) {
  display: flex;
  flex-direction: column;
  gap: 0;
  height: auto;
  padding: 0;
  border: 0;
  border-radius: 0;
  background: transparent;
  box-shadow: none;
  backdrop-filter: none;
  transform: none;
}

.resource-waterfall :deep(.gallery-card:focus-visible) {
  outline: 2px solid var(--az-accent-strong);
  outline-offset: 4px;
}

.resource-waterfall :deep(.cover-wrap),
.resource-waterfall :deep(.cover-area) {
  position: relative;
  order: -1;
  height: auto;
  min-height: 0;
  aspect-ratio: var(--gallery-cover-ratio, 4 / 3);
  border-radius: 10px;
}

.resource-waterfall :deep(.cover-wrap img),
.resource-waterfall :deep(.cover-area img) {
  position: absolute;
  inset: 0;
  display: block;
  transform: none;
  filter: none;
  transition: none;
}

.resource-waterfall :deep(.cover-gradient),
.resource-waterfall :deep(.cover-info),
.resource-waterfall :deep(.meta-pill),
.resource-waterfall :deep(.description),
.resource-waterfall :deep(.tag-line) {
  display: none;
}

.resource-waterfall :deep(.type-pill) {
  top: 8px;
  left: 8px;
  min-height: 22px;
  padding: 0 8px;
  background: rgba(21, 32, 25, 0.72);
}

.resource-waterfall :deep(.gallery-title),
.resource-waterfall :deep(.card-head h3) {
  margin: 0;
  font-size: 14px;
  font-weight: 650;
  line-height: 1.45;
  color: var(--az-text-primary);
  overflow: hidden;
  overflow-wrap: anywhere;
  display: -webkit-box;
  -webkit-line-clamp: 2;
  -webkit-box-orient: vertical;
}

.resource-waterfall :deep(.card-body) {
  padding: 7px 0 0;
}

.resource-waterfall :deep(.card-head) {
  align-items: center;
  min-height: 0;
  gap: 6px;
  padding-top: 7px;
}

.resource-waterfall :deep(.card-footer) {
  min-width: 0;
  margin-top: 2px;
}

.resource-waterfall :deep(.author-line) {
  min-height: 26px;
  font-size: 12px;
}

@media (max-width: 540px) {
  .resource-waterfall :deep(.card-footer .meta-text) {
    display: none;
  }
}
</style>
