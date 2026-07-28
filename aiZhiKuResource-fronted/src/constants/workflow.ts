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
