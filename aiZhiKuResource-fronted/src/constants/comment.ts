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

export const RESOURCE_TYPE_LABEL: Record<string, string> = {
  picture: '图片',
  document: '文档',
  video: '视频',
}
