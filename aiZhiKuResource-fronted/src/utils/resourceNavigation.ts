import { RESOURCE_TYPE } from '@/constants/resource'

type ResourceTarget = {
  targetType?: string
  targetId?: number
}

export function getResourceDetailPath(item: ResourceTarget): string | undefined {
  const { targetType, targetId } = item
  if (targetId && (
    targetType === RESOURCE_TYPE.PICTURE ||
    targetType === RESOURCE_TYPE.DOCUMENT ||
    targetType === RESOURCE_TYPE.VIDEO
  )) {
    return `/${targetType}/${targetId}`
  }
}
