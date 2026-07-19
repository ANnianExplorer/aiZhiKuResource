import { computed, type ComputedRef, type Ref } from 'vue'
import { SPACE_PERMISSION_ENUM } from '@/constants/space'

export type SpacePermission = (typeof SPACE_PERMISSION_ENUM)[keyof typeof SPACE_PERMISSION_ENUM]

/**
 * 根据后端返回的 permissionList 判断当前用户是否拥有指定空间权限
 */
export function hasSpacePermission(
  permissionList: string[] | undefined,
  permission: SpacePermission
): boolean {
  return (permissionList ?? []).includes(permission)
}

/**
 * 创建响应式空间权限检查器（用于 SpaceVO / PictureVO 等带 permissionList 的对象）
 */
export function createSpacePermissionChecker(
  permissionList: Ref<string[] | undefined>,
  permission: SpacePermission
): ComputedRef<boolean> {
  return computed(() => hasSpacePermission(permissionList.value, permission))
}
