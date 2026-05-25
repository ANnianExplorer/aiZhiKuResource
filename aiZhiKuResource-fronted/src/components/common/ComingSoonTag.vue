<template>
  <button class="coming-soon-tag" type="button" @click="showComingSoon(label)">
    <slot>{{ label }}</slot>
    <small>待开发</small>
  </button>
</template>

<script setup lang="ts">
import { showComingSoon } from '@/utils/featureFlag'

withDefaults(
  defineProps<{
    label?: string
  }>(),
  {
    label: '功能',
  },
)
</script>

<style scoped>
.coming-soon-tag {
  min-height: 34px;
  display: inline-flex;
  align-items: center;
  gap: 8px;
  padding: 0 12px;
  border: 1px solid var(--az-border-subtle);
  border-radius: var(--az-radius-pill);
  color: var(--az-text-secondary);
  background: rgba(255, 255, 255, 0.46);
  cursor: pointer;
  opacity: 0.72;
  transition: all var(--az-duration-base) var(--az-ease-soft);
}

.coming-soon-tag:hover {
  color: var(--az-text-primary);
  background: rgba(255, 255, 255, 0.82);
  transform: translateY(-2px);
}

.coming-soon-tag small {
  color: var(--az-text-tertiary);
  font-size: 11px;
}
</style>
