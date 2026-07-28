<template>
  <div class="wf-approval-history">
    <template v-if="records.length > 0">
      <a-list
        :data-source="records"
        :split="false"
      >
        <template #renderItem="{ item }">
          <a-list-item>
            <a-list-item-meta>
              <template #avatar>
                <a-avatar :src="item.approver?.userAvatar" />
              </template>
              <template #title>
                <span class="history-title">
                  {{ item.approver?.userName || '未知用户' }}
                  <a-tag
                    v-if="item.approverTypeText"
                    size="small"
                    style="margin-left: 6px"
                  >{{ item.approverTypeText }}</a-tag>
                  <span
                    class="history-action"
                    :style="{ color: WF_ACTION_COLOR_MAP[item.action || ''] || 'inherit' }"
                  >
                    {{ item.actionText || WF_ACTION_MAP[item.action || ''] || item.action }}
                  </span>
                </span>
              </template>
              <template #description>
                <div class="history-detail">
                  <span class="history-step">{{ item.stepName }}</span>
                  <span v-if="item.comment" class="history-comment">
                    "{{ item.comment }}"
                  </span>
                  <span v-else class="history-no-comment">未填写意见</span>
                  <span class="history-time">
                    {{ formatTime(item.createTime) }}
                    <a-tooltip :title="item.createTime">
                      <span class="history-relative">{{ relativeTime(item.createTime) }}</span>
                    </a-tooltip>
                  </span>
                </div>
              </template>
            </a-list-item-meta>
          </a-list-item>
        </template>
      </a-list>
    </template>
    <a-empty
      v-else
      description="暂无审批记录，等待第一步审核"
      :image-style="{ height: '48px' }"
    />
  </div>
</template>

<script setup lang="ts">
import { computed } from 'vue'
import { WF_ACTION_COLOR_MAP, WF_ACTION_MAP } from '@/constants/workflow'
import dayjs from 'dayjs'
import relativeTimePlugin from 'dayjs/plugin/relativeTime'
import 'dayjs/locale/zh-cn'

dayjs.extend(relativeTimePlugin)
dayjs.locale('zh-cn')

const props = defineProps<{
  records: API.WorkflowApprovalVO[]
}>()

const records = computed(() => {
  return [...props.records].sort((a, b) => (a.step ?? 0) - (b.step ?? 0))
})

const formatTime = (time?: string) => {
  if (!time) return ''
  return dayjs(time).format('YYYY-MM-DD HH:mm')
}

const relativeTime = (time?: string) => {
  if (!time) return ''
  return dayjs(time).fromNow()
}
</script>

<style scoped>
.wf-approval-history {
  padding: 8px 0;
}

.history-title {
  display: flex;
  align-items: center;
  font-weight: 600;
  color: var(--az-text-primary);
}

.history-action {
  margin-left: 8px;
  font-size: 13px;
  font-weight: 500;
}

.history-detail {
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  gap: 8px;
  margin-top: 2px;
}

.history-step {
  font-size: 12px;
  color: var(--az-text-secondary);
}

.history-comment {
  font-size: 12px;
  color: var(--az-text-tertiary);
  font-style: italic;
  max-width: 240px;
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.history-no-comment {
  font-size: 12px;
  color: var(--az-text-tertiary);
  font-style: italic;
}

.history-time {
  font-size: 11px;
  color: var(--az-text-tertiary);
  margin-left: auto;
}

.history-relative {
  margin-left: 4px;
  color: var(--az-text-tertiary);
  cursor: help;
}
</style>
