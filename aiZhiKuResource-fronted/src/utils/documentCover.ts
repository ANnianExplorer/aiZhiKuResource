import defaultLogo from '@/assets/logo.png'
import { RESOURCE_TYPE } from '@/constants/resource'

const DOCUMENT_COVER_BY_FORMAT: Record<string, string> = {
  pdf: '/document/cover-pdf.svg',
  docx: '/document/cover-docx.svg',
  doc: '/document/cover-docx.svg',
  md: '/document/cover-md.svg',
}

/** 文档默认封面（public 静态资源，img 可直接加载） */
export const DEFAULT_DOCUMENT_COVER = '/document/cover-default.svg'

/** 仅信任浏览器可直接加载的缩略图 URL（排除 COS object key 等原始存储路径） */
export const isBrowserLoadableUrl = (url?: string): boolean => {
  const value = url?.trim()
  if (!value) return false
  return /^https?:\/\//i.test(value) || value.startsWith('data:') || value.startsWith('/')
}

/** 从标题后缀推断文档格式（fileFormat 缺失时的兜底） */
export const inferDocFormatFromTitle = (title?: string): string | undefined => {
  if (!title) return undefined
  const match = title.trim().match(/\.([a-z0-9]+)$/i)
  return match?.[1]?.toLowerCase()
}

/** 优先使用后端 fileFormat，否则从标题后缀推断 */
export const resolveDocumentFormat = (
  fileFormat?: string,
  title?: string,
): string | undefined => {
  const normalized = fileFormat?.trim().toLowerCase()
  if (normalized) return normalized
  return inferDocFormatFromTitle(title)
}

export type DocumentCoverInput = Pick<API.DocumentVO, 'thumbnailUrl' | 'fileFormat' | 'title'> | null

export function getDocumentCoverUrl(doc?: DocumentCoverInput): string {
  if (isBrowserLoadableUrl(doc?.thumbnailUrl)) {
    return doc!.thumbnailUrl!.trim()
  }
  const format = resolveDocumentFormat(doc?.fileFormat, doc?.title)
  if (format && DOCUMENT_COVER_BY_FORMAT[format]) {
    return DOCUMENT_COVER_BY_FORMAT[format]
  }
  return DEFAULT_DOCUMENT_COVER
}

/**
 * 互动列表（点赞/收藏）封面 — 与首页 DocumentCard 同一套 SVG 逻辑
 */
export function getInteractionListCoverUrl(item: {
  targetType?: string
  targetThumbnail?: string
  targetTitle?: string
  targetFileFormat?: string
}): string {
  if (item.targetType === RESOURCE_TYPE.DOCUMENT) {
    return getDocumentCoverUrl({
      thumbnailUrl: item.targetThumbnail,
      fileFormat: item.targetFileFormat,
      title: item.targetTitle,
    })
  }
  if (isBrowserLoadableUrl(item.targetThumbnail)) {
    return item.targetThumbnail!.trim()
  }
  return defaultLogo
}

/** 远程缩略图加载失败时回退到默认封面 */
export function handleInteractionCoverError(
  event: Event,
  item: { targetType?: string; targetTitle?: string; targetFileFormat?: string },
) {
  const img = event.target as HTMLImageElement | null
  if (!img) return
  img.onerror = null
  img.src =
    item.targetType === RESOURCE_TYPE.DOCUMENT
      ? getDocumentCoverUrl({
          fileFormat: item.targetFileFormat,
          title: item.targetTitle,
        })
      : defaultLogo
}
