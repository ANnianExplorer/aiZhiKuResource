// 敏感词策略枚举（对应后端 SensitiveWord.strategy：1=直接拒绝 2=替换放行）
export const SENSITIVE_STRATEGY_ENUM = { REJECT: 1, REPLACE: 2 }
export const SENSITIVE_STRATEGY_MAP: Record<number, string> = {
  [SENSITIVE_STRATEGY_ENUM.REJECT]: '直接拒绝',
  [SENSITIVE_STRATEGY_ENUM.REPLACE]: '替换放行',
}
