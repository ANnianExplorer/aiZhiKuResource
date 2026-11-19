import { computed, onUnmounted, reactive } from 'vue'
import { message } from 'ant-design-vue'
import {
  getLikeCommandResult,
  getLikeState,
  submitLikeCommand,
} from '@/api/resourceInteractionController'
import {
  LIKE_COMMAND_STATUS,
  LIKE_PENDING_STORAGE_PREFIX,
  LIKE_PENDING_TTL_MS,
  LIKE_POLLING,
  LIKE_REJECTION_ERROR_CODES,
  LIKE_TERMINAL_STATUSES,
} from '@/constants/like'

/** 同步给调用方的点赞快照 */
export interface LikeSnapshot {
  liked: boolean
  likeCount: number
  version: string
}

/** pending 命令（会写入 sessionStorage，刷新页面后恢复查询） */
interface PendingCommand {
  requestId: string
  liked: boolean
  expectedVersion: string
  createdAt: number
  /** 乐观更新前的快照；页面刷新恢复时为空 */
  previousLiked?: boolean
  previousLikeCount?: number
  previousVersion?: string
}

/** Axios 异常的最小结构，避免 catch 参数使用 any */
interface HttpErrorLike {
  message?: string
  response?: {
    status?: number
    data?: { code?: number; message?: string }
  }
}

export interface UseLikeCommandOptions {
  /** 资源类型：picture / document / video */
  targetType: () => string
  /** 资源 ID；命令协议要求字符串 */
  targetId: () => number | string
  /** 当前登录用户；用于隔离 sessionStorage 中的 pending */
  userId?: () => number | undefined
  /** managed 状态变化时同步给组件 */
  onSync?: (snapshot: LikeSnapshot) => void
}

const terminalStatuses = new Set<string>(LIKE_TERMINAL_STATUSES)

/**
 * 生成规范小写 UUID v4。
 *
 * 优先使用 crypto.randomUUID（仅安全上下文可用）；局域网 http 访问时退回
 * getRandomValues，保证 requestId 仍满足后端 UUID.fromString(...).toString()
 * 的规范性校验（见 LikeCommandValidator）。
 */
function createRequestId(): string {
  if (typeof crypto !== 'undefined' && typeof crypto.randomUUID === 'function') {
    return crypto.randomUUID()
  }
  const bytes = new Uint8Array(16)
  if (typeof crypto !== 'undefined' && typeof crypto.getRandomValues === 'function') {
    crypto.getRandomValues(bytes)
  } else {
    for (let i = 0; i < bytes.length; i++) {
      bytes[i] = Math.floor(Math.random() * 256)
    }
  }
  bytes[6] = (bytes[6] & 0x0f) | 0x40
  bytes[8] = (bytes[8] & 0x3f) | 0x80
  const hex = Array.from(bytes, (byte) => byte.toString(16).padStart(2, '0')).join('')
  return `${hex.slice(0, 8)}-${hex.slice(8, 12)}-${hex.slice(12, 16)}-${hex.slice(16, 20)}-${hex.slice(20)}`
}

const sleep = (ms: number) => new Promise<void>((resolve) => setTimeout(resolve, ms))

const toCount = (value: unknown): number => {
  const number = typeof value === 'number' ? value : Number(value)
  return Number.isFinite(number) && number > 0 ? Math.floor(number) : 0
}

/**
 * 点赞命令 Composable。
 *
 * <p>对应后端 Stage 4 的异步命令协议（D34）：
 * <ul>
 *   <li>`/like/state` 返回 managed=false 时回退旧 toggle 接口；</li>
 *   <li>点击后生成 requestId + 目标状态 + expectedVersion，POST 命令入口；</li>
 *   <li>202 ACCEPTED 只代表 Broker 收下，必须轮询回执到终态；</li>
 *   <li>网络超时/5xx 不能回滚也不能当成功，保留 pending 供查询或原请求重试；</li>
 *   <li>pending 写入 sessionStorage，刷新页面后继续查询同一条回执。</li>
 * </ul>
 *
 * @param options 目标资源与状态同步回调
 * @returns managed 判定、pending 状态与命令方法
 */
export function useLikeCommand(options: UseLikeCommandOptions) {
  const state = reactive({
    /** 资源是否由新点赞体系托管；false 时组件走旧 toggle */
    managed: false,
    canUseLegacy: false,
    liked: false,
    likeCount: 0,
    /** 关系版本（十进制字符串，空状态为 '0'） */
    version: '0',
    /** 命令发送/轮询中 */
    pending: false,
    /** 存在结果未知的 pending 命令，可查询或原请求重试 */
    awaitingResult: false,
    requestId: null as string | null,
  })

  let pendingCommand: PendingCommand | null = null
  /** 单调递增，旧轮询/旧响应发现代际变化后直接退出 */
  let generation = 0
  /** /like/state 请求序号，防止旧快照覆盖新状态 */
  let stateSeq = 0
  let disposed = false

  const isManaged = computed(() => state.managed)
  const canUseLegacy = computed(() => state.canUseLegacy)
  const isBusy = computed(() => state.pending)
  const awaitingResult = computed(() => state.awaitingResult)

  const snapshot = (): LikeSnapshot => ({
    liked: state.liked,
    likeCount: state.likeCount,
    version: state.version,
  })

  const notify = () => options.onSync?.(snapshot())

  const storageKey = (): string | null => {
    const userId = options.userId?.()
    if (userId === undefined || userId === null) return null
    return `${LIKE_PENDING_STORAGE_PREFIX}:${userId}:${options.targetType()}:${options.targetId()}`
  }

  const persistPending = () => {
    const key = storageKey()
    if (!key || !pendingCommand || typeof window === 'undefined') return
    try {
      window.sessionStorage.setItem(key, JSON.stringify(pendingCommand))
    } catch {
      // 隐私模式/存储被禁用：只影响刷新恢复，不影响当前页面
    }
  }

  const removeStoredPending = () => {
    const key = storageKey()
    if (!key || typeof window === 'undefined') return
    try {
      window.sessionStorage.removeItem(key)
    } catch {
      // ignore
    }
  }

  const clearPending = () => {
    pendingCommand = null
    state.pending = false
    state.awaitingResult = false
    state.requestId = null
    removeStoredPending()
  }

  /** 用本地快照回滚乐观更新；没有快照时返回 false */
  const applyPrevious = (previous: PendingCommand | null): boolean => {
    if (!previous || typeof previous.previousLiked !== 'boolean') return false
    state.liked = previous.previousLiked
    state.likeCount = previous.previousLikeCount ?? state.likeCount
    state.version = previous.previousVersion ?? state.version
    notify()
    return true
  }

  /**
   * 拉取 /like/state 校正状态。
   *
   * @returns true=已应用服务端快照；false=未托管/请求失败（调用方可回滚本地快照）
   */
  const refreshState = async (): Promise<boolean> => {
    if (!state.managed) return false
    const seq = ++stateSeq
    try {
      const res = await getLikeState({
        targetType: options.targetType(),
        targetId: String(options.targetId()),
      })
      if (seq !== stateSeq || disposed) return false
      const data = res.data.data
      if (res.data.code !== 0 || !data?.managed) return false
      state.liked = Boolean(data.liked)
      state.version = data.version ?? state.version
      state.likeCount = toCount(data.likeCount)
      notify()
      return true
    } catch {
      // 刷新失败保留回执终态；下次 initialize 会重新校正
      return false
    }
  }

  /**
   * 查询一次 pending 回执。
   *
   * @param run 当前代际
   * @returns 回执；查询失败或代际过期返回 null
   */
  const queryOnce = async (run: number): Promise<API.LikeCommandResultVO | null> => {
    if (!pendingCommand) return null
    try {
      const res = await getLikeCommandResult({ requestId: pendingCommand.requestId })
      if (run !== generation || disposed) return null
      if (res.data.code !== 0) return null
      return res.data.data ?? null
    } catch {
      return null
    }
  }

  const finishTerminal = async (result: API.LikeCommandResultVO, run: number) => {
    if (run !== generation) return
    switch (result.status) {
      case LIKE_COMMAND_STATUS.APPLIED:
        // 回执带权威版本与目标状态，计数随后由 /like/state 校正
        state.version = result.resultVersion ?? state.version
        state.liked = result.resultLiked ?? state.liked
        clearPending()
        notify()
        await refreshState()
        return
      case LIKE_COMMAND_STATUS.CONFLICT: {
        const previous = pendingCommand
        clearPending()
        if (!(await refreshState())) applyPrevious(previous)
        message.warning('点赞状态已变化，请重试')
        return
      }
      case LIKE_COMMAND_STATUS.REJECTED: {
        const previous = pendingCommand
        clearPending()
        if (!(await refreshState())) applyPrevious(previous)
        message.error('资源不可用，无法点赞')
        return
      }
      case LIKE_COMMAND_STATUS.KEY_REUSED: {
        const previous = pendingCommand
        clearPending()
        if (!(await refreshState())) applyPrevious(previous)
        message.error('点赞请求号冲突，请重新操作')
        return
      }
      default:
        return
    }
  }

  const pollUntilTerminal = async (run: number) => {
    const deadline = Date.now() + LIKE_POLLING.TIMEOUT_MS
    let delay: number = LIKE_POLLING.INITIAL_DELAY_MS
    while (run === generation && !disposed && Date.now() < deadline) {
      await sleep(Math.min(delay, Math.max(0, deadline - Date.now())))
      if (run !== generation || disposed) return
      const result = await queryOnce(run)
      if (run !== generation || disposed) return
      if (result?.status && terminalStatuses.has(result.status)) {
        await finishTerminal(result, run)
        return
      }
      delay = Math.min(Math.ceil(delay * LIKE_POLLING.BACKOFF_FACTOR), LIKE_POLLING.MAX_DELAY_MS)
    }
    if (run !== generation || disposed) return
    // 超时不是失败：保留 pending，允许查询或原请求重试
    state.pending = false
    state.awaitingResult = true
    message.warning('点赞结果待确认，可点击「结果待确认」查询，或再次点击点赞重试')
  }

  const errorMessage = (error: unknown): string => {
    const typed = error as HttpErrorLike
    return typed?.response?.data?.message || typed?.message || ''
  }

  /** 当前尝试结果未知时保留请求号，直到查询到同一命令的终态。 */
  const keepPending = (reason?: string) => {
    state.pending = false
    state.awaitingResult = true
    message.warning(reason ? `${reason}，可查询点赞结果或重试` : '点赞结果待确认，可查询或重试')
  }

  /** 服务端明确拒绝时回滚乐观状态，不能让用户一直停在“结果待确认”。 */
  const rejectPending = async (reason?: string) => {
    const previous = pendingCommand
    clearPending()
    if (!(await refreshState())) applyPrevious(previous)
    message.error(reason || '点赞失败')
  }

  /** 4xx 或带业务标记的 503 是明确拒绝；其他 5xx/网络错误可能已提交，保留 pending。 */
  const isDefinitiveHttpRejection = (error: unknown): boolean => {
    const response = (error as HttpErrorLike)?.response
    const status = response?.status
    if (typeof status === 'number' && status >= 400 && status < 500) {
      return true
    }
    const code = response?.data?.code
    return status === 503 && typeof code === 'number' && LIKE_REJECTION_ERROR_CODES.has(code)
  }

  const send = async (command: API.LikeCommandRequest) => {
    const run = ++generation
    state.pending = true
    state.awaitingResult = false
    try {
      const res = await submitLikeCommand(command)
      if (run !== generation || disposed) return
      if (res.data.code !== 0) {
        if (typeof res.data.code === 'number' && LIKE_REJECTION_ERROR_CODES.has(res.data.code)) {
          // 参数/鉴权/限流等明确未受理，必须回滚。
          await rejectPending(res.data.message)
        } else {
          // 50000 等结果未知，命令可能已经落库，保留请求号继续查询。
          keepPending(res.data.message)
        }
        return
      }
      const result = res.data.data
      if (result?.status && terminalStatuses.has(result.status)) {
        await finishTerminal(result, run)
        return
      }
      // ACCEPTED / UNKNOWN / PROCESSING：都还没终态，继续轮询
      await pollUntilTerminal(run)
    } catch (error) {
      if (run !== generation || disposed) return
      if (isDefinitiveHttpRejection(error)) {
        await rejectPending(errorMessage(error))
      } else {
        keepPending(errorMessage(error))
      }
    }
  }

  const buildCommand = (liked: boolean): API.LikeCommandRequest => ({
    requestId: createRequestId(),
    targetType: options.targetType(),
    targetId: String(options.targetId()),
    liked,
    expectedVersion: state.version,
  })

  const toggle = async () => {
    const previous = { liked: state.liked, likeCount: state.likeCount, version: state.version }
    const targetLiked = !state.liked
    // 乐观更新：与旧交互一致，失败/冲突时回滚或刷新
    state.liked = targetLiked
    state.likeCount = Math.max(0, state.likeCount + (targetLiked ? 1 : -1))
    notify()

    const command = buildCommand(targetLiked)
    pendingCommand = {
      requestId: command.requestId!,
      liked: targetLiked,
      expectedVersion: command.expectedVersion!,
      createdAt: Date.now(),
      previousLiked: previous.liked,
      previousLikeCount: previous.likeCount,
      previousVersion: previous.version,
    }
    state.requestId = pendingCommand.requestId
    persistPending()
    await send(command)
  }

  const retryPending = async () => {
    if (!pendingCommand) {
      state.awaitingResult = false
      return
    }
    // 原请求重试：requestId / liked / expectedVersion 全部保持不变
    const command: API.LikeCommandRequest = {
      requestId: pendingCommand.requestId,
      targetType: options.targetType(),
      targetId: String(options.targetId()),
      liked: pendingCommand.liked,
      expectedVersion: pendingCommand.expectedVersion,
    }
    state.awaitingResult = false
    await send(command)
  }

  /** 读取 sessionStorage，恢复刷新前的 pending 命令并继续查询 */
  const restorePending = async () => {
    const key = storageKey()
    if (!key || typeof window === 'undefined') return
    let stored: PendingCommand | null = null
    try {
      const raw = window.sessionStorage.getItem(key)
      stored = raw ? (JSON.parse(raw) as PendingCommand) : null
    } catch {
      removeStoredPending()
      return
    }
    if (!stored) return
    const valid =
      typeof stored.requestId === 'string' &&
      typeof stored.liked === 'boolean' &&
      typeof stored.expectedVersion === 'string' &&
      typeof stored.createdAt === 'number'
    if (!valid || Date.now() - stored.createdAt > LIKE_PENDING_TTL_MS) {
      removeStoredPending()
      return
    }
    pendingCommand = stored
    state.requestId = stored.requestId
    state.awaitingResult = true
    state.pending = true
    const run = ++generation
    await pollUntilTerminal(run)
  }

  /**
   * 初始化：读取 managed 状态，managed=true 时恢复 pending。
   * managed=false 的资源由组件回退旧 toggle 接口。
   */
  const initialize = async () => {
    const seq = ++stateSeq
    // 新一轮初始化：终止旧轮询，避免旧回执覆盖新目标
    generation++
    state.managed = false
    state.canUseLegacy = false
    state.pending = false
    state.awaitingResult = false
    state.requestId = null
    pendingCommand = null
    try {
      const res = await getLikeState({
        targetType: options.targetType(),
        targetId: String(options.targetId()),
      })
      if (seq !== stateSeq || disposed) return
      const data = res.data.data
      if (res.data.code !== 0 || !data) {
        state.managed = false
        return
      }
      state.managed = data.managed === true
      state.canUseLegacy = data.managed === false
      if (!state.managed) return
      state.liked = Boolean(data.liked)
      state.version = data.version ?? '0'
      state.likeCount = toCount(data.likeCount)
      notify()
      await restorePending()
    } catch {
      if (seq === stateSeq && !disposed) state.managed = false
    }
  }

  /** 组件点击入口：有待确认命令时原请求重试，否则发起新 toggle */
  const submit = async () => {
    if (!state.managed || state.pending) return
    if (state.awaitingResult) {
      await retryPending()
      return
    }
    await toggle()
  }

  /** 「结果待确认」入口：只查询一次，不重新发送 */
  const queryPending = async () => {
    if (!pendingCommand || state.pending || disposed) return
    const run = ++generation
    state.pending = true
    const result = await queryOnce(run)
    if (run !== generation || disposed) return
    if (result?.status && terminalStatuses.has(result.status)) {
      await finishTerminal(result, run)
      return
    }
    state.pending = false
    state.awaitingResult = true
    message.info('仍未查询到点赞结果，请稍后再试')
  }

  onUnmounted(() => {
    disposed = true
    generation++
  })

  return {
    state,
    isManaged,
    canUseLegacy,
    isBusy,
    awaitingResult,
    initialize,
    submit,
    queryPending,
    refreshState,
  }
}
