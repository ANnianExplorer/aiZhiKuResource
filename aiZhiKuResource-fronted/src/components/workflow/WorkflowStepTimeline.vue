<template>
  <div class="wf-timeline">
    <!-- 步骤 0：提交申请（固定） -->
    <div class="wf-step completed">
      <div class="step-dot">
        <CheckOutlined />
      </div>
      <div class="step-line" />
      <div class="step-body">
        <div class="step-title">提交申请</div>
        <div class="step-desc">
          <template v-if="instance.applicant">
            {{ instance.applicant.userName || '申请人' }}
          </template>
        </div>
        <div class="step-time">{{ formatTime(instance.createTime) }}</div>
      </div>
    </div>

    <!-- 中间步骤：遍历 approvalRecords -->
    <template v-for="(record, idx) in approvalRecords" :key="record.id || idx">
      <div
        class="wf-step"
        :class="{
          completed: record.action === 'approve',
          rejected: record.action === 'reject',
        }"
      >
        <div class="step-dot">
          <CheckOutlined v-if="record.action === 'approve'" />
          <CloseOutlined v-else />
        </div>
        <div
          class="step-line"
          :class="{ dashed: record.action === 'reject' }"
        />
        <div class="step-body">
          <div class="step-title">{{ record.stepName }}</div>
          <div class="step-desc">
            <span>{{ record.approverTypeText || '' }}</span>
            <span v-if="record.approver?.userName">
              · {{ record.approver.userName }}
            </span>
            <span :style="{ color: WF_ACTION_COLOR_MAP[record.action] || 'inherit' }">
              · {{ record.actionText || WF_ACTION_MAP[record.action] || record.action }}
            </span>
          </div>
          <div
            v-if="record.comment"
            class="step-comment"
          >"{{ record.comment }}"</div>
          <div class="step-time">{{ formatTime(record.createTime) }}</div>
        </div>
      </div>
    </template>

    <!-- 进行中节点（pending 时追加） -->
    <div v-if="instance.status === WF_STATUS_ENUM.PENDING" class="wf-step active">
      <div class="step-dot loading">
        <LoadingOutlined spin />
      </div>
      <div class="step-line dashed" />
      <div class="step-body">
        <div class="step-title active-title">
          {{ instance.currentStepName || '审核中' }}
        </div>
        <div class="step-desc">
          等待 {{ instance.currentStepName || '' }}审核
        </div>
      </div>
    </div>

    <!-- 已取消（从中间某步中断） -->
    <div v-if="instance.status === WF_STATUS_ENUM.CANCELED" class="wf-step canceled">
      <div class="step-dot canceled-dot">
        <MinusOutlined />
      </div>
      <div class="step-line dashed" />
      <div class="step-body">
        <div class="step-title canceled-title">已取消</div>
        <div class="step-desc">该申请已被取消</div>
        <div class="step-time">{{ formatTime(instance.updateTime) }}</div>
      </div>
    </div>

    <!-- 最终结果节点 -->
    <div
      v-if="instance.status === WF_STATUS_ENUM.APPROVED || instance.status === WF_STATUS_ENUM.REJECTED"
      class="wf-step"
      :class="{ completed: instance.status === WF_STATUS_ENUM.APPROVED, rejected: instance.status === WF_STATUS_ENUM.REJECTED }"
    >
      <div class="step-dot final-dot">
        <CheckOutlined v-if="instance.status === WF_STATUS_ENUM.APPROVED" />
        <CloseOutlined v-else />
      </div>
      <div class="step-body">
        <div class="step-title">
          {{ instance.status === WF_STATUS_ENUM.APPROVED ? '审核通过' : '审核拒绝' }}
        </div>
        <div class="step-time">{{ formatTime(instance.updateTime) }}</div>
      </div>
    </div>
  </div>
</template>

<script setup lang="ts">
import { computed } from 'vue'
import { CheckOutlined, CloseOutlined, MinusOutlined, LoadingOutlined } from '@ant-design/icons-vue'
import { WF_ACTION_COLOR_MAP, WF_ACTION_MAP, WF_STATUS_ENUM } from '@/constants/workflow'
import dayjs from 'dayjs'

const props = defineProps<{
  instance: API.WorkflowInstanceVO
}>()

const approvalRecords = computed(() => {
  const records = props.instance.approvalRecords ?? []
  return [...records].sort((a, b) => (a.step ?? 0) - (b.step ?? 0))
})

const formatTime = (time?: string) => {
  if (!time) return ''
  return dayjs(time).format('MM-DD HH:mm')
}
</script>

<style scoped>
.wf-timeline {
  padding: 16px 0;
}

.wf-step {
  display: flex;
  align-items: flex-start;
  gap: 12px;
  padding-bottom: 20px;
  position: relative;
}

.wf-step:last-child {
  padding-bottom: 0;
}

.step-dot {
  width: 32px;
  height: 32px;
  border-radius: 50%;
  display: flex;
  align-items: center;
  justify-content: center;
  font-size: 14px;
  flex-shrink: 0;
  background: rgba(0, 0, 0, 0.06);
  color: var(--az-text-tertiary);
  transition: all 0.3s ease;
}

.wf-step.completed .step-dot {
  background: var(--az-accent-strong);
  color: #fff;
}

.wf-step.rejected .step-dot {
  background: var(--az-error, #ff4d4f);
  color: #fff;
}

.wf-step.active .step-dot {
  background: var(--az-primary, #1890ff);
  color: #fff;
}

.wf-step.canceled .step-dot {
  background: var(--az-text-tertiary);
  color: #fff;
}

.step-dot.loading {
  background: rgba(24, 144, 255, 0.15);
  color: var(--az-primary, #1890ff);
  border: 2px solid var(--az-primary, #1890ff);
}

.step-dot.canceled-dot {
  background: rgba(0, 0, 0, 0.04);
  color: var(--az-text-tertiary);
  border: 2px dashed var(--az-border-subtle);
}

.step-line {
  position: absolute;
  left: 15px;
  top: 36px;
  bottom: 0;
  width: 2px;
  background: var(--az-border-subtle);
}

.wf-step.completed .step-line {
  background: var(--az-accent-strong);
}

.wf-step.rejected .step-line {
  background: var(--az-error, #ff4d4f);
}

.step-line.dashed {
  background: repeating-linear-gradient(
    to bottom,
    var(--az-border-subtle) 0,
    var(--az-border-subtle) 4px,
    transparent 4px,
    transparent 8px
  );
}

.wf-step:last-child .step-line {
  display: none;
}

.step-body {
  flex: 1;
  min-width: 0;
  padding-bottom: 4px;
}

.step-title {
  font-size: 14px;
  font-weight: 600;
  color: var(--az-text-primary);
  margin-bottom: 4px;
}

.step-title.active-title {
  color: var(--az-primary, #1890ff);
}

.step-title.canceled-title {
  color: var(--az-text-tertiary);
}

.step-desc {
  font-size: 13px;
  color: var(--az-text-secondary);
  line-height: 1.6;
}

.step-comment {
  margin-top: 6px;
  padding: 8px 12px;
  border-radius: 8px;
  font-size: 12px;
  color: var(--az-text-secondary);
  background: var(--az-surface-muted, rgba(0, 0, 0, 0.02));
  font-style: italic;
  line-height: 1.4;
}

.step-time {
  margin-top: 4px;
  font-size: 12px;
  color: var(--az-text-tertiary);
}
</style>
