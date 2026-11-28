import axios from 'axios'
import { useLoginUserStore } from '@/stores/useLoginUserStore'

// 区分开发和生产环境
// const DEV_BASE_URL = "http://localhost:9527/api";
// const PROD_BASE_URL = "http://81.69.229.63";

// 创建 Axios 实例（保持原有配置不变）
const myAxios = axios.create({
  baseURL: '/api',
  /*
   * Spring Boot 的 /api 被放进了 OpenAPI 的 servers 里，
   * 而前端生成代码只用了 /health 这个 path，你的 axios 又没配置 /api，所以请求地址少了前缀。
   */
  timeout: 10000,
  withCredentials: true, // 携带 Cookie（RefreshToken 存在 HttpOnly Cookie 中）
})

// ── 请求拦截器：注入 AccessToken ─────────────────────────────────────────
// JWT 迁移后，所有需要登录的接口都通过 Authorization 头鉴权，
// 而非依赖 Session Cookie。此处从 localStorage 读取 AT 并注入。
myAxios.interceptors.request.use(
  function (config) {
    const token = localStorage.getItem('accessToken')
    if (token) {
      config.headers.Authorization = `Bearer ${token}`
    }
    return config
  },
  function (error) {
    return Promise.reject(error)
  },
)

// ── 无感刷新状态（同页共享单 Promise + 跨标签页浏览器锁）──────────────────
// 同标签页并发 40100 复用同一个 refreshInFlight Promise；
// 跨标签页通过 Web Locks API (navigator.locks) 串行化 HttpOnly RefreshToken 旋转，
// 避免多标签页同时过期并发刷新触发后端重放检测。
let refreshInFlight: Promise<string> | undefined

/** 提取 JWT 中的 [sub, deviceId] 会话指纹，用于识别刷新期间是否发生了切换账号/设备 */
function sessionOf(token: string): string | undefined {
  try {
    const payload = token.split('.')[1].replace(/-/g, '+').replace(/_/g, '/')
    const { sub, deviceId } = JSON.parse(atob(payload))
    return JSON.stringify([sub, deviceId ?? 'default'])
  } catch {
    return undefined
  }
}

/** 串行执行 AccessToken 刷新；若拿锁后发现已被其他标签页刷出新 AT 且属于同一会话，直接复用 */
function refreshAccessToken(expired: string): Promise<string> {
  async function rotate() {
    const current = localStorage.getItem('accessToken')
    if (!current || sessionOf(current) !== sessionOf(expired)) throw new Error('登录账号已切换')
    if (current !== expired) return current
    // 使用原生 axios 绕过 myAxios 拦截器，HttpOnly Cookie 通过 withCredentials 自动携带
    const response = await axios.post('/api/user/refresh-token', null, { withCredentials: true })
    const token = response.data?.data?.accessToken
    if (response.data?.code !== 0 || typeof token !== 'string') throw new Error('请重新登录')
    if (localStorage.getItem('accessToken') !== expired) throw new Error('登录状态已变更')
    localStorage.setItem('accessToken', token)
    return token
  }
  if (!refreshInFlight) {
    const rotation = navigator.locks
      ? navigator.locks.request('aizhiku-refresh', rotate)
      : rotate()
    refreshInFlight = rotation.finally(() => { refreshInFlight = undefined })
  }
  return refreshInFlight
}

// ── 响应拦截器：处理 40100（Token 过期无感刷新与重放）────────────────────────
myAxios.interceptors.response.use(async response => {
  if (response.data.code !== 40100) return response
  const config = response.config as typeof response.config & { _retry?: boolean }
  const sent = String(config.headers.Authorization ?? '').replace(/^Bearer /, '')
  // 游客未携带 AT 或本请求已重试过一次，直接返回防死循环
  if (!sent || config._retry) return response
  config._retry = true
  let token: string
  try {
    token = await refreshAccessToken(sent)
  } catch (error) {
    // 仅当本地仍是本次发送的旧 AT 时才触发登出，避免覆盖并发新登录态
    if (localStorage.getItem('accessToken') === sent) handleLogout(window.location.pathname)
    throw error
  }
  if (sessionOf(token) !== sessionOf(sent)) throw new Error('登录账号已切换，请重试')
  config.headers.Authorization = 'Bearer ' + token
  return myAxios(config)
})

/** 清理前端本地登录态并跳转登录页（HttpOnly RT Cookie 由后端 /user/logout 负责清理） */
function handleLogout(currentPath: string) {
  localStorage.removeItem('accessToken')
  localStorage.removeItem('needResetPassword')
  const store = useLoginUserStore()
  // 重置为未登录态（与 store 初始值 { userName: '未登录' } 保持一致）
  store.setLoginUser({ userName: '未登录' })
  const isAdmin = currentPath.startsWith('/admin')
  const loginPath = isAdmin ? '/admin/login' : '/user/login'
  window.location.href = `${loginPath}?redirect=${encodeURIComponent(currentPath)}`
}

export default myAxios
