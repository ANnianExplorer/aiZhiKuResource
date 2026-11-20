import { SPACE_TYPE_ENUM } from '@/constants/space'

/** 文档审核状态（对齐后端 DocumentReviewStatusEnum） */
export const DOC_REVIEW_STATUS_ENUM = {
  REVIEWING: 0,
  PASS: 1,
  REJECT: 2,
  CANCELED: 3,
}

export const DOC_REVIEW_STATUS_MAP: Record<number, string> = {
  0: '待审核',
  1: '通过',
  2: '拒绝',
  3: '取消',
}

export const DOC_REVIEW_STATUS_OPTIONS = Object.keys(DOC_REVIEW_STATUS_MAP).map((key) => {
  const typedKey = Number(key)
  return {
    label: DOC_REVIEW_STATUS_MAP[typedKey],
    value: typedKey,
  }
})

/** 文档可见性 */
export const DOC_VISIBILITY_ENUM = {
  PRIVATE: 'private',
  SHARED: 'shared',
  TEAM: 'team',
} as const

export const DOC_VISIBILITY_OPTION_PRIVATE = {
  label: '仅自己可见',
  value: DOC_VISIBILITY_ENUM.PRIVATE,
}

export const DOC_VISIBILITY_OPTION_SHARED = {
  label: '公开分享',
  value: DOC_VISIBILITY_ENUM.SHARED,
}

export const DOC_VISIBILITY_OPTION_TEAM = {
  label: '团队可见',
  value: DOC_VISIBILITY_ENUM.TEAM,
}

/** 全部可见性（管理端等场景） */
export const DOC_VISIBILITY_OPTIONS = [
  DOC_VISIBILITY_OPTION_SHARED,
  DOC_VISIBILITY_OPTION_PRIVATE,
  DOC_VISIBILITY_OPTION_TEAM,
]

export const DOC_VISIBILITY_VALUES = DOC_VISIBILITY_OPTIONS.map((o) => o.value)

type DocVisibilityOption = { label: string; value: string }

/**
 * 按上传场景返回可见性选项
 * - 公共库（无 spaceId）：不展示选择器，固定 shared
 * - 私密空间：仅自己可见 / 公开分享
 * - 团队空间：仅自己可见 / 团队可见 / 公开分享
 */
export function getDocVisibilityOptions(spaceType?: number | null): DocVisibilityOption[] {
  if (spaceType === SPACE_TYPE_ENUM.TEAM) {
    return [DOC_VISIBILITY_OPTION_PRIVATE, DOC_VISIBILITY_OPTION_TEAM, DOC_VISIBILITY_OPTION_SHARED]
  }
  if (spaceType === SPACE_TYPE_ENUM.PRIVATE) {
    return [DOC_VISIBILITY_OPTION_PRIVATE, DOC_VISIBILITY_OPTION_SHARED]
  }
  return []
}

/** 公共库固定 shared；空间内按类型取默认可见性 */
export function getDefaultDocVisibility(spaceType?: number | null): string {
  if (spaceType === SPACE_TYPE_ENUM.TEAM) {
    return DOC_VISIBILITY_ENUM.TEAM
  }
  if (spaceType === SPACE_TYPE_ENUM.PRIVATE) {
    return DOC_VISIBILITY_ENUM.PRIVATE
  }
  return DOC_VISIBILITY_ENUM.SHARED
}

/** 将可见性校正到当前空间允许的取值内 */
export function normalizeDocVisibility(
  visibility: string | undefined,
  spaceType?: number | null,
  inSpace?: boolean,
): string {
  if (!inSpace) {
    return DOC_VISIBILITY_ENUM.SHARED
  }
  const options = getDocVisibilityOptions(spaceType)
  const allowed = options.map((o) => o.value)
  if (visibility && allowed.includes(visibility)) {
    return visibility
  }
  return getDefaultDocVisibility(spaceType)
}

/** 支持的文档格式（上传 & 筛选） */
export const DOC_FORMAT_OPTIONS = [
  { label: 'PDF', value: 'pdf' },
  { label: 'Word-docx', value: 'docx' },
  { label: 'Word-doc', value: 'doc' },
  { label: 'Markdown', value: 'md' },
]

/** 首发单文档上限 5 MiB（与后端 upload-admission.limits.document-max-bytes 对齐） */
export const DOC_MAX_FILE_SIZE_MB = 5
