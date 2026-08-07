/** 资源类型枚举值 */
export const RESOURCE_TYPE = {
  PICTURE: 'picture',
  DOCUMENT: 'document',
  VIDEO: 'video',
  TEMPLATE: 'template',
  MATERIAL: 'material',
  AI: 'ai',
} as const

/** 资源类型中文标签 */
export const RESOURCE_TYPE_LABEL: Record<string, string> = {
  [RESOURCE_TYPE.PICTURE]: '图片',
  [RESOURCE_TYPE.DOCUMENT]: '文档',
  [RESOURCE_TYPE.VIDEO]: '视频',
  [RESOURCE_TYPE.TEMPLATE]: '模板',
  [RESOURCE_TYPE.MATERIAL]: '素材',
  [RESOURCE_TYPE.AI]: 'AI 资源',
}

/** 资源可见性文案映射（三类共用） */
export const RESOURCE_VISIBILITY_MAP: Record<string, string> = {
  shared: '公开分享',
  team: '团队可见',
  private: '仅自己可见',
}

/** 可用资源类型下拉选项 */
export const RESOURCE_TYPE_OPTIONS = [
  { value: RESOURCE_TYPE.PICTURE, label: RESOURCE_TYPE_LABEL[RESOURCE_TYPE.PICTURE] },
  { value: RESOURCE_TYPE.DOCUMENT, label: RESOURCE_TYPE_LABEL[RESOURCE_TYPE.DOCUMENT] },
  { value: RESOURCE_TYPE.VIDEO, label: RESOURCE_TYPE_LABEL[RESOURCE_TYPE.VIDEO] },
]

/**
 * 资源类型 → 管理端资源管理页路由（违规日志 / AI 审核记录跳转预筛用）
 * 与 workflow.ts 的 WF_BIZ_TYPE_ROUTE_PREFIX（用户端详情页）区分
 */
export const RESOURCE_TYPE_ADMIN_ROUTE_PREFIX: Record<string, string> = {
  [RESOURCE_TYPE.PICTURE]: '/admin/pictureManage',
  [RESOURCE_TYPE.DOCUMENT]: '/admin/documentManage',
  [RESOURCE_TYPE.VIDEO]: '/admin/videoManage',
}
