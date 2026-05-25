import router from '@/router'
import { useLoginUserStore } from '@/stores/useLoginUserStore'
import ACCESS_ENUM from './accessEnum'
import checkAccess from './checkAccess'
/**
 * 全局权限校验
 */
router.beforeEach(async (to, from, next) => {
  const loginUserStore = useLoginUserStore()
  let loginUser = loginUserStore.loginUser
  // 如果之前没登陆过，自动登录
  // 确保页面刷新时，首次加载时，能等等后端返回用户信息后再校验数据
  if (!loginUser || !loginUser.userRole) {
    // 加 await 是为了等用户登录成功之后，再执行后续的代码
    await loginUserStore.fetchLoginUser();
    loginUser = loginUserStore.loginUser;
  }
  console.log('登陆用户信息', loginUser)
  // 获取目标路由所需的权限级别。若路由配置了 meta.access 则取其值，否则使用空值合并运算符 ??
  // 赋予默认值 ACCESS_ENUM.NOT_LOGIN（即无需登录即可访问）。用于后续校验用户权限是否达标。
  const needAccess = (to.meta?.access as string) ?? ACCESS_ENUM.NOT_LOGIN
  // 要跳转的页面必须要登陆
  if (needAccess !== ACCESS_ENUM.NOT_LOGIN) {
    // 如果没登陆，跳转到登录页面
    if (!loginUser || !loginUser.userRole || loginUser.userRole === ACCESS_ENUM.NOT_LOGIN) {
      const loginPath = to.path.startsWith('/admin') ? '/admin/login' : '/user/login'
      next(`${loginPath}?redirect=${to.fullPath}`)
      return
    }
    // 如果已经登陆了，但是权限不足，那么跳转到无权限页面
    if (!checkAccess(loginUser, needAccess)) {
      next('/noAuth')
      return
    }
  }
  console.log('允许访问:', to.path)
  next()
})
