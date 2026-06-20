/**
 * 微信相关常量
 * 前后端统一使用，避免魔法字符串
 */

/**
 * 微信扫码登录状态
 */
export const WECHAT_LOGIN_STATUS = {
  /** 等待扫码 */
  WAITING: 'waiting',
  /** 已扫码（等待关注） */
  SCANNED: 'scanned',
  /** 登录成功 */
  DONE: 'done',
  /** 二维码过期 */
  EXPIRED: 'expired',
  /** 业务错误（如：微信已被其他账号绑定、网络异常等） */
  ERROR: 'error',
} as const

export type WechatLoginStatusType = typeof WECHAT_LOGIN_STATUS[keyof typeof WECHAT_LOGIN_STATUS]

/**
 * 微信事件类型
 */
export const WECHAT_EVENT_TYPE = {
  /** 关注事件 */
  SUBSCRIBE: 'subscribe',
  /** 已关注用户扫码事件 */
  SCAN: 'SCAN',
} as const

/**
 * 微信消息类型
 */
export const WECHAT_MSG_TYPE = {
  /** 事件消息 */
  EVENT: 'event',
} as const