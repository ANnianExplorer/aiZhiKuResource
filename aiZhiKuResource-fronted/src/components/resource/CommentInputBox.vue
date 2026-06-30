<template>
  <div class="comment-input-area">
    <a-avatar :size="36" :src="loginUserStore.loginUser.userAvatar" />
    <div class="input-wrapper">
      <a-textarea
        v-model:value="textModel"
        :placeholder="placeholder"
        :rows="2"
        :maxlength="2000"
        show-count
      />
      <div class="input-actions">
        <span class="input-hint">{{ textModel.length }}/2000</span>
        <a-button
          type="primary"
          size="small"
          :disabled="!textModel.trim()"
          :loading="loading"
          @click="$emit('submit')"
        >
          {{ submitLabel }}
        </a-button>
      </div>
    </div>
  </div>
</template>

<script setup lang="ts">
import { computed } from 'vue'
import { useLoginUserStore } from '@/stores/useLoginUserStore'

const props = defineProps<{
  modelValue: string
  placeholder?: string
  loading?: boolean
  submitLabel?: string
}>()

const emit = defineEmits<{
  (e: 'update:modelValue', value: string): void
  (e: 'submit'): void
}>()

const loginUserStore = useLoginUserStore()

const textModel = computed({
  get: () => props.modelValue,
  set: (v) => emit('update:modelValue', v),
})
</script>

<style scoped>
.comment-input-area {
  display: flex;
  gap: 12px;
  align-items: flex-start;
}

.input-wrapper {
  flex: 1;
  min-width: 0;
}

.input-wrapper :deep(.ant-input-textarea) {
  border-radius: 14px;
  background: rgba(255, 255, 255, 0.5);
  border: 1px solid var(--az-border-subtle);
  transition: all 0.2s ease;
}

.input-wrapper :deep(.ant-input-textarea:hover),
.input-wrapper :deep(.ant-input-textarea-focused) {
  border-color: var(--az-accent);
  background: rgba(255, 255, 255, 0.72);
}

.input-wrapper :deep(.ant-input-textarea textarea) {
  border: none;
  box-shadow: none;
  background: transparent;
}

.input-wrapper :deep(.ant-input-textarea-count) {
  font-size: 11px;
  color: var(--az-text-tertiary);
}

.input-actions {
  display: flex;
  align-items: center;
  justify-content: space-between;
  margin-top: 8px;
}

.input-hint {
  font-size: 12px;
  color: var(--az-text-tertiary);
}
</style>
