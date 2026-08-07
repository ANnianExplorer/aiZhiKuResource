<template>
  <div class="ai-agent-cards">
    <a-spin :spinning="loading">
      <template v-if="details.length">
        <div
          v-for="d in details"
          :key="d.id ?? `${d.agentName}-${d.recordId}`"
          class="agent-card"
          :class="{ degraded: d.failed === 1 }"
        >
          <div class="agent-card-header">
            <span class="agent-name">
              {{ AI_AGENT_NAME_MAP[d.agentName || ''] || d.agentName || '未知 Agent' }}
            </span>
            <a-tag v-if="d.agentName === AI_DECISION_AGENT_NAME" color="purple">最终裁决</a-tag>
            <a-tag v-if="d.suggestion" :color="AI_SUGGESTION_COLOR_MAP[d.suggestion] || 'default'">
              {{ AI_SUGGESTION_MAP[d.suggestion] || d.suggestion }}
            </a-tag>
            <a-tag v-if="d.confidence != null" color="blue">置信度 {{ d.confidence }}</a-tag>
            <a-tag v-if="d.score != null" color="cyan">评分 {{ d.score }}</a-tag>
            <a-tag v-if="d.failed === 1" color="red">降级兜底</a-tag>
          </div>

          <a-typography-paragraph
            v-if="d.reason"
            class="agent-reason"
            :ellipsis="{ rows: 3, expandable: true }"
          >
            {{ d.reason }}
          </a-typography-paragraph>
          <span v-else class="no-reason">无结论说明</span>

          <!-- 证据（metadata JSON，可折叠） -->
          <a-collapse v-if="d.metadata" ghost class="agent-meta">
            <a-collapse-panel key="meta" :show-arrow="false">
              <template #header>
                <span class="agent-meta-title">证据详情</span>
              </template>
              <pre class="agent-meta-body">{{
                typeof d.metadata === 'string' ? d.metadata : JSON.stringify(d.metadata, null, 2)
              }}</pre>
            </a-collapse-panel>
          </a-collapse>
        </div>
      </template>
      <a-empty v-else-if="!loading" description="无 Agent 明细" />
    </a-spin>
  </div>
</template>

<script setup lang="ts">
import { AI_AGENT_NAME_MAP, AI_DECISION_AGENT_NAME, AI_SUGGESTION_COLOR_MAP, AI_SUGGESTION_MAP } from '@/constants/aiAudit'

defineProps<{
  details: API.AiAuditAgentResult[]
  loading?: boolean
}>()
</script>

<style scoped>
.ai-agent-cards {
  display: flex;
  flex-direction: column;
  gap: 10px;
  margin-top: 4px;
}

.agent-card {
  border: 1px solid var(--az-border-subtle);
  border-radius: var(--az-radius-md, 8px);
  padding: 10px 12px;
  background: rgba(255, 255, 255, 0.6);
}

.agent-card.degraded {
  border-left: 3px solid #ff4d4f;
}

.agent-card-header {
  display: flex;
  align-items: center;
  flex-wrap: wrap;
  gap: 6px;
}

.agent-name {
  font-size: 13px;
  font-weight: 700;
  color: var(--az-text-primary);
  margin-right: 2px;
}

.agent-reason {
  margin: 8px 0 0;
  font-size: 13px;
  color: var(--az-text-secondary);
  white-space: pre-wrap;
}

.no-reason {
  display: block;
  margin-top: 8px;
  font-size: 12px;
  color: var(--az-text-tertiary);
  font-style: italic;
}

.agent-meta {
  margin-top: 4px;
}

.agent-meta-title {
  font-size: 12px;
  color: var(--az-text-tertiary);
}

.agent-meta-body {
  margin: 4px 0 0;
  padding: 8px;
  border-radius: 6px;
  background: rgba(0, 0, 0, 0.03);
  font-size: 12px;
  line-height: 1.6;
  white-space: pre-wrap;
  word-break: break-all;
  max-height: 220px;
  overflow: auto;
  color: var(--az-text-secondary);
}
</style>
