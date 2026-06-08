import axios, { type AxiosRequestConfig } from 'axios'
import { message } from 'ant-design-vue'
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

// ── 无感刷新状态（模块级变量，所有请求共享）────────────────────────────────
// isRefreshing：标记当前是否有刷新请求正在进行，防止并发多次刷新
// pendingQueue：刷新期间其他 AT 过期的请求暂存队列，刷新完成后统一重放
let isRefreshing = false
let pendingQueue: Array<{
  resolve: (token: string) => void
  reject: (err: unknown) => void
}> = []

/**
 * 刷新完成后通知队列中所有等待的请求
 * @param error  有错误则 reject 所有，无错误则 resolve 并传入新 token
 * @param token  新 AccessToken
 */
const flushQueue = (error: unknown, token?: string) => {
  pendingQueue.forEach((p) => (error ? p.reject(error) : p.resolve(token!)))
  pendingQueue = []
}

// ── 响应拦截器：处理 40100（未登录/Token 过期） ──────────────────────────
myAxios.interceptors.response.use(
  function (response) {
    const { data } = response

    // 业务成功或其他非鉴权错误，直接返回，由调用方处理
    if (data.code !== 40100) {
      return response
    }

    // ── 以下处理 code === 40100（Token 过期或未登录） ──

    const originalConfig = response.config as AxiosRequestConfig & { _retry?: boolean }

    // 防止刷新接口本身返回 40100 时无限循环
    if (originalConfig.url?.includes('/user/refresh-token')) {
      handleLogout(window.location.pathname)
      return Promise.reject(new Error('会话已过期，请重新登录'))
    }

    // 获取当前用户接口（路由守卫初始化阶段调用）：
    // 直接透传 40100 响应，由 fetchLoginUser 自行处理（不更新 store），守卫判断权限后决定是否跳转
    if (originalConfig.url?.includes('user/get/currentUser')) {
      return response
    }

    // ── 防御检查：localStorage 中没有 AT ─────────────────────────────────────
    // 若用户主动退出（或从未登录），localStorage 中不存在 AT。
    // 此时收到任何 40100 均属于"未登录访问受保护接口"，不应触发刷新/跳转逻辑，
    // 否则在公开页面（主页等）访问未被排除的接口时会误跳转到登录页。
    // 直接 reject，由业务调用方决定如何处理（通常是忽略或展示空数据）。
    if (!localStorage.getItem('accessToken')) {
      return Promise.reject(response)
    }

    if (isRefreshing) {
      // 当前已有刷新请求进行中，将本次请求加入等待队列
      // 刷新完成后会用新 token 重放队列里的所有请求
      return new Promise((resolve, reject) => {
        pendingQueue.push({ resolve, reject })
      }).then((newToken) => {
        originalConfig.headers = {
          ...originalConfig.headers,
          Authorization: `Bearer ${newToken}`,
        }
        return myAxios(originalConfig)
      })
    }

    // 发起刷新 Token 请求（使用原始 axios 避免触发本拦截器）
    // RefreshToken 存在 HttpOnly Cookie 中，withCredentials: true 会自动携带
    isRefreshing = true
    return new Promise((resolve, reject) => {
      axios
        .post('/api/user/refresh-token', null, { withCredentials: true })
        .then((refreshRes) => {
          if (refreshRes.data?.code === 0) {
            // 刷新成功：存新 AT，通知等待队列，重放当前请求
            const { accessToken } = refreshRes.data.data
            localStorage.setItem('accessToken', accessToken)
            flushQueue(null, accessToken)
            originalConfig.headers = {
              ...originalConfig.headers,
              Authorization: `Bearer ${accessToken}`,
            }
            resolve(myAxios(originalConfig))
          } else {
            // 刷新失败（RefreshToken 也过期或被吊销）：清空队列，强制登出
            flushQueue(new Error('刷新失败'))
            handleLogout(window.location.pathname)
            reject(new Error('会话已过期，请重新登录'))
          }
        })
        .catch((err) => {
          flushQueue(err)
          handleLogout(window.location.pathname)
          reject(err)
        })
        .finally(() => {
          isRefreshing = false
        })
    })
  },
  function (error) {
    // HTTP 层面的错误（网络断开、5xx 等），直接 reject
    return Promise.reject(error)
  },
)

/**
 * 清除登录态并跳转到登录页
 *
 * 保留 redirect 参数，与 access/index.ts 路由守卫逻辑兼容：
 *   next(`${loginPath}?redirect=${to.fullPath}`)
 * 登录成功后会自动跳回原页面。
 *
 * @param currentPath 当前页面路径，用于区分普通用户登录页和管理员登录页
 */
function handleLogout(currentPath: string) {
  localStorage.removeItem('accessToken')
  // 清除 HttpOnly Cookie（RefreshToken），防止刷新接口被调用
  document.cookie = 'refreshToken=; expires=Thu, 01 Jan 1970 00:00:00 UTC; path=/;'
  const store = useLoginUserStore()
  // 重置为未登录态（与 store 初始值 { userName: '未登录' } 保持一致）
  store.setLoginUser({ userName: '未登录' })
  const isAdmin = currentPath.startsWith('/admin')
  const loginPath = isAdmin ? '/admin/login' : '/user/login'
  window.location.href = `${loginPath}?redirect=${encodeURIComponent(currentPath)}`
}

export default myAxios
