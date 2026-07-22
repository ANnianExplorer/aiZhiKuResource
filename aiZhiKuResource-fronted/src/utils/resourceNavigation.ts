import type { Router } from 'vue-router'
import { RESOURCE_TYPE } from '@/constants/resource'

type ResourceTarget = {
  targetType?: string
  targetId?: number
}

/** 互动列表（点赞/收藏/评论）跳转到资源详情 */
export function goToResourceDetail(router: Router, item: ResourceTarget): boolean {
  const { targetType, targetId } = item
  if (!targetType || !targetId) {
    return false
  }
  if (targetType === RESOURCE_TYPE.PICTURE) {
    router.push(`/picture/${targetId}`)
    return true
  }
  if (targetType === RESOURCE_TYPE.DOCUMENT) {
    router.push(`/document/${targetId}`)
    return true
  }
  if (targetType === RESOURCE_TYPE.VIDEO) {
    router.push(`/video/${targetId}`)
    return true
  }
  return false
}
