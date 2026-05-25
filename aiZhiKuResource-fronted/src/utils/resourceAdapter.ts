import defaultLogo from '@/assets/logo.png'
import type { ResourceCardModel } from '@/types/resource'

const getPictureMetaText = (picture: API.PictureVO) => {
  if (picture.picFormat && picture.picWidth && picture.picHeight) {
    return `${picture.picFormat.toUpperCase()} · ${picture.picWidth}x${picture.picHeight}`
  }
  if (picture.picFormat) {
    return picture.picFormat.toUpperCase()
  }
  return '资源'
}

export const pictureToResourceCard = (picture: API.PictureVO): ResourceCardModel => {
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
