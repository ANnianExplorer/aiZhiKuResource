/**
 * 凭证类型相关常量
 * 用于登录、绑定、解绑等场景
 *
 * 后端 LoginOauthType 枚举值（小写）：
 *   phone / email / wechat_mp
 * 所有接口（send-verify-code、bind、unbind、check）统一使用小写
 */

/**
 * 凭证类型枚举
 * 后端统一要求小写：phone / email / wechat_mp
 */
export const CREDENTIAL_TYPE_ENUM = {
  PHONE: 'phone',
  EMAIL: 'email',
  WECHAT_MP: 'wechat_mp',
} as const

/**
 * 凭证类型值的联合类型
 */
export type CredentialType = typeof CREDENTIAL_TYPE_ENUM[keyof typeof CREDENTIAL_TYPE_ENUM]

/**
 * 凭证类型中文映射（用于 UI 展示）
 */
export const CREDENTIAL_TYPE_MAP: Record<CredentialType, string> = {
  phone: '手机号',
  email: '邮箱',
  wechat_mp: '微信',
}
