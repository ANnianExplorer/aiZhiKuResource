import { SPACE_TYPE_ENUM } from '@/constants/space'

/** 首发单视频上限 20 MiB（与后端 upload-admission.limits.video-max-bytes 对齐） */
export const VIDEO_MAX_FILE_SIZE_MB = 20
/** 首发仅支持 MP4（存量其他格式保留读取能力） */
export const VIDEO_ACCEPT_FORMATS = '.mp4'

export interface VideoVisibilityOption {
  label: string
  value: string
}

export function getVideoVisibilityOptions(spaceType?: number | null): VideoVisibilityOption[] {
  if (spaceType == null) return [{ label: '公开分享', value: 'shared' }]
  if (spaceType === SPACE_TYPE_ENUM.PRIVATE) {
    return [
      { label: '仅自己可见', value: 'private' },
      { label: '公开分享', value: 'shared' },
    ]
  }
  if (spaceType === SPACE_TYPE_ENUM.TEAM) {
    return [
      { label: '团队可见', value: 'team' },
      { label: '公开分享', value: 'shared' },
    ]
  }
  return [{ label: '公开分享', value: 'shared' }]
}

export function getDefaultVideoVisibility(spaceType?: number | null): string {
  if (spaceType == null) return 'shared'
  if (spaceType === SPACE_TYPE_ENUM.TEAM) return 'team'
  return 'private'
}

export function normalizeVideoVisibility(
  visibility?: string,
  spaceType?: number | null,
  inSpace?: boolean,
): string {
  if (!inSpace || spaceType == null) return 'shared'
  const options = getVideoVisibilityOptions(spaceType)
  if (visibility && options.some((o) => o.value === visibility)) return visibility
  return getDefaultVideoVisibility(spaceType)
}

/** 审核状态 */
export const VIDEO_REVIEW_STATUS_ENUM = {
  REVIEWING: 0,
  PASS: 1,
  REJECT: 2,
  CANCELED: 3,
} as const

export const VIDEO_REVIEW_STATUS_MAP: Record<number, string> = {
  [VIDEO_REVIEW_STATUS_ENUM.REVIEWING]: '待审核',
  [VIDEO_REVIEW_STATUS_ENUM.PASS]: '已通过',
  [VIDEO_REVIEW_STATUS_ENUM.REJECT]: '已拒绝',
  [VIDEO_REVIEW_STATUS_ENUM.CANCELED]: '已取消',
}

export const VIDEO_REVIEW_STATUS_OPTIONS = [
  { value: VIDEO_REVIEW_STATUS_ENUM.REVIEWING, label: '待审核' },
  { value: VIDEO_REVIEW_STATUS_ENUM.PASS, label: '已通过' },
  { value: VIDEO_REVIEW_STATUS_ENUM.REJECT, label: '已拒绝' },
  { value: VIDEO_REVIEW_STATUS_ENUM.CANCELED, label: '已取消' },
]

/** 转码状态文案映射 */
export const TRANSCODE_STATUS_MAP: Record<string, string> = {
  pending: '等待转码',
  processing: '转码中',
  completed: '转码完成',
  failed: '转码失败',
}

/** 视频格式 badge 样式映射 */
export const VIDEO_FORMAT_ICONS: Record<string, string> = {
  mp4: '🎬',
  avi: '📼',
  mov: '🎥',
  mkv: '📦',
  wmv: '📹',
  flv: '📺',
}
