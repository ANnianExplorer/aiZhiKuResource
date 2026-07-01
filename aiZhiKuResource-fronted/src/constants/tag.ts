/**
 * 标签模块常量
 * 单一事实来源：所有标签相关魔法数字、枚举标签统一在此定义
 */

/** 每个资源最多可绑定的标签数量（与后端 MAX_TAGS_PER_RESOURCE 保持一致） */
export const MAX_TAGS_PER_RESOURCE = 5

/** 标签来源 */
export const TAG_SOURCE = {
  SYSTEM: 'system',
  USER: 'user',
} as const

export const TAG_SOURCE_LABEL: Record<string, string> = {
  system: '系统预设',
  user: '用户创建',
}

export const TAG_SOURCE_COLOR: Record<string, string> = {
  system: 'blue',
  user: 'orange',
}

/** 标签状态 */
export const TAG_STATUS = {
  DISABLED: 0,
  ENABLED: 1,
} as const

export const TAG_STATUS_LABEL: Record<number, string> = {
  0: '停用',
  1: '启用',
}

/** 审核状态 */
export const TAG_REVIEW_STATUS_LABEL = (status: number) => (status === 1 ? '已通过' : '待审核')
export const TAG_REVIEW_STATUS_COLOR = (status: number) => (status === 1 ? 'green' : 'orange')

/** 图表调色板（多处复用） */
export const CHART_PALETTE = [
  '#5470c6',
  '#91cc75',
  '#fac858',
  '#ee6666',
  '#73c0de',
  '#3ba272',
  '#fc8452',
  '#9a60b4',
  '#ea7ccc',
  '#48b8d0',
  '#2ec7c9',
  '#b6a2de',
  '#ffb980',
  '#d87c7c',
  '#8d98b3',
]

/**
 * 为颜色值附加透明度后缀（十六进制 alpha 两位）
 * @param color 如 '#ff4d4f'
 * @param hex   两位十六进制 alpha，如 '40'、'10'
 */
export const withAlpha = (color: string, hex: string) => `${color}${hex}`
