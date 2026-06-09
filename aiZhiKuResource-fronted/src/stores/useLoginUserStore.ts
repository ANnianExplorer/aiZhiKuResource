import { defineStore } from "pinia";
import { ref } from "vue";
import { getCurrentUser } from '@/api/userController'

export const useLoginUserStore = defineStore("loginUser", () => {
  const loginUser = ref<API.UserLoginVO>({
    userName: "未登录"
  });

  async function fetchLoginUser() {
    try {
      const res = await getCurrentUser()
      if (res.data.code === 0 && res.data.data) {
        loginUser.value = res.data.data

        // ✅ 同步 needResetPassword 状态到 localStorage
        if (res.data.data.needResetPassword === 1) {
          localStorage.setItem('needResetPassword', '1')
        } else {
          // 后端返回 0 或 null，清除 localStorage 标记
          localStorage.removeItem('needResetPassword')
        }
      }
      // code !== 0（如 40100）：用户未登录或 Token 已过期且刷新失败
      // 拦截器已处理刷新逻辑，此处保持 loginUser 为初始值 { userName: '未登录' } 即可
    } catch {
      // 两种情况会走到这里：
      // 1. 未登录用户访问：localStorage 无 AT，拦截器直接 reject，属于正常情况
      // 2. RT 也过期：拦截器已调用 handleLogout 跳转登录页，此处无需处理
    }
  }
  /*async function fetchLoginUser() {
    // 测试用户登录，3 秒后登录
    setTimeout(() => {
      loginUser.value = { userName: '测试用户', id: 1 }
    }, 3000)
  }*/

  function setLoginUser(newLoginUser: any) {
    loginUser.value = newLoginUser;
  }

  return { loginUser, setLoginUser, fetchLoginUser };
});
