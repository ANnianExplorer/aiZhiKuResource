import request from '@/request'

/**
 * 团队空间图片协同编辑 WebSocket 客户端封装
 * 负责先通过受 JWT 保护的 HTTP 接口申请一次性短命票据，再建立 WebSocket 长连接并管理事件分发与防竞态清理。
 */
export default class PictureEditWebSocket {
  /** 当前活跃的 WebSocket 实例 */
  private socket: WebSocket | null = null
  /** 换票建连中的中止控制器，用于在弹窗快速关闭/切换图片时取消未完成的签票请求 */
  private pendingConnection: AbortController | null = null
  /** 按消息类型注册的回调列表 */
  private eventHandlers = new Map<string, Array<(data?: any) => void>>()

  constructor(private readonly pictureId: number | string) {}

  /**
   * 申请一次性协同编辑票据并建立 WebSocket 连接
   */
  async connect() {
    if (this.socket || this.pendingConnection) return

    const pending = new AbortController()
    this.pendingConnection = pending
    try {
      // 1. 先走带 JWT 的 HTTP 接口换取 30s 一次性票据（避免浏览器 WS 无法传 Authorization 且不暴露 AT）
      const { data } = await request.post<API.BaseResponseString>(
        `/picture/${encodeURIComponent(this.pictureId)}/edit-ticket`,
        null,
        { signal: pending.signal },
      )
      // 换票期间若已调用 disconnect() 中止，直接退出不再建连
      if (pending.signal.aborted) return
      if (data.code !== 0 || !data.data) {
        throw new Error(data.message || '无法获取协同编辑票据')
      }

      // 2. 拼接 WebSocket 握手地址（优先读环境变量，默认跟随当前页面协议与域名走代理）
      const baseUrl = import.meta.env.VITE_PICTURE_EDIT_WS_BASE_URL || window.location.origin
      const url = new URL('/api/ws/picture/edit', baseUrl)
      if (url.protocol === 'http:') url.protocol = 'ws:'
      if (url.protocol === 'https:') url.protocol = 'wss:'
      url.searchParams.set('ticket', data.data)

      // 3. 建立连接并绑定事件（全部回调比对 this.socket === socket，防止旧连接迟到事件污染新连接）
      const socket = new WebSocket(url)
      this.socket = socket
      socket.onopen = () => {
        if (this.socket === socket) this.triggerEvent('open')
      }
      socket.onmessage = (event) => {
        if (this.socket !== socket) return
        const message = JSON.parse(event.data)
        this.triggerEvent(message.type, message)
      }
      socket.onclose = (event) => {
        if (this.socket !== socket) return
        this.socket = null
        this.triggerEvent('close', event)
      }
      socket.onerror = (error) => {
        if (this.socket === socket) this.triggerEvent('error', error)
      }
    } catch (error) {
      if (!pending.signal.aborted) this.triggerEvent('error', error)
    } finally {
      if (this.pendingConnection === pending) this.pendingConnection = null
    }
  }

  /**
   * 主动断开连接（同时取消仍在进行的签票请求）
   */
  disconnect() {
    this.pendingConnection?.abort()
    this.pendingConnection = null
    const socket = this.socket
    this.socket = null
    socket?.close()
  }

  /**
   * 向服务端发送协同编辑 JSON 消息
   */
  sendMessage(message: object) {
    if (this.socket?.readyState === WebSocket.OPEN) {
      this.socket.send(JSON.stringify(message))
    }
  }

  /**
   * 注册指定消息类型的事件监听器
   */
  on(type: string, handler: (data?: any) => void) {
    const handlers = this.eventHandlers.get(type) ?? []
    handlers.push(handler)
    this.eventHandlers.set(type, handlers)
  }

  /**
   * 分发指定类型的事件给所有已注册监听器
   */
  private triggerEvent(type: string, data?: any) {
    this.eventHandlers.get(type)?.forEach((handler) => handler(data))
  }
}
