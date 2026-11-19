/**
 * 点赞命令协议常量。
 *
 * 与后端 LikeCommandStatusEnum / LikeCommandRequest 对齐：
 * 命令字段全部用字符串承载 ID 与版本，避免 JavaScript 对 BIGINT 丢精度。
 */

/** 点赞命令状态 */
export const LIKE_COMMAND_STATUS = {
  /** 服务端已受理，尚未裁决 */
  PROCESSING: 'PROCESSING',
  /** MQ 入口已确认 Broker 收下消息 */
  ACCEPTED: 'ACCEPTED',
  /** 回执尚未生成，不能当失败 */
  UNKNOWN: 'UNKNOWN',
  /** 已生效 */
  APPLIED: 'APPLIED',
  /** expectedVersion 过期，需刷新状态后重试 */
  CONFLICT: 'CONFLICT',
  /** 资源不存在或当前不可点赞 */
  REJECTED: 'REJECTED',
  /** 同一 requestId 被用于不同载荷 */
  KEY_REUSED: 'KEY_REUSED',
} as const

export type LikeCommandStatus = (typeof LIKE_COMMAND_STATUS)[keyof typeof LIKE_COMMAND_STATUS]

/** 回执状态中文文案（调试/提示用） */
export const LIKE_COMMAND_STATUS_MAP: Record<LikeCommandStatus, string> = {
  [LIKE_COMMAND_STATUS.PROCESSING]: '处理中',
  [LIKE_COMMAND_STATUS.ACCEPTED]: '已受理',
  [LIKE_COMMAND_STATUS.UNKNOWN]: '结果待确认',
  [LIKE_COMMAND_STATUS.APPLIED]: '已生效',
  [LIKE_COMMAND_STATUS.CONFLICT]: '状态已变化',
  [LIKE_COMMAND_STATUS.REJECTED]: '不可点赞',
  [LIKE_COMMAND_STATUS.KEY_REUSED]: '请求号冲突',
}

/** 终态集合：轮询到这些状态后不再查询 */
export const LIKE_TERMINAL_STATUSES: LikeCommandStatus[] = [
  LIKE_COMMAND_STATUS.APPLIED,
  LIKE_COMMAND_STATUS.CONFLICT,
  LIKE_COMMAND_STATUS.REJECTED,
  LIKE_COMMAND_STATUS.KEY_REUSED,
]

/**
 * 服务端明确未受理的业务错误码。
 *
 * <p>收到这些 code 说明命令没有进入裁决，必须回滚本地乐观状态；
 * 网络超时、5xx、无业务标记的 503 才保留 pending 继续查询。
 */
export const LIKE_REJECTION_ERROR_CODES = new Set<number>([
  40000, // PARAMS_ERROR
  40100, // NOT_LOGIN_ERROR
  40101, // NO_AUTH_ERROR
  40300, // FORBIDDEN_ERROR
  40301, // CREDENTIAL_NOT_FOUND
  40400, // NOT_FOUND_ERROR
  50001, // OPERATION_ERROR（含限流）
])

/** 回执轮询参数：300ms 起步，退避到 2s，最长 30s */
export const LIKE_POLLING = {
  INITIAL_DELAY_MS: 300,
  BACKOFF_FACTOR: 1.5,
  MAX_DELAY_MS: 2000,
  TIMEOUT_MS: 30000,
} as const

/** sessionStorage 中 pending 命令的保留时长（超过视为过期） */
export const LIKE_PENDING_TTL_MS = 10 * 60 * 1000

/** pending 命令的 sessionStorage 键前缀，实际键还会拼接用户与资源 */
export const LIKE_PENDING_STORAGE_PREFIX = 'aizhiku:like:pending'
