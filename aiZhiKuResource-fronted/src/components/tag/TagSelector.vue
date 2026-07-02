<template>
  <div class="tag-selector" ref="selectorRef">
    <!-- 标签输入框（标签 inline 显示） -->
    <div class="tag-input-box" :class="{ focused: inputFocused }" @click="focusInput">
      <span
        v-for="(name, index) in selectedTags"
        :key="name"
        class="inline-tag"
        :style="getTagStyle(name)"
      >
        <span v-if="getTagIcon(name)" class="inline-tag-icon">{{ getTagIcon(name) }}</span>
        {{ name }}
        <span class="inline-tag-close" @click.stop="removeTag(index)">×</span>
      </span>
      <input
        ref="inputRef"
        v-model="inputValue"
        class="tag-input"
        :placeholder="selectedTags.length ? '' : placeholder"
        :disabled="disabled"
        @focus="inputFocused = true"
        @blur="inputFocused = false"
        @keydown.enter.prevent="handleEnter"
        @keydown.delete="handleBackspace"
        @input="handleInput"
      />
      <span class="input-count" v-if="maxTags">{{ selectedTags.length }}/{{ maxTags }}</span>
    </div>

    <!-- 搜索联想下拉 -->
    <div v-if="suggestions.length" class="suggest-dropdown">
      <div
        v-for="item in suggestions"
        :key="item.value"
        class="suggest-item"
        @mousedown.prevent="addTag(item.value)"
      >
        <span v-if="item.icon" class="suggest-icon">{{ item.icon }}</span>
        <span v-else-if="item.color" class="suggest-dot" :style="{ backgroundColor: item.color }" />
        <span class="suggest-name">{{ item.label }}</span>
        <span v-if="item.isOfficial" class="suggest-official">✓</span>
        <span v-if="item.count" class="suggest-count">{{ item.count }}</span>
      </div>
    </div>

    <!-- 更多按钮 + 弹窗 -->
    <div class="more-row" v-if="!disabled">
      <button type="button" class="more-btn" @click="toggleExplorer">
        <AppstoreOutlined /> 更多标签
      </button>
      <div class="hot-inline" v-if="hotTags.length">
        <span class="hot-label">推荐：</span>
        <span
          v-for="tag in hotTags"
          :key="tag.id"
          class="hot-chip"
          :style="tag.color ? { borderColor: withAlpha(tag.color, '40'), background: withAlpha(tag.color, '08') } : {}"
          @click="addTag(tag.name!)"
        >
          <span v-if="tag.icon" class="hot-icon">{{ tag.icon }}</span>
          {{ tag.name }}
          <span v-if="tag.resourceCount" class="hot-count">{{ tag.resourceCount }}</span>
        </span>
      </div>
    </div>

    <!-- Explorer 弹窗 -->
    <Teleport to="body">
      <transition name="panel-fade">
        <div
          v-if="explorerVisible"
          class="explorer-panel"
          :style="panelStyle"
          @click.stop
        >
          <div class="panel-header">
            <span>选择标签</span>
            <span class="panel-close" @click="explorerVisible = false">×</span>
          </div>
          <div class="panel-search">
            <a-input
              v-model:value="explorerSearch"
              placeholder="搜索标签..."
              allow-clear
              size="small"
              @change="handleExplorerSearch"
            >
              <template #prefix><SearchOutlined style="color: #999" /></template>
            </a-input>
          </div>

          <!-- 搜索结果 -->
          <div v-if="explorerResults.length" class="panel-section">
            <div class="section-title">搜索结果</div>
            <div class="tag-grid">
              <button
                type="button"
                v-for="tag in explorerResults"
                :key="tag.id"
                class="grid-tag"
                :class="{ selected: selectedSet.has(tag.name!) }"
                :style="tag.color ? { borderColor: withAlpha(tag.color, '40'), background: withAlpha(tag.color, '10') } : {}"
                @click="addTag(tag.name!)"
              >
                <span v-if="tag.icon" class="grid-icon">{{ tag.icon }}</span>
                <span v-else-if="tag.color" class="grid-dot" :style="{ backgroundColor: tag.color }" />
                {{ tag.name }}
                <span v-if="tag.resourceCount" class="grid-count">{{ tag.resourceCount }}</span>
              </button>
            </div>
          </div>

          <!-- 热门标签 -->
          <div class="panel-section" v-if="explorerHotTags.length">
            <div class="section-title">🔥 热门标签</div>
            <div class="tag-grid">
              <button
                type="button"
                v-for="tag in explorerHotTags"
                :key="tag.id"
                class="grid-tag"
                :class="{ selected: selectedSet.has(tag.name!) }"
                :style="tag.color ? { borderColor: withAlpha(tag.color, '40'), background: withAlpha(tag.color, '10') } : {}"
                @click="addTag(tag.name!)"
              >
                <span v-if="tag.icon" class="grid-icon">{{ tag.icon }}</span>
                <span v-else-if="tag.color" class="grid-dot" :style="{ backgroundColor: tag.color }" />
                {{ tag.name }}
                <span v-if="tag.resourceCount" class="grid-count">{{ tag.resourceCount }}</span>
              </button>
            </div>
          </div>

          <!-- 全部标签 -->
          <div class="panel-section" v-if="explorerAllTags.length">
            <div class="section-title">全部标签</div>
            <div class="tag-grid">
              <button
                type="button"
                v-for="tag in explorerAllTags"
                :key="tag.id"
                class="grid-tag"
                :class="{ selected: selectedSet.has(tag.name!) }"
                :style="tag.color ? { borderColor: withAlpha(tag.color, '40'), background: withAlpha(tag.color, '10') } : {}"
                @click="addTag(tag.name!)"
              >
                <span v-if="tag.icon" class="grid-icon">{{ tag.icon }}</span>
                <span v-else-if="tag.color" class="grid-dot" :style="{ backgroundColor: tag.color }" />
                {{ tag.name }}
              </button>
            </div>
          </div>

          <div v-if="!explorerResults.length && !explorerHotTags.length && !explorerAllTags.length" class="panel-empty">
            暂无标签
          </div>
        </div>
      </transition>
      <div v-if="explorerVisible" class="panel-overlay" @click="explorerVisible = false" />
    </Teleport>
  </div>
</template>

<script setup lang="ts">
import { ref, computed, watch, onMounted, onBeforeUnmount } from 'vue'
import { message } from 'ant-design-vue'
import { SearchOutlined, AppstoreOutlined } from '@ant-design/icons-vue'
import { suggestTags, listTags, getHotTagsVo } from '@/api/tagController'
import { debounce } from 'lodash-es'
import { MAX_TAGS_PER_RESOURCE, withAlpha } from '@/constants/tag'

interface HotTag {
  id?: number
  name?: string
  color?: string
  icon?: string
  resourceCount?: number
}

interface SuggestItem {
  label: string
  value: string
  color?: string
  icon?: string
  count?: number
  isOfficial?: boolean
}

const props = withDefaults(
  defineProps<{
    modelValue?: string[]
    maxTags?: number
    disabled?: boolean
    placeholder?: string
    targetType?: string
  }>(),
  {
    modelValue: () => [],
    maxTags: MAX_TAGS_PER_RESOURCE,
    disabled: false,
    placeholder: '输入标签名，回车添加',
  },
)

const emit = defineEmits<{
  (e: 'update:modelValue', value: string[]): void
}>()

const selectorRef = ref<HTMLElement>()
const inputRef = ref<HTMLInputElement>()
const selectedTags = ref<string[]>([...props.modelValue])
const inputValue = ref('')
const inputFocused = ref(false)
const suggestions = ref<SuggestItem[]>([])
const hotTags = ref<HotTag[]>([])

// Explorer 弹窗
const explorerVisible = ref(false)
const explorerSearch = ref('')
const explorerResults = ref<HotTag[]>([])
const explorerHotTags = ref<HotTag[]>([])
const explorerAllTags = ref<HotTag[]>([])
const panelStyle = ref<Record<string, string>>({})

// 颜色 / 图标缓存
const tagColorMap = new Map<string, string>()
const tagIconMap = new Map<string, string>()

const getTagColor = (name: string) => tagColorMap.get(name) || ''
const getTagIcon = (name: string) => tagIconMap.get(name) || ''

const getTagStyle = (name: string) => {
  const color = getTagColor(name)
  return color ? { borderColor: withAlpha(color, '40'), background: withAlpha(color, '12'), color } : {}
}

// 用 Set 加速 O(1) 选中判断（T-F22）
const selectedSet = computed(() => new Set(selectedTags.value))

// 同步外部值
watch(
  () => props.modelValue,
  (val) => {
    selectedTags.value = [...val]
  },
)

const focusInput = () => {
  inputRef.value?.focus()
}

// 添加标签
const addTag = (name: string) => {
  const trimmed = name.trim()
  if (!trimmed) return
  if (selectedSet.value.has(trimmed)) return
  if (props.maxTags && selectedTags.value.length >= props.maxTags) {
    message.warning(`最多只能添加 ${props.maxTags} 个标签`)
    return
  }
  selectedTags.value.push(trimmed)
  inputValue.value = ''
  suggestions.value = []
  emit('update:modelValue', [...selectedTags.value])
}

// 移除标签
const removeTag = (index: number) => {
  selectedTags.value.splice(index, 1)
  emit('update:modelValue', [...selectedTags.value])
}

// 回车添加
const handleEnter = () => {
  if (inputValue.value.trim()) {
    addTag(inputValue.value)
  }
}

// Backspace 删除最后一个标签
const handleBackspace = () => {
  if (!inputValue.value && selectedTags.value.length) {
    removeTag(selectedTags.value.length - 1)
  }
}

// 输入联想（防抖，组件卸载时取消）
const handleInput = debounce(async () => {
  const prefix = inputValue.value.trim()
  if (!prefix || prefix.length < 1) {
    suggestions.value = []
    return
  }
  try {
    const res = await suggestTags({ prefix, limit: 8 })
    if (res.data.code === 0 && res.data.data) {
      suggestions.value = res.data.data.map((t: any) => ({
        label: t.name,
        value: t.name,
        color: t.color,
        icon: t.icon,
        count: t.resourceCount,
        isOfficial: t.isOfficial,
      }))
      res.data.data.forEach((t: any) => {
        if (t.color && t.name) tagColorMap.set(t.name, t.color)
        if (t.icon && t.name) tagIconMap.set(t.name, t.icon)
      })
    }
  } catch {
    suggestions.value = []
  }
}, 300)

// ========== Explorer 弹窗 ==========
const toggleExplorer = () => {
  if (explorerVisible.value) {
    explorerVisible.value = false
    return
  }
  // 计算弹窗位置：优先下方，空间不够放上方，再不够用最大可用空间
  const btn = selectorRef.value?.querySelector('.more-btn') as HTMLElement
  if (btn) {
    const rect = btn.getBoundingClientRect()
    const panelW = 360
    const panelMaxH = 420
    const gap = 8
    const viewW = window.innerWidth
    const viewH = window.innerHeight

    // 垂直：下方可用空间 vs 上方可用空间
    const spaceBelow = viewH - rect.bottom - gap
    const spaceAbove = rect.top - gap
    let top: number
    let maxHeight: number

    if (spaceBelow >= panelMaxH) {
      // 下方空间充足
      top = rect.bottom + gap
      maxHeight = panelMaxH
    } else if (spaceAbove >= panelMaxH) {
      // 上方空间充足
      top = rect.top - panelMaxH - gap
      maxHeight = panelMaxH
    } else if (spaceBelow >= spaceAbove) {
      // 下方更大，贴底
      top = rect.bottom + gap
      maxHeight = Math.max(spaceBelow, 200)
    } else {
      // 上方更大，贴顶
      maxHeight = Math.max(spaceAbove, 200)
      top = rect.top - maxHeight - gap
    }

    // 水平：不超出左右边界
    let left = rect.left
    if (left + panelW > viewW - gap) left = viewW - panelW - gap
    if (left < gap) left = gap

    panelStyle.value = {
      position: 'fixed',
      top: `${top}px`,
      left: `${left}px`,
      maxHeight: `${maxHeight}px`,
      zIndex: '99999',
    }
  }
  suppressClose = true
  explorerVisible.value = true
  requestAnimationFrame(() => {
    suppressClose = false
  })
  loadExplorerData()
}

const handleExplorerSearch = debounce(async () => {
  const q = explorerSearch.value.trim()
  if (!q) {
    explorerResults.value = []
    return
  }
  try {
    const res = await suggestTags({ prefix: q, limit: 20 })
    if (res.data.code === 0 && res.data.data) {
      explorerResults.value = res.data.data
      res.data.data.forEach((t: any) => {
        if (t.color && t.name) tagColorMap.set(t.name, t.color)
        if (t.icon && t.name) tagIconMap.set(t.name, t.icon)
      })
    }
  } catch {
    explorerResults.value = []
  }
}, 300)

const loadExplorerData = async () => {
  try {
    const [hotRes, allRes] = await Promise.all([
      getHotTagsVo({ limit: 20 }),
      listTags({ targetType: props.targetType }),
    ])
    if (hotRes.data.code === 0 && hotRes.data.data) {
      explorerHotTags.value = hotRes.data.data
      hotRes.data.data.forEach((t: any) => {
        if (t.color && t.name) tagColorMap.set(t.name, t.color)
        if (t.icon && t.name) tagIconMap.set(t.name, t.icon)
      })
    }
    if (allRes.data.code === 0 && allRes.data.data) {
      explorerAllTags.value = allRes.data.data ?? []
    }
  } catch {
    // ignore
  }
}

// 全局点击关闭弹窗（用标志位防止刚打开时被同一 click 事件关闭）
let suppressClose = false

const handleDocClick = (e: MouseEvent) => {
  if (suppressClose) return
  const target = e.target as HTMLElement
  if (explorerVisible.value && !target.closest('.explorer-panel') && !target.closest('.more-btn')) {
    explorerVisible.value = false
  }
}

// 加载热门标签（内联推荐）
onMounted(async () => {
  document.addEventListener('click', handleDocClick)
  try {
    const res = await getHotTagsVo({ limit: 8 })
    if (res.data.code === 0 && res.data.data) {
      hotTags.value = res.data.data
      res.data.data.forEach((t: any) => {
        if (t.color && t.name) tagColorMap.set(t.name, t.color)
        if (t.icon && t.name) tagIconMap.set(t.name, t.icon)
      })
    }
  } catch {
    // ignore
  }
})

onBeforeUnmount(() => {
  document.removeEventListener('click', handleDocClick)
  // 取消挂起的防抖请求，避免组件卸载后仍触发（T-F20）
  handleInput.cancel?.()
  handleExplorerSearch.cancel?.()
})
</script>

<style scoped>
.tag-selector {
  display: flex;
  flex-direction: column;
  gap: 8px;
  width: 100%;
  position: relative;
}

/* ========== 标签输入框 ========== */
.tag-input-box {
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  gap: 6px;
  min-height: 40px;
  padding: 6px 10px;
  border: 1px solid #d9d9d9;
  border-radius: 8px;
  background: #fff;
  cursor: text;
  transition: border-color 0.2s, box-shadow 0.2s;
}
.tag-input-box.focused {
  border-color: #4096ff;
  box-shadow: 0 0 0 2px rgba(64, 150, 255, 0.15);
}

.inline-tag {
  display: inline-flex;
  align-items: center;
  gap: 2px;
  padding: 2px 8px;
  border: 1px solid #d9d9d9;
  border-radius: 4px;
  background: #f5f5f5;
  font-size: 13px;
  line-height: 20px;
  white-space: nowrap;
  animation: tag-in 0.15s ease;
}
@keyframes tag-in {
  from { opacity: 0; transform: scale(0.9); }
  to { opacity: 1; transform: scale(1); }
}

.inline-tag-icon {
  font-size: 13px;
}

.inline-tag-close {
  display: inline-flex;
  align-items: center;
  justify-content: center;
  width: 16px;
  height: 16px;
  margin-left: 2px;
  font-size: 12px;
  line-height: 1;
  color: #999;
  cursor: pointer;
  border-radius: 2px;
  transition: color 0.15s, background 0.15s;
}
.inline-tag-close:hover {
  color: #ff4d4f;
  background: rgba(255, 77, 79, 0.08);
}

.tag-input {
  flex: 1;
  min-width: 80px;
  border: none;
  outline: none;
  background: transparent;
  font-size: 14px;
  line-height: 24px;
  padding: 0;
}

.input-count {
  font-size: 12px;
  color: #999;
  margin-left: auto;
  white-space: nowrap;
}

/* ========== 联想下拉 ========== */
.suggest-dropdown {
  position: absolute;
  top: 100%;
  left: 0;
  right: 0;
  margin-top: 4px;
  background: #fff;
  border: 1px solid #e8e8e8;
  border-radius: 8px;
  box-shadow: 0 6px 16px rgba(0, 0, 0, 0.08);
  z-index: 100;
  max-height: 240px;
  overflow-y: auto;
}

.suggest-item {
  display: flex;
  align-items: center;
  gap: 6px;
  padding: 8px 12px;
  cursor: pointer;
  font-size: 13px;
  transition: background 0.15s;
}
.suggest-item:hover {
  background: #f5f5f5;
}
.suggest-icon {
  font-size: 14px;
}
.suggest-dot {
  width: 8px;
  height: 8px;
  border-radius: 50%;
  flex-shrink: 0;
}
.suggest-name {
  flex: 1;
}
.suggest-official {
  color: #52c41a;
  font-size: 12px;
}
.suggest-count {
  font-size: 12px;
  color: #999;
}

/* ========== 更多按钮 & 热门推荐 ========== */
.more-row {
  display: flex;
  align-items: flex-start;
  gap: 12px;
  flex-wrap: wrap;
}

.more-btn {
  display: inline-flex;
  align-items: center;
  gap: 4px;
  padding: 4px 12px;
  border: 1px dashed #d9d9d9;
  border-radius: 6px;
  background: transparent;
  font-size: 13px;
  color: #666;
  cursor: pointer;
  white-space: nowrap;
  transition: border-color 0.2s, color 0.2s;
}
.more-btn:hover {
  border-color: #4096ff;
  color: #4096ff;
}

.hot-inline {
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  gap: 6px;
}
.hot-label {
  font-size: 12px;
  color: #999;
}
.hot-chip {
  display: inline-flex;
  align-items: center;
  gap: 2px;
  padding: 2px 10px;
  border: 1px solid #e8e8e8;
  border-radius: 12px;
  background: #fafafa;
  font-size: 12px;
  cursor: pointer;
  transition: border-color 0.2s, background 0.2s;
}
.hot-chip:hover {
  border-color: #4096ff;
  background: #f0f5ff;
}
.hot-icon {
  font-size: 12px;
}
.hot-count {
  font-size: 11px;
  color: #999;
  margin-left: 2px;
}

/* ========== Explorer 弹窗 ========== */
.panel-overlay {
  position: fixed;
  inset: 0;
  z-index: 99998;
}

.explorer-panel {
  width: 360px;
  background: rgba(255, 255, 255, 0.96);
  backdrop-filter: blur(20px);
  border: 1px solid rgba(0, 0, 0, 0.06);
  border-radius: 16px;
  box-shadow: 0 12px 32px rgba(0, 0, 0, 0.12);
  overflow-y: auto;
}

.panel-header {
  display: flex;
  justify-content: space-between;
  align-items: center;
  padding: 14px 16px 8px;
  font-size: 15px;
  font-weight: 600;
}
.panel-close {
  width: 24px;
  height: 24px;
  display: flex;
  align-items: center;
  justify-content: center;
  font-size: 18px;
  color: #999;
  cursor: pointer;
  border-radius: 4px;
  transition: background 0.15s;
}
.panel-close:hover {
  background: rgba(0, 0, 0, 0.04);
}

.panel-search {
  padding: 0 16px 10px;
}

.panel-section {
  padding: 0 16px 12px;
}
.section-title {
  font-size: 12px;
  font-weight: 600;
  color: #666;
  margin-bottom: 8px;
}

.tag-grid {
  display: flex;
  flex-wrap: wrap;
  gap: 6px;
}

.grid-tag {
  display: inline-flex;
  align-items: center;
  gap: 4px;
  padding: 4px 12px;
  border: 1px solid #e8e8e8;
  border-radius: 6px;
  background: #fafafa;
  font-size: 13px;
  cursor: pointer;
  transition: border-color 0.2s, background 0.2s, transform 0.1s;
}
.grid-tag:hover {
  border-color: #4096ff;
  background: #f0f5ff;
  transform: translateY(-1px);
}
.grid-tag.selected {
  border-color: #4096ff;
  background: #e6f4ff;
  color: #1677ff;
}
.grid-icon {
  font-size: 14px;
}
.grid-dot {
  width: 8px;
  height: 8px;
  border-radius: 50%;
  flex-shrink: 0;
}
.grid-count {
  font-size: 11px;
  color: #999;
}

.panel-empty {
  padding: 32px 16px;
  text-align: center;
  color: #999;
  font-size: 13px;
}

.panel-fade-enter-active,
.panel-fade-leave-active {
  transition: opacity 0.15s, transform 0.15s;
}
.panel-fade-enter-from,
.panel-fade-leave-to {
  opacity: 0;
  transform: translateY(-6px);
}
</style>
