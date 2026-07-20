import defaultLogo from '@/assets/logo.png'
import type { ResourceCardModel } from '@/types/resource'
import { getDocumentCoverUrl } from '@/utils/documentCover'
const getPictureMetaText = (picture: API.PictureVO) => {
  if (picture.picFormat && picture.picWidth && picture.picHeight) {
    return `${picture.picFormat.toUpperCase()} · ${picture.picWidth}x${picture.picHeight}`
  }
  if (picture.picFormat) {
    return picture.picFormat.toUpperCase()
  }
  return '资源'
}

export const pictureToResourceCard = (picture: API.PictureVO): ResourceCardModel<API.PictureVO> => {
  return {
    id: picture.id,
    type: 'picture',
    title: picture.name || '未命名资源',
    description: picture.introduction || '暂无简介，后续可在详情页完善资源描述。',
    coverUrl: picture.thumbnailUrl || picture.url || defaultLogo,
    category: picture.category || '默认',
    tags: picture.tags ?? [],
    authorName: picture.user?.userName || '匿名用户',
    authorAvatar: picture.user?.userAvatar,
    metaText: getPictureMetaText(picture),
    raw: picture,
  }
}

export const pictureListToResourceCards = (pictures: API.PictureVO[] = []) => {
  return pictures.map(pictureToResourceCard)
}

/** 文件大小格式化（字节 → 可读） */
const formatFileSize = (bytes?: number): string => {
  if (!bytes) return '未知大小'
  if (bytes < 1024) return `${bytes} B`
  if (bytes < 1024 * 1024) return `${(bytes / 1024).toFixed(1)} KB`
  return `${(bytes / (1024 * 1024)).toFixed(1)} MB`
}

const getDocumentMetaText = (doc: API.DocumentVO): string => {
  const parts: string[] = []
  if (doc.fileFormat) parts.push(doc.fileFormat.toUpperCase())
  if (doc.pageCount) parts.push(`${doc.pageCount} 页`)
  if (doc.fileSize) parts.push(formatFileSize(doc.fileSize))
  return parts.join(' · ') || '文档资源'
}

export const documentToResourceCard = (doc: API.DocumentVO): ResourceCardModel<API.DocumentVO> => ({
  id: doc.id,
  type: 'document',
  title: doc.title || '未命名文档',
  description: doc.description || '暂无简介',
  coverUrl: getDocumentCoverUrl(doc),
  category: doc.categoryName || '默认',
  tags: (doc.tags ?? []).map((t: API.TagVO | string) => (typeof t === 'string' ? t : t.name!)).filter(Boolean),
  authorName: doc.user?.userName || '匿名用户',
  authorAvatar: doc.user?.userAvatar,
  metaText: getDocumentMetaText(doc),
  fileSize: doc.fileSize,
  raw: doc,
})

export const documentListToResourceCards = (docs: API.DocumentVO[] = []) =>
  docs.map(documentToResourceCard)

/** 合并图片与文档卡片并按创建时间倒序（首页「全部」MVP） */
export const mergeResourceCards = (
  pictures: API.PictureVO[] = [],
  documents: API.DocumentVO[] = [],
): ResourceCardModel[] => {
  const cards: ResourceCardModel[] = [
    ...pictureListToResourceCards(pictures),
    ...documentListToResourceCards(documents),
  ]
  return cards.sort((a, b) => getResourceCreateTime(b) - getResourceCreateTime(a))
}

const getResourceCreateTime = (card: ResourceCardModel): number => {
  const raw = card.raw as API.PictureVO & API.DocumentVO
  if (!raw?.createTime) return 0
  return new Date(raw.createTime).getTime()
}

// TODO: video 模块完成后实现
// export const videoToResourceCard = (video: API.VideoVO): ResourceCardModel<API.VideoVO> => { ... }
