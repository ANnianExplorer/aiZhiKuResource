export type ResourceType = 'picture' | 'document' | 'video' | 'template' | 'material' | 'ai'

export interface ResourceCardModel {
  id?: string | number
  type: ResourceType
  title: string
  description: string
  coverUrl: string
  category: string
  tags: string[]
  authorName: string
  authorAvatar?: string
  metaText: string
  raw: API.PictureVO
}
