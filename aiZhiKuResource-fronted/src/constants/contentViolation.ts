/**
 * 内容安全违规/复核申请常量
 * 对齐后端：ContentViolationAppealStatusEnum / ContentViolationActionEnum
 */

// 复核申请状态值
export const APPEAL_STATUS_ENUM = {
  PENDING: 'pending',
  APPROVED: 'approved',
  REJECTED: 'rejected',
} as const

// 复核申请状态展示文案
export const APPEAL_STATUS_MAP: Record<string, string> = {
  [APPEAL_STATUS_ENUM.PENDING]: '复核中',
  [APPEAL_STATUS_ENUM.APPROVED]: '已同意恢复',
  [APPEAL_STATUS_ENUM.REJECTED]: '已驳回',
}

// 复核申请状态 Tag 颜色（ant-design 预设色）
export const APPEAL_STATUS_COLOR: Record<string, string> = {
  [APPEAL_STATUS_ENUM.PENDING]: 'processing',
  [APPEAL_STATUS_ENUM.APPROVED]: 'success',
  [APPEAL_STATUS_ENUM.REJECTED]: 'error',
}

// 复核申请状态下拉选项（筛选用，含空 = 全部）
export const APPEAL_STATUS_OPTIONS = Object.keys(APPEAL_STATUS_MAP).map((key) => ({
  label: APPEAL_STATUS_MAP[key],
  value: key,
}))
