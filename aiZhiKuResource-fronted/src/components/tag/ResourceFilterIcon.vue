<template>
  <svg class="resource-filter-icon" viewBox="0 0 24 24" aria-hidden="true" focusable="false">
    <use :href="`${spriteUrl}#${symbol}`" />
  </svg>
</template>

<script setup lang="ts">
import { computed } from 'vue'
import spriteUrl from '@/assets/resource-filter-icons.svg?url&no-inline'

const props = defineProps<{
  name?: string
  icon?: string
  kind?: 'category' | 'tag' | 'grid'
}>()

const symbols = [
  [/🎨|🖌|✏|设计素材|插画|水墨|油画|莫兰迪/u, 'palette'],
  [/📷|摄影/u, 'camera'],
  [/🤖|🚀|💬|科技|赛博|\bAI\b/iu, 'chip'],
  [/📄|📝|📊|文档|办公|模板/u, 'file'],
  [/🎬|🎮|视频|游戏/u, 'play'],
  [/🖥|📱|壁纸|样机|UI设计/iu, 'screen'],
  [/🏔|⛰|🏜|🖼|风景|山脉|背景/u, 'mountains'],
  [/👤|人像|头像/u, 'person'],
  [/🏛|🏙|🌉|🛣|建筑|城市/u, 'city'],
  [/⭐|✨|🌈|💡|💎|梦幻|霓虹|图标/u, 'sparkle'],
  [/☀|🌅|蓝天|日落/u, 'sun'],
  [/🌙|🌕|🖤|星空|夜景|暗黑/u, 'moon'],
  [/🌊|💧|海洋|瀑布/u, 'water'],
  [/🌲|🌳|🌿|🌸|🌾|森林|草原|花草|植被/u, 'leaf'],
  [/✈|旅行/u, 'travel'],
  [/🍜|☕|美食|咖啡/u, 'food'],
  [/⚽|运动/u, 'ball'],
] as const

const symbol = computed(() => {
  if (props.kind === 'grid') return 'grid'
  return symbols.find(([pattern]) => pattern.test(props.icon ?? ''))?.[1]
    ?? symbols.find(([pattern]) => pattern.test(props.name ?? ''))?.[1]
    ?? (props.kind === 'category' ? 'folder' : 'tag')
})
</script>

<style scoped>
.resource-filter-icon {
  width: 14px;
  height: 14px;
  flex: 0 0 14px;
  fill: none;
  stroke: currentColor;
  stroke-width: 1.65;
  stroke-linecap: round;
  stroke-linejoin: round;
}
</style>
