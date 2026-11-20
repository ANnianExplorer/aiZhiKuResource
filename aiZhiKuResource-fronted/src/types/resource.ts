export type ResourceType = 'picture' | 'document' | 'video' | 'template' | 'material' | 'ai'

export interface ResourceCardModel<T = API.PictureVO | API.DocumentVO | API.VideoVO> {
  id?: string | number
  type: ResourceType
  title: string
  description: string
  coverUrl: string
  coverRatio?: string | number
  category: string
  tags: string[]
  authorName: string
  authorAvatar?: string
  metaText: string
  fileSize?: number
  raw: T
}
