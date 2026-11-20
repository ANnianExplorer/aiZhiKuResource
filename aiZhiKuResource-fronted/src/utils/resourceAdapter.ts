import defaultLogo from '@/assets/logo.png'
import type { ResourceCardModel } from '@/types/resource'
import { getDocumentCoverUrl } from '@/utils/documentCover'
import { RESOURCE_TYPE } from '@/constants/resource'
import { documentCoverRatio, resourceCoverRatio } from '@/utils/resourceCoverRatio'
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
    type: RESOURCE_TYPE.PICTURE,
    title: picture.name || '未命名资源',
    description: picture.introduction || '暂无简介，后续可在详情页完善资源描述。',
    coverUrl: picture.thumbnailUrl || picture.accessUrl || picture.url || defaultLogo,
    coverRatio: resourceCoverRatio(picture.picWidth, picture.picHeight),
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
  type: RESOURCE_TYPE.DOCUMENT,
  title: doc.title || '未命名文档',
  description: doc.description || '暂无简介',
  coverUrl: getDocumentCoverUrl(doc),
  coverRatio: documentCoverRatio,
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

/** 合并图片、文档与视频卡片并按创建时间倒序（首页「全部」） */
export const mergeResourceCards = (
  pictures: API.PictureVO[] = [],
  documents: API.DocumentVO[] = [],
  videos: API.VideoVO[] = [],
): ResourceCardModel[] => {
  const cards: ResourceCardModel[] = [
    ...pictureListToResourceCards(pictures),
    ...documentListToResourceCards(documents),
    ...videoListToResourceCards(videos),
  ]
  return cards.sort((a, b) => getResourceCreateTime(b) - getResourceCreateTime(a))
}

const getResourceCreateTime = (card: ResourceCardModel): number => {
  const raw = card.raw as API.PictureVO & API.DocumentVO
  if (!raw?.createTime) return 0
  return new Date(raw.createTime).getTime()
}

const getVideoMetaText = (video: API.VideoVO): string => {
  const parts: string[] = []
  if (video.fileFormat) parts.push(video.fileFormat.toUpperCase())
  if (video.duration) {
    const m = Math.floor(video.duration / 60)
    const s = video.duration % 60
    parts.push(`${m}:${s.toString().padStart(2, '0')}`)
  }
  if (video.fileSize) parts.push(formatFileSize(video.fileSize))
  return parts.join(' · ') || '视频资源'
}

export const videoToResourceCard = (video: API.VideoVO): ResourceCardModel<API.VideoVO> => ({
  id: video.id,
  type: RESOURCE_TYPE.VIDEO,
  title: video.title || '未命名视频',
  description: video.description || '暂无简介',
  coverUrl: video.thumbnailUrl || defaultLogo,
  coverRatio: resourceCoverRatio(video.width, video.height, '16 / 9'),
  category: video.categoryName || '默认',
  tags: (video.tags ?? []).map((t: API.TagVO | string) => (typeof t === 'string' ? t : t.name!)).filter(Boolean),
  authorName: video.user?.userName || '匿名用户',
  authorAvatar: video.user?.userAvatar,
  metaText: getVideoMetaText(video),
  fileSize: video.fileSize,
  raw: video,
})

export const videoListToResourceCards = (videos: API.VideoVO[] = []) =>
  videos.map(videoToResourceCard)
