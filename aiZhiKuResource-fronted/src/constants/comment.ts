export const COMMENT_STATUS = {
  PENDING: 0,
  APPROVED: 1,
  REJECTED: 2,
  HIDDEN: 3,
} as const

export const COMMENT_STATUS_LABEL: Record<number, string> = {
  [COMMENT_STATUS.PENDING]: '待审核',
  [COMMENT_STATUS.APPROVED]: '已通过',
  [COMMENT_STATUS.REJECTED]: '已拒绝',
  [COMMENT_STATUS.HIDDEN]: '已隐藏',
}

export const COMMENT_STATUS_COLOR: Record<number, string> = {
  [COMMENT_STATUS.PENDING]: 'orange',
  [COMMENT_STATUS.APPROVED]: 'green',
  [COMMENT_STATUS.REJECTED]: 'red',
  [COMMENT_STATUS.HIDDEN]: 'default',
}

// ⚠️ 2026-08-07：RESOURCE_TYPE_LABEL 统一从 resource.ts 导入（原重复定义已收敛，键为裸字符串）
export { RESOURCE_TYPE_LABEL } from './resource'
