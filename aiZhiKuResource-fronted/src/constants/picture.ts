/**
 * 图片审核状态
 */
export const PIC_REVIEW_STATUS_ENUM = {
  REVIEWING: 0,
  PASS: 1,
  REJECT: 2,
  CANCELED: 3,
}

/**
 * 图片审核状态文案
 */
export const PIC_REVIEW_STATUS_MAP = {
  0: '待审核',
  1: '通过',
  2: '拒绝',
  3: '取消',
}

/**
 * 图片审核下拉表单选项
 */
/*
export const PIC_REVIEW_STATUS_OPTIONS = Object.keys(PIC_REVIEW_STATUS_MAP).map((key) => {
  return {
    label: PIC_REVIEW_STATUS_MAP[key],
    value: key,
  }
})
*/
export const PIC_REVIEW_STATUS_OPTIONS = Object.keys(PIC_REVIEW_STATUS_MAP).map((key) => {
  const typedKey = Number(key) as keyof typeof PIC_REVIEW_STATUS_MAP;
  return {
    label: PIC_REVIEW_STATUS_MAP[typedKey],
    value: typedKey,
  }
})
export const PICTURE_EDIT_MESSAGE_TYPE_ENUM = {
  INFO: 'INFO',
  ERROR: 'ERROR',
  ENTER_EDIT: 'ENTER_EDIT',
  EXIT_EDIT: 'EXIT_EDIT',
  EDIT_ACTION: 'EDIT_ACTION',
};

export const PICTURE_EDIT_MESSAGE_TYPE_MAP = {
  INFO: '发送通知',
  ERROR: '发送错误',
  ENTER_EDIT: '进入编辑状态',
  EXIT_EDIT: '退出编辑状态',
  EDIT_ACTION: '执行编辑操作',
};

export const PICTURE_EDIT_ACTION_ENUM = {
  ZOOM_IN: 'ZOOM_IN',
  ZOOM_OUT: 'ZOOM_OUT',
  ROTATE_LEFT: 'ROTATE_LEFT',
  ROTATE_RIGHT: 'ROTATE_RIGHT',
};

import { SPACE_TYPE_ENUM } from '@/constants/space'

/** 可见性选项 */
export interface PictureVisibilityOption {
  label: string
  value: string
}

/** 根据空间类型获取可见性选项（对齐 Video 的 getVideoVisibilityOptions） */
export function getPictureVisibilityOptions(spaceType?: number | null): PictureVisibilityOption[] {
  if (spaceType == null) return [{ label: '公开分享', value: 'shared' }]
  if (spaceType === SPACE_TYPE_ENUM.PRIVATE) {
    return [
      { label: '仅自己可见', value: 'private' },
      { label: '公开分享', value: 'shared' },
    ]
  }
  if (spaceType === SPACE_TYPE_ENUM.TEAM) {
    return [
      { label: '团队可见', value: 'team' },
      { label: '公开分享', value: 'shared' },
    ]
  }
  return [{ label: '公开分享', value: 'shared' }]
}

/** 根据空间类型获取默认可见性 */
export function getDefaultPictureVisibility(spaceType?: number | null): string {
  if (spaceType == null) return 'shared'
  if (spaceType === SPACE_TYPE_ENUM.TEAM) return 'team'
  return 'private'
}

/** 规范化可见性值 */
export function normalizePictureVisibility(
  visibility?: string,
  spaceType?: number | null,
  inSpace?: boolean,
): string {
  if (!inSpace || spaceType == null) return 'shared'
  const options = getPictureVisibilityOptions(spaceType)
  if (visibility && options.some((o) => o.value === visibility)) return visibility
  return getDefaultPictureVisibility(spaceType)
}

export const PICTURE_EDIT_ACTION_MAP = {
  ZOOM_IN: '放大操作',
  ZOOM_OUT: '缩小操作',
  ROTATE_LEFT: '左旋操作',
  ROTATE_RIGHT: '右旋操作',
};
