// AI 审核记录/统计相关常量（对齐后端 domain/enums/ai/）
// ⚠️ 与 workflow.ts 的 WF_AI_VERDICT_MAP 并存：那是工作流上下文标签（"AI 通过"），
// 这里是记录页/统计页按后端枚举文本展示（"自动通过"）

// finalVerdict 最终裁决（AiAuditFinalVerdictEnum）
export const AI_VERDICT_MAP: Record<string, string> = {
  auto_approve: '自动通过',
  auto_reject: '自动拒绝',
  escalate: '转人工审核',
}

// finalVerdict 标签配色（antd Tag 预设色）
export const AI_VERDICT_COLOR_MAP: Record<string, string> = {
  auto_approve: 'success',
  auto_reject: 'error',
  escalate: 'warning',
}

export const AI_VERDICT_OPTIONS = Object.keys(AI_VERDICT_MAP).map((key) => ({
  label: AI_VERDICT_MAP[key],
  value: key,
}))

// auditPhase 预审阶段（AiAuditPhaseEnum）
export const AI_PHASE_MAP: Record<string, string> = {
  upload: '上传',
  share_apply: '分享申请',
  report_recheck: '举报复核',
  ims_review: 'IMS 疑似复核',
}

export const AI_PHASE_OPTIONS = Object.keys(AI_PHASE_MAP).map((key) => ({
  label: AI_PHASE_MAP[key],
  value: key,
}))

// 主记录 status
export const AI_RECORD_STATUS_MAP: Record<string, string> = {
  completed: '完成',
  failed: '失败',
}

export const AI_RECORD_STATUS_OPTIONS = Object.keys(AI_RECORD_STATUS_MAP).map((key) => ({
  label: AI_RECORD_STATUS_MAP[key],
  value: key,
}))

// Agent 子任务 suggestion（AiAuditSuggestionEnum）
export const AI_SUGGESTION_MAP: Record<string, string> = {
  pass: '通过',
  review: '复审',
  block: '拦截',
}

// Agent suggestion 标签配色
export const AI_SUGGESTION_COLOR_MAP: Record<string, string> = {
  pass: 'success',
  review: 'warning',
  block: 'error',
}

// 决策 Agent 固定明细行名（子表 agentName 约定，对齐后端 AiAuditRecordServiceImpl.DECISION_AGENT_NAME）
export const AI_DECISION_AGENT_NAME = 'decision'

// Agent 名 → 中文标签（content_safety/semantic/meta_info 三个子 Agent；decision 单独处理）
export const AI_AGENT_NAME_MAP: Record<string, string> = {
  content_safety: '内容安全 Agent',
  semantic: '语义理解 Agent',
  meta_info: '元信息 Agent',
  decision: '决策 Agent',
}
