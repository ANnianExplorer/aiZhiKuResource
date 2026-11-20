import { message } from 'ant-design-vue'

/** 前端上传请求头：一次操作一个 ID，服务端据此做幂等与重试绑定。 */
export const UPLOAD_REQUEST_ID_HEADER = 'X-Upload-Request-Id'

const requestIds = new Map<string, string>()

function fallbackId(): string {
  return `srv-${Date.now()}-${Math.random().toString(16).slice(2, 10)}`
}

/**
 * 取（或创建）某个上传操作的请求 ID。
 *
 * 同一文件重试时复用同一个 ID：服务端会返回原资源或拒绝“处理中”的重复提交，
 * 不会重复扣减额度，也不会重复写 COS。
 */
export function uploadRequestIdFor(key: string): string {
  const existing = requestIds.get(key)
  if (existing) {
    return existing
  }
  const id =
    typeof crypto !== 'undefined' && typeof crypto.randomUUID === 'function'
      ? crypto.randomUUID()
      : fallbackId()
  requestIds.set(key, id)
  return id
}

/** 上传成功后释放该文件的请求 ID（下一次是新操作）。 */
export function clearUploadRequestId(key: string): void {
  requestIds.delete(key)
}

/** 用文件的稳定标识作为重试键。 */
export function fileRequestKey(file: {
  uid?: string
  name?: string
  size?: number
  lastModified?: number
}): string {
  return file.uid || `${file.name || 'file'}:${file.size || 0}:${file.lastModified || 0}`
}

/** 从 429/413/403/503 响应体提取可读信息（含剩余额度与重置时间）。 */
export function uploadErrorMessage(error: unknown, fallback = '上传失败，请稍后重试'): string {
  const axiosError = error as {
    response?: { data?: { message?: string; data?: Record<string, unknown> } }
    message?: string
  }
  const body = axiosError?.response?.data
  if (!body) {
    return axiosError?.message ? `${fallback}（${axiosError.message}）` : fallback
  }
  let text = body.message || fallback
  const details = body.data
  if (details && typeof details === 'object') {
    if (details.remaining !== undefined) {
      text += `（剩余额度：${details.remaining}）`
    }
    if (details.resetAt) {
      text += `，额度重置：${details.resetAt}`
    }
  }
  return text
}

export function showUploadError(error: unknown, fallback?: string): void {
  message.error(uploadErrorMessage(error, fallback))
}
