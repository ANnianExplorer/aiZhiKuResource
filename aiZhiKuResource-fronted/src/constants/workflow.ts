import { RESOURCE_TYPE } from '@/constants/resource'

// 工作流实例状态枚举（对齐后端 WorkFlowInstanceStatusEnum）
export const WF_STATUS_ENUM = {
  PENDING: 'pending',
  APPROVED: 'approved',
  REJECTED: 'rejected',
  CANCELED: 'canceled',
} as const

export const WF_STATUS_MAP: Record<string, string> = {
  pending: '待审核',
  approved: '已通过',
  rejected: '已拒绝',
  canceled: '已取消',
}

// Tag 颜色映射（antd Tag color）
export const WF_STATUS_COLOR_MAP: Record<string, string> = {
  pending: 'processing',
  approved: 'success',
  rejected: 'error',
  canceled: 'default',
}

export const WF_STATUS_OPTIONS = Object.keys(WF_STATUS_MAP).map((key) => ({
  label: WF_STATUS_MAP[key],
  value: key,
}))

// 审批动作中文
export const WF_ACTION_MAP: Record<string, string> = {
  approve: '通过',
  reject: '拒绝',
}

// 审批动作颜色
export const WF_ACTION_COLOR_MAP: Record<string, string> = {
  approve: 'green',
  reject: 'red',
}

// 我的申请页 Tab（'' 表示全部）
export const WF_MY_TABS = [
  { key: '', label: '全部' },
  { key: 'pending', label: '待审核' },
  { key: 'approved', label: '已通过' },
  { key: 'rejected', label: '已拒绝' },
  { key: 'canceled', label: '已取消' },
] as const

// 审批人类型枚举值
export const WF_APPROVER_TYPE_ENUM = {
  SYSTEM_ADMIN: 'system_admin',
  SPACE_ADMIN: 'space_admin',
} as const

// 审批人类型中文
export const WF_APPROVER_TYPE_MAP: Record<string, string> = {
  [WF_APPROVER_TYPE_ENUM.SYSTEM_ADMIN]: '系统管理员',
  [WF_APPROVER_TYPE_ENUM.SPACE_ADMIN]: '团队空间管理员',
}

// 资源类型 → 详情页路由前缀
export const WF_BIZ_TYPE_ROUTE_PREFIX: Record<string, string> = {
  [RESOURCE_TYPE.PICTURE]: '/picture',
  [RESOURCE_TYPE.DOCUMENT]: '/document',
  [RESOURCE_TYPE.VIDEO]: '/video',
}

// 空间范围筛选（系统管理员专用，对应 spaceScope）
export const WF_SPACE_SCOPE_OPTIONS = [
  { label: '不限', value: undefined },
  { label: '公共库', value: 'public' },
  { label: '团队空间', value: 'space' },
]

// ═══ AI 预审（Task 15.5/16：工作流列表 AI 标签 + 审批详情抽屉）═══
// 对齐后端 AiAuditFinalVerdictEnum（ai_audit_record.finalVerdict / workflow_instance.aiVerdict）
// null/undefined = 未触发 AI 审核（resource_share 实例恒 null 属预期）
export const WF_AI_VERDICT_MAP: Record<string, string> = {
  auto_approve: 'AI 通过',
  auto_reject: 'AI 拒绝',
  escalate: 'AI 转人工',
  '': '未 AI 审核',
}

// 标签配色（antd Tag 预设色，⚠️ 无 danger 色，拒绝用 error——对齐 WF_STATUS_COLOR_MAP 模式）
// 通过=success / 拒绝=error / 转人工=warning / 未审核=default
export const wfAiVerdictTagType = (v?: string) =>
  v === 'auto_approve' ? 'success' : v === 'auto_reject' ? 'error' : v === 'escalate' ? 'warning' : 'default'
