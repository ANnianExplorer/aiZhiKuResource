<template>
  <a-modal
    :open="visible"
    :title="isApprove ? '通过审批' : '拒绝审批'"
    :ok-text="isApprove ? '通过' : '拒绝'"
    :ok-button-props="{ danger: !isApprove, disabled: !canSubmit }"
    cancel-text="取消"
    @ok="handleSubmit"
    @cancel="$emit('cancel')"
    :confirm-loading="submitting"
    width="480px"
    destroy-on-close
  >
    <a-form layout="vertical">
      <a-form-item label="审核原因（必填）" required>
        <!-- 快捷模板 -->
        <div class="quick-templates">
          <a-tag
            v-for="tpl in quickTemplates"
            :key="tpl"
            :color="isApprove ? 'green' : 'red'"
            class="quick-tag"
            @click="comment = tpl"
          >
            {{ tpl }}
          </a-tag>
        </div>
        <a-textarea
          v-model:value="comment"
          :placeholder="isApprove ? '请输入审批通过原因' : '请输入拒绝原因，供申请人修改后重新提交'"
          :rows="4"
          :maxlength="500"
          show-count
        />
      </a-form-item>
    </a-form>
  </a-modal>
</template>

<script setup lang="ts">
import { computed, ref, watch } from 'vue'

const props = defineProps<{
  visible: boolean
  isApprove: boolean
  /** 当前步骤名称，用于生成快捷审核原因（如"团队管理员审核"） */
  stepName?: string
}>()

const emit = defineEmits<{
  (e: 'submit', payload: { comment: string }): void
  (e: 'cancel'): void
}>()

const comment = ref('')
const submitting = ref(false)

const canSubmit = computed(() => comment.value.trim().length > 0)

const quickTemplates = computed(() => {
  const role = props.stepName || '审核'
  if (props.isApprove) {
    return [`${role}通过`, '内容符合规范，予以通过', '已确认，同意发布']
  }
  return [`${role}不通过`, '内容不符合规范，请修改后重新提交', '包含违规内容，拒绝发布']
})

const handleSubmit = async () => {
  if (!canSubmit.value) return
  submitting.value = true
  try {
    emit('submit', { comment: comment.value.trim() })
  } finally {
    // parent handles close/reset
  }
}

watch(
  () => props.visible,
  (v) => {
    if (!v) {
      comment.value = ''
      submitting.value = false
    }
  },
)

defineExpose({ reset: () => { comment.value = ''; submitting.value = false } })
</script>

<style scoped>
.quick-templates {
  display: flex;
  flex-wrap: wrap;
  gap: 6px;
  margin-bottom: 10px;
}

.quick-tag {
  cursor: pointer;
  user-select: none;
  transition: opacity 0.2s;
}

.quick-tag:hover {
  opacity: 0.8;
}
</style>
