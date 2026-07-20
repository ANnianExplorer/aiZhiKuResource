import type { Router } from 'vue-router'
import { showComingSoon } from '@/utils/featureFlag'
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
  if (targetType === 'picture') {
    router.push(`/picture/${targetId}`)
    return true
  }
  if (targetType === 'document') {
    router.push(`/document/${targetId}`)
    return true
  }
  if (targetType === 'video') {
    showComingSoon('视频')
    return false
  }
  return false
}
