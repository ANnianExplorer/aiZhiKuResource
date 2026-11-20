<template>
  <div class="tag-explorer" ref="explorerRef">
    <button
      class="grid-trigger"
      ref="triggerRef"
      type="button"
      aria-label="查看全部标签"
      title="查看全部标签"
      :aria-expanded="panelVisible"
      :class="{ active: panelVisible }"
      @click="togglePanel"
    >
      <ResourceFilterIcon kind="grid" />
    </button>

    <!-- 弹窗面板（teleport 到 body，避免被父级层叠上下文裁剪） -->
    <Teleport to="body">
      <transition name="panel-fade">
        <div
          v-if="panelVisible"
          class="az-te__panel"
          :style="panelStyle"
          @click.stop
        >
          <!-- 搜索框 -->
          <div class="az-te__search">
            <a-input
              v-model:value="searchText"
              placeholder="搜索标签..."
              allow-clear
              size="small"
              @change="handleSearch"
            >
              <template #prefix><SearchOutlined style="color: #999" /></template>
            </a-input>
          </div>

          <!-- 搜索联想结果 -->
          <div v-if="suggestResults.length" class="az-te__section">
            <div class="az-te__section-title">搜索结果</div>
            <div class="az-te__grid">
              <button
                v-for="tag in suggestResults"
                :key="tag.id"
                class="az-te__tag"
                :style="tag.color ? { borderColor: withAlpha(tag.color, '40'), background: withAlpha(tag.color, '10') } : {}"
                @click="handleSelect(tag)"
              >
                <ResourceFilterIcon :icon="tag.icon" :name="tag.name" />
                {{ tag.name }}
                <span class="az-te__tag-count" v-if="tag.resourceCount">{{ tag.resourceCount }}</span>
              </button>
            </div>
          </div>

          <!-- 相关标签（选中某个标签后展示） -->
          <div v-if="relatedTags.length" class="az-te__section">
            <div class="az-te__section-title">
              相关标签
              <a-tag v-if="relatedToName" color="blue" :bordered="false" style="margin-left: 4px">
                {{ relatedToName }}
              </a-tag>
            </div>
            <div class="az-te__grid">
              <button
                v-for="tag in relatedTags"
                :key="tag.id"
                class="az-te__tag"
                :style="tag.color ? { borderColor: withAlpha(tag.color, '40'), background: withAlpha(tag.color, '10') } : {}"
                @click="handleSelect(tag)"
              >
                <ResourceFilterIcon :icon="tag.icon" :name="tag.name" />
                {{ tag.name }}
              </button>
            </div>
          </div>

          <!-- 热门标签 -->
          <div class="az-te__section">
            <div class="az-te__section-title">热门标签</div>
            <div class="az-te__grid">
              <button
                v-for="tag in hotTags"
                :key="tag.id"
                class="az-te__tag"
                :style="tag.color ? { borderColor: withAlpha(tag.color, '40'), background: withAlpha(tag.color, '10') } : {}"
                @click="handleSelect(tag)"
              >
                <ResourceFilterIcon :icon="tag.icon" :name="tag.name" />
                {{ tag.name }}
                <span class="az-te__tag-count" v-if="tag.resourceCount">{{ tag.resourceCount }}</span>
              </button>
            </div>
          </div>

          <!-- 全部标签 -->
          <div class="az-te__section">
            <div class="az-te__section-title">全部标签</div>
            <div class="az-te__grid">
              <button
                v-for="tag in allTags"
                :key="tag.id"
                class="az-te__tag"
                :style="tag.color ? { borderColor: withAlpha(tag.color, '40'), background: withAlpha(tag.color, '10') } : {}"
                @click="handleSelect(tag)"
              >
                <ResourceFilterIcon :icon="tag.icon" :name="tag.name" />
                {{ tag.name }}
              </button>
            </div>
          </div>

          <!-- 空状态 -->
          <a-empty
            v-if="!suggestResults.length && !hotTags.length && !allTags.length"
            description="暂无标签"
            :image-style="{ height: '40px' }"
          />

        </div>
      </transition>

      <!-- 遮罩层：点击关闭 -->
      <div v-if="panelVisible" class="az-te__overlay" @click="panelVisible = false" />
    </Teleport>
  </div>
</template>

<script setup lang="ts">
import { ref, reactive, onMounted, onBeforeUnmount } from 'vue'
import { SearchOutlined } from '@ant-design/icons-vue'
import { suggestTags, getRelatedTags, listTags, getHotTagsVo } from '@/api/tagController'
import { debounce, throttle } from 'lodash-es'
import { withAlpha } from '@/constants/tag'
import ResourceFilterIcon from './ResourceFilterIcon.vue'

interface TagItem {
  id?: number
  name?: string
  color?: string
  icon?: string
  resourceCount?: number
}

const props = withDefaults(
  defineProps<{
    targetType?: string
  }>(),
  {},
)

const emit = defineEmits<{
  (e: 'select', tag: TagItem): void
}>()

const panelVisible = ref(false)
const searchText = ref('')
const suggestResults = ref<TagItem[]>([])
const relatedTags = ref<TagItem[]>([])
const relatedToName = ref('')
const hotTags = ref<TagItem[]>([])
const allTags = ref<TagItem[]>([])
const explorerRef = ref<HTMLElement>()
const triggerRef = ref<HTMLElement>()

const PANEL_WIDTH = 420
const PANEL_HEIGHT = 520
const EDGE = 12
const GAP = 8
const panelStyle = reactive({
  top: 'auto',
  bottom: 'auto',
  left: '0px',
  maxHeight: '0px',
})

const updatePanelPosition = () => {
  if (!triggerRef.value) return
  const rect = triggerRef.value.getBoundingClientRect()
  const width = Math.min(PANEL_WIDTH, window.innerWidth - 2 * EDGE)
  const spaceBelow = window.innerHeight - rect.bottom
  const spaceAbove = rect.top
  const openBelow = spaceBelow >= PANEL_HEIGHT + GAP + EDGE || spaceBelow >= spaceAbove

  panelStyle.left = Math.max(EDGE, Math.min(rect.right - width, window.innerWidth - width - EDGE)) + 'px'
  panelStyle.top = openBelow ? rect.bottom + GAP + 'px' : 'auto'
  panelStyle.bottom = openBelow ? 'auto' : (window.innerHeight - rect.top + GAP) + 'px'
  panelStyle.maxHeight = Math.max(0, Math.min(PANEL_HEIGHT, (openBelow ? spaceBelow : spaceAbove) - GAP - EDGE)) + 'px'
}

const togglePanel = () => {
  panelVisible.value = !panelVisible.value
  if (panelVisible.value) {
    updatePanelPosition()
    searchText.value = ''
    suggestResults.value = []
    relatedTags.value = []
    relatedToName.value = ''
    loadHotTags()
    loadAllTags()
  }
}

const handleSearch = debounce(async () => {
  const q = searchText.value.trim()
  if (!q) {
    suggestResults.value = []
    return
  }
  try {
    const res = await suggestTags({ prefix: q, limit: 20 })
    if (res.data.code === 0 && res.data.data) {
      suggestResults.value = res.data.data
    }
  } catch {
    suggestResults.value = []
  }
}, 300)

const loadRelated = async (tagId: number, tagName: string) => {
  try {
    const res = await getRelatedTags({ tagId, limit: 10 })
    if (res.data.code === 0 && res.data.data) {
      relatedTags.value = res.data.data
      relatedToName.value = tagName
    }
  } catch {
    relatedTags.value = []
  }
}

const handleSelect = (tag: TagItem) => {
  if (tag.id) {
    loadRelated(tag.id, tag.name!)
  }
  emit('select', tag)
}

const loadHotTags = async () => {
  try {
    const res = await getHotTagsVo({ limit: 12 })
    if (res.data.code === 0 && res.data.data) {
      hotTags.value = res.data.data
    }
  } catch {
    hotTags.value = []
  }
}

const loadAllTags = async () => {
  try {
    const res = await listTags({ targetType: props.targetType })
    if (res.data.code === 0 && res.data.data) {
      allTags.value = res.data.data ?? []
    }
  } catch {
    allTags.value = []
  }
}

// 滚动时节流更新位置（T-F21）
const handleScroll = throttle(() => {
  if (panelVisible.value) {
    updatePanelPosition()
  }
}, 16)

// 点击外部关闭
const handleClickOutside = (e: MouseEvent) => {
  if (explorerRef.value && !explorerRef.value.contains(e.target as Node)) {
    panelVisible.value = false
  }
}

onMounted(() => {
  document.addEventListener('click', handleClickOutside)
  window.addEventListener('scroll', handleScroll, true)
})

onBeforeUnmount(() => {
  document.removeEventListener('click', handleClickOutside)
  window.removeEventListener('scroll', handleScroll, true)
  // 取消挂起的防抖（T-F20）
  handleSearch.cancel?.()
})
</script>

<style scoped>
.tag-explorer {
  position: relative;
  z-index: 100;
}

.grid-trigger {
  width: 32px;
  height: 32px;
  display: grid;
  place-items: center;
  padding: 0;
  color: var(--az-text-secondary);
  border: 1px solid var(--az-border-subtle);
  border-radius: 8px;
  background: rgba(255, 255, 255, 0.5);
  cursor: pointer;
  transition: all 0.2s ease;
}
.grid-trigger:hover {
  background: rgba(255, 255, 255, 0.8);
  box-shadow: 0 2px 8px rgba(0, 0, 0, 0.08);
  transform: scale(1.05);
}
.grid-trigger.active {
  background: rgba(127, 155, 138, 0.2);
  border-color: rgba(127, 155, 138, 0.4);
}

</style>

<!-- Teleport 到 body，必须用非 scoped 样式才能稳定生效 -->
<style>
.az-te__panel {
  position: fixed;
  width: min(420px, calc(100vw - 24px));
  overflow-y: auto;
  padding: 16px;
  border-radius: 20px;
  background: var(--az-surface-strong, rgba(255, 255, 255, 0.92));
  backdrop-filter: blur(24px) saturate(1.25);
  -webkit-backdrop-filter: blur(24px) saturate(1.25);
  border: 1px solid var(--az-glass-border, rgba(255, 255, 255, 0.85));
  box-shadow:
    var(--az-shadow-float, 0 24px 60px rgba(40, 60, 50, 0.16)),
    inset 0 1px 0 rgba(255, 255, 255, 0.72);
  z-index: 99999;
  scrollbar-width: none;
}
.az-te__panel::-webkit-scrollbar {
  display: none;
}

.az-te__overlay {
  position: fixed;
  inset: 0;
  z-index: 99998;
  background: rgba(18, 28, 22, 0.12);
  backdrop-filter: blur(2px);
  -webkit-backdrop-filter: blur(2px);
}

.panel-fade-enter-active {
  transition: all 0.25s cubic-bezier(0.22, 1, 0.36, 1);
}
.panel-fade-leave-active {
  transition: all 0.15s ease-in;
}
.panel-fade-enter-from {
  opacity: 0;
  transform: translateY(-8px) scale(0.96);
}
.panel-fade-leave-to {
  opacity: 0;
  transform: translateY(-4px) scale(0.98);
}

.az-te__search {
  margin-bottom: 12px;
}

.az-te__section {
  margin-bottom: 14px;
}
.az-te__section:last-child {
  margin-bottom: 0;
}

.az-te__section-title {
  font-size: 12px;
  font-weight: 600;
  color: var(--az-text-tertiary);
  margin-bottom: 8px;
  display: flex;
  align-items: center;
}

.az-te__grid {
  display: flex;
  flex-wrap: wrap;
  gap: 6px;
}

.az-te__tag {
  display: inline-flex;
  align-items: center;
  gap: 4px;
  padding: 0 10px;
  min-height: 26px;
  border: 1px solid var(--az-border-subtle);
  border-radius: var(--az-radius-pill);
  background: rgba(255, 255, 255, 0.78);
  color: var(--az-text-secondary);
  font-size: 12px;
  cursor: pointer;
  transition: all 0.2s ease;
}
.az-te__tag:hover {
  transform: translateY(-1px);
  background: rgba(255, 255, 255, 0.95);
  box-shadow: 0 2px 8px rgba(0, 0, 0, 0.06);
  color: var(--az-text-primary);
}

.az-te__tag-count {
  font-size: 10px;
  color: var(--az-text-tertiary);
  margin-left: 2px;
}
</style>
