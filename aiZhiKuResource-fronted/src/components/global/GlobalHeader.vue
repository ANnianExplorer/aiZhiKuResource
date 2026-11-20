<template>
  <div class="global-header-root">
    <div class="global-header">
      <RouterLink to="/" class="brand" aria-label="aiZhiKu 主页">
        <span class="brand-mark">
          <img class="logo" src="/logo.png" alt="logo" />
        </span>
        <span class="brand-text">
          <strong>aiZhiKu</strong>
          <small>Resource Space</small>
        </span>
      </RouterLink>

      <nav class="nav-links" aria-label="主导航">
        <template v-for="item in visibleNavItems" :key="item.path">
          <a-dropdown v-if="item.children" trigger="hover">
            <button
              class="nav-item"
              :aria-label="item.label"
              :class="{ active: isActive(item.path) }"
            >
              <component :is="item.icon" />
              <span>{{ item.label }}</span>
              <CaretDownOutlined class="nav-sub-arrow" />
            </button>
            <template #overlay>
              <a-menu>
                <a-menu-item
                  v-for="child in item.children"
                  :key="child.path"
                  @click="router.push(child.path)"
                >
                  <component :is="child.icon" />
                  <span>{{ child.label }}</span>
                </a-menu-item>
              </a-menu>
            </template>
          </a-dropdown>
          <button
            v-else
            class="nav-item"
            :aria-label="item.label"
            :class="{ active: isActive(item.path), disabled: item.disabled }"
            @click="handleNavClick(item)"
          >
            <component :is="item.icon" />
            <span>{{ item.label }}</span>
          </button>
        </template>
      </nav>

      <div class="header-actions">
        <a-button class="desktop-about" type="primary" shape="round" @click="router.push('/about')">
          关于平台介绍
        </a-button>

        <a-dropdown
          v-model:open="mobileMenuOpen"
          :trigger="['click']"
          placement="bottomRight"
          overlay-class-name="mobile-nav-overlay"
        >
          <button
            class="mobile-nav-toggle"
            type="button"
            aria-label="主导航菜单"
            aria-haspopup="menu"
            :aria-expanded="mobileMenuOpen"
          >
            <MenuOutlined aria-hidden="true" />
          </button>
          <template #overlay>
            <a-menu @click="mobileMenuOpen = false">
              <template v-for="item in visibleNavItems" :key="item.path">
                <a-menu-item-group v-if="item.children" :title="item.label">
                  <a-menu-item
                    v-for="child in item.children"
                    :key="child.path"
                    @click="router.push(child.path)"
                  >
                    <component :is="child.icon" />
                    <span>{{ child.label }}</span>
                  </a-menu-item>
                </a-menu-item-group>
                <a-menu-item v-else :key="item.path" @click="handleNavClick(item)">
                  <component :is="item.icon" />
                  <span>{{ item.label }}</span>
                </a-menu-item>
              </template>
              <a-menu-item key="/about" @click="router.push('/about')">关于平台介绍</a-menu-item>
            </a-menu>
          </template>
        </a-dropdown>

        <a-dropdown v-if="loginUserStore.loginUser.id" trigger="click">
          <a-tooltip
            v-if="needResetPassword"
            title="⚠️ 请尽快修改默认密码！"
            placement="bottom"
            color="#ff4d4f"
          >
            <button
              class="user-chip password-reset-btn"
              type="button"
              aria-label="账号菜单，请修改默认密码"
            >
              <a-avatar :src="loginUserStore.loginUser.userAvatar" />
              <span class="user-name">{{ loginUserStore.loginUser.userName ?? '未登录' }}</span>
              <ExclamationCircleFilled class="password-reset-icon" />
            </button>
          </a-tooltip>
          <button
            v-else
            class="user-chip"
            type="button"
            :aria-label="'账号菜单 ' + (loginUserStore.loginUser.userName ?? '')"
          >
            <a-avatar :src="loginUserStore.loginUser.userAvatar" />
            <span class="user-name">{{ loginUserStore.loginUser.userName ?? '未登录' }}</span>
          </button>
          <template #overlay>
            <a-menu>
              <!-- 重置密码提示横幅 -->
              <a-menu-item v-if="needResetPassword" disabled class="password-reset-banner">
                <WarningOutlined style="color: #faad14" />
                <span>请尽快修改密码以保障账号安全</span>
              </a-menu-item>
              <a-menu-item @click="showUpdateModal">
                <EditOutlined />
                修改信息
              </a-menu-item>
              <a-menu-item @click="router.push('/my_space')">
                <UserOutlined />
                我的空间
              </a-menu-item>
              <a-menu-item @click="doLogout">
                <LogoutOutlined />
                退出登录
              </a-menu-item>
            </a-menu>
          </template>
        </a-dropdown>

        <a-button v-else type="primary" shape="round" @click="router.push('/user/login')">
          登录
        </a-button>
      </div>
    </div>

    <!-- 修改用户信息弹窗（左右布局：左侧信息+凭证，右侧表单） -->
    <a-modal
      v-model:open="isUpdateModalVisible"
      title="修改个人信息"
      @ok="handleUpdateUserInfo"
      @cancel="handleUpdateModalCancel"
      ok-text="确认"
      cancel-text="取消"
      width="780px"
      :body-style="{ padding: 0 }"
    >
      <div class="profile-modal">
        <!-- 左侧：用户信息 + 凭证列表 -->
        <div class="profile-left">
          <!-- 用户头像和基本信息 -->
          <div class="profile-user-info">
            <a-avatar :src="loginUserStore.loginUser.userAvatar" :size="80" />
            <h3 class="profile-username">{{ loginUserStore.loginUser.userName }}</h3>
            <p class="profile-account">@{{ loginUserStore.loginUser.userAccount }}</p>
            <div v-if="loginUserStore.loginUser.createTime" class="profile-join-info">
              <span
                >加入于
                {{ new Date(loginUserStore.loginUser.createTime).toLocaleDateString() }}</span
              >
              <br />
              <span class="profile-join-days">已经在这里生活过 {{ joinDays }} 天 🎉</span>
            </div>
          </div>

          <!-- 绑定账号列表 -->
          <div class="profile-credentials">
            <h4 class="credentials-title">绑定账号</h4>
            <div class="credential-list">
              <!-- 手机号 -->
              <div class="credential-item">
                <div class="credential-icon phone-icon">
                  <svg
                    width="18"
                    height="18"
                    viewBox="0 0 24 24"
                    fill="none"
                    stroke="currentColor"
                    stroke-width="2"
                  >
                    <rect x="5" y="2" width="14" height="20" rx="3" />
                    <circle cx="12" cy="18" r="1" fill="currentColor" stroke="none" />
                  </svg>
                </div>
                <div class="credential-info">
                  <span class="credential-label">手机号</span>
                  <span
                    class="credential-value"
                    :class="{ bound: hasCredential(CREDENTIAL_TYPE_ENUM.PHONE) }"
                  >
                    {{ getCredentialDisplay(CREDENTIAL_TYPE_ENUM.PHONE) }}
                  </span>
                </div>
                <button
                  v-if="hasCredential(CREDENTIAL_TYPE_ENUM.PHONE)"
                  class="credential-unbind-btn"
                  @click="handleUnbind(CREDENTIAL_TYPE_ENUM.PHONE)"
                >
                  解绑
                </button>
                <button v-else class="credential-bind-btn" @click="router.push('/user/bindphone')">
                  绑定
                </button>
              </div>

              <!-- 邮箱 -->
              <div class="credential-item">
                <div class="credential-icon email-icon">
                  <svg
                    width="18"
                    height="18"
                    viewBox="0 0 24 24"
                    fill="none"
                    stroke="currentColor"
                    stroke-width="2"
                  >
                    <rect x="2" y="4" width="20" height="16" rx="2" />
                    <polyline points="2,4 12,13 22,4" />
                  </svg>
                </div>
                <div class="credential-info">
                  <span class="credential-label">邮箱</span>
                  <span
                    class="credential-value"
                    :class="{ bound: hasCredential(CREDENTIAL_TYPE_ENUM.EMAIL) }"
                  >
                    {{ getCredentialDisplay(CREDENTIAL_TYPE_ENUM.EMAIL) }}
                  </span>
                </div>
                <button
                  v-if="hasCredential(CREDENTIAL_TYPE_ENUM.EMAIL)"
                  class="credential-unbind-btn"
                  @click="handleUnbind(CREDENTIAL_TYPE_ENUM.EMAIL)"
                >
                  解绑
                </button>
                <button v-else class="credential-bind-btn" @click="router.push('/user/bindemail')">
                  绑定
                </button>
              </div>

              <!-- 微信 -->
              <div class="credential-item">
                <div class="credential-icon wechat-icon">
                  <svg
                    width="18"
                    height="18"
                    viewBox="0 0 24 24"
                    fill="none"
                    stroke="currentColor"
                    stroke-width="2"
                  >
                    <path d="M9 11a3 3 0 1 0 0-6 3 3 0 0 0 0 6z" />
                    <path
                      d="M15.5 7.5c3.2 0 5.5 2.1 5.5 4.8 0 1.4-.6 2.6-1.6 3.5l1.6 3-3.3-1.2a6 6 0 0 1-2.2.4c-3.2 0-5.5-2.1-5.5-4.8"
                    />
                  </svg>
                </div>
                <div class="credential-info">
                  <span class="credential-label">微信</span>
                  <span
                    class="credential-value"
                    :class="{ bound: hasCredential(CREDENTIAL_TYPE_ENUM.WECHAT_MP) }"
                  >
                    {{ getCredentialDisplay(CREDENTIAL_TYPE_ENUM.WECHAT_MP) }}
                  </span>
                </div>
                <button
                  v-if="hasCredential(CREDENTIAL_TYPE_ENUM.WECHAT_MP)"
                  class="credential-unbind-btn"
                  @click="handleUnbind(CREDENTIAL_TYPE_ENUM.WECHAT_MP)"
                >
                  解绑
                </button>
                <button v-else class="credential-bind-btn" @click="router.push('/user/bindwechat')">
                  绑定
                </button>
              </div>
            </div>
          </div>
        </div>

        <!-- 右侧：修改表单 -->
        <div class="profile-right">
          <a-form :model="updateUserForm" layout="vertical">
            <a-form-item label="账号名">
              <a-input
                v-model:value="updateUserForm.userAccount"
                placeholder="请输入账号名"
                size="large"
              />
            </a-form-item>
            <a-form-item label="用户名">
              <a-input
                v-model:value="updateUserForm.userName"
                placeholder="请输入用户名"
                size="large"
              />
            </a-form-item>
            <a-form-item label="头像">
              <div class="avatar-edit-row">
                <a-upload
                  name="avatar"
                  list-type="picture-card"
                  class="avatar-uploader"
                  :show-upload-list="false"
                  :before-upload="beforeAvatarUpload"
                  :custom-request="handleAvatarUpload"
                >
                  <a-avatar
                    v-if="updateUserForm.userAvatar"
                    :src="updateUserForm.userAvatar"
                    :size="80"
                  />
                  <div v-else class="avatar-placeholder">
                    <PlusOutlined />
                    <div>上传头像</div>
                  </div>
                </a-upload>
                <div class="avatar-actions">
                  <span class="avatar-hint">点击头像上传</span>
                  <span class="avatar-hint">支持 JPG、PNG 格式</span>
                </div>
              </div>
            </a-form-item>
            <a-form-item label="简介">
              <a-textarea
                v-model:value="updateUserForm.userProfile"
                placeholder="请输入简介"
                :rows="3"
              />
            </a-form-item>

            <a-divider style="margin: 16px 0">
              <span v-if="needResetPassword" style="color: #ff4d4f; font-weight: bold"
                >⚠️ 请修改默认密码</span
              >
              <span v-else>修改密码（不修改请留空）</span>
            </a-divider>

            <a-alert v-if="needResetPassword" type="warning" show-icon style="margin-bottom: 16px">
              <template #message>
                <span>检测到您正在使用默认密码，请立即修改！</span>
              </template>
              <template #description>
                <span style="color: #666">旧密码已自动填充为默认密码</span>
              </template>
            </a-alert>

            <a-form-item label="旧密码" :required="isPasswordEditing">
              <a-input-password
                v-model:value="updateUserForm.oldPassword"
                :placeholder="needResetPassword ? '已自动填充默认密码' : '请输入旧密码'"
                size="large"
              />
            </a-form-item>
            <a-form-item label="新密码" :required="isPasswordEditing">
              <a-input-password
                v-model:value="updateUserForm.newPassword"
                placeholder="请输入新密码（建议8位以上）"
                size="large"
              />
            </a-form-item>
            <a-form-item label="确认密码" :required="isPasswordEditing">
              <a-input-password
                v-model:value="updateUserForm.checkPassword"
                placeholder="请再次输入新密码"
                size="large"
              />
            </a-form-item>
          </a-form>
        </div>
      </div>
    </a-modal>
  </div>
</template>

<script lang="ts" setup>
import { computed, ref, watch, onMounted } from 'vue'
import {
  AppstoreOutlined,
  CaretDownOutlined,
  CloudUploadOutlined,
  ControlOutlined,
  EditOutlined,
  ExclamationCircleFilled,
  FileImageOutlined,
  FileTextOutlined,
  HomeOutlined,
  LogoutOutlined,
  MenuOutlined,
  PlayCircleOutlined,
  PlusOutlined,
  RobotOutlined,
  UserOutlined,
  WarningOutlined,
} from '@ant-design/icons-vue'
import { message, Modal } from 'ant-design-vue'
import { useRoute, useRouter } from 'vue-router'
import { useLoginUserStore } from '@/stores/useLoginUserStore'
import { userLogout, updateByUser } from '@/api/userController'
import { listCredentials, unbind } from '@/api/userBindController'
import {
  CREDENTIAL_TYPE_ENUM,
  CREDENTIAL_TYPE_MAP,
  type CredentialType,
} from '@/constants/credential'

const router = useRouter()
const route = useRoute()
const loginUserStore = useLoginUserStore()
const mobileMenuOpen = ref(false)

watch(
  () => route.fullPath,
  () => {
    mobileMenuOpen.value = false
  },
)

// 监听路由参数 openSettings，自动打开设置弹窗（从绑定页面返回时触发）
onMounted(() => {
  if (route.query.openSettings === 'true' && loginUserStore.loginUser.id) {
    showUpdateModal()
    // 清除 query 参数，避免刷新页面时再次打开
    router.replace({ query: {} })
  }
})

watch(
  () => route.query.openSettings,
  (val) => {
    if (val === 'true' && loginUserStore.loginUser.id) {
      showUpdateModal()
      router.replace({ query: {} })
    }
  },
)

// 检查是否需要重置密码
const needResetPassword = computed(() => {
  return (
    localStorage.getItem('needResetPassword') === '1' ||
    loginUserStore.loginUser.needResetPassword === 1
  )
})

const navItems = [
  {
    path: '/',
    icon: HomeOutlined,
    label: '主页',
  },
  // {
  //   path: '/search_picture',
  //   icon: AppstoreOutlined,
  //   label: '资源库',
  //   disabled: true,
  // },
  {
    path: '/add_picture',
    icon: CloudUploadOutlined,
    label: '上传',
    children: [
      { path: '/add_picture', icon: FileImageOutlined, label: '上传图片' },
      { path: '/add_document', icon: FileTextOutlined, label: '上传文档' },
      { path: '/add_video', icon: PlayCircleOutlined, label: '上传视频' },
    ],
  },
  {
    path: '/my_space',
    icon: UserOutlined,
    label: '我的空间',
    needLogin: true,
  },
  {
    path: '/ai-assistant',
    icon: RobotOutlined,
    label: 'AI助手',
    disabled: true,
  },
  {
    path: '/admin/dashboard',
    icon: ControlOutlined,
    label: '管理',
    adminOnly: true,
  },
]

const visibleNavItems = computed(() => {
  return navItems.filter((item) => {
    if (item.adminOnly) {
      return loginUserStore.loginUser.userRole === 'admin'
    }
    if (item.needLogin) {
      return !!loginUserStore.loginUser.id
    }
    return true
  })
})

const isActive = (path: string) => {
  if (path === '/') {
    return route.path === '/'
  }
  if (path === '/ai-assistant' || path === '/search_picture') {
    return false
  }
  return route.path.startsWith(path)
}

const showComingSoon = (name: string) => {
  message.info(`${name}功能待开发`)
}

/** 头像上传前校验 */
const beforeAvatarUpload = (file: File) => {
  const isJpgOrPng = file.type === 'image/jpeg' || file.type === 'image/png'
  if (!isJpgOrPng) {
    message.error('只能上传 JPG/PNG 格式的图片')
  }
  const isLt2M = file.size / 1024 / 1024 < 2
  if (!isLt2M) {
    message.error('图片大小不能超过 2MB')
  }
  return isJpgOrPng && isLt2M
}

/** 自定义头像上传（暂时转为 base64 预览，后续对接 COS 上传） */
const handleAvatarUpload = (options: any) => {
  const file = options.file as File
  const reader = new FileReader()
  reader.readAsDataURL(file)
  reader.onload = () => {
    updateUserForm.value.userAvatar = reader.result as string
    message.success('头像已更新，点击确认保存')
  }
}

const handleNavClick = (item: (typeof navItems)[number]) => {
  if (item.disabled) {
    showComingSoon(item.label)
    return
  }
  router.push(item.path)
}

// 用户注销
const doLogout = async () => {
  const res = await userLogout()
  console.log(res)
  // 无论后端返回成功还是失败，都清除前端登录态（后端 RT 已被吊销，本地残留无意义）
  localStorage.removeItem('accessToken')
  localStorage.removeItem('needResetPassword')
  document.cookie = 'refreshToken=; expires=Thu, 01 Jan 1970 00:00:00 UTC; path=/;'
  loginUserStore.setLoginUser({ userName: '未登录' })
  if (res.data.code === 0) {
    message.success('退出登录成功')
  } else {
    message.error('退出登录失败，' + res.data.message)
  }
  await router.push('/')
}

// 修改用户信息弹窗相关逻辑
const isUpdateModalVisible = ref(false)
const updateUserForm = ref<any>({})
const credentials = ref<API.UserOauthVO[]>([])

const DEFAULT_PASSWORD = 'aiZhiKu@2026'

/** 打开弹窗并加载凭证列表 */
const showUpdateModal = async () => {
  // 回显当前登录用户信息
  updateUserForm.value = { ...loginUserStore.loginUser }

  // 如果需要重置密码，自动填充默认密码到旧密码字段
  if (needResetPassword.value) {
    updateUserForm.value.oldPassword = DEFAULT_PASSWORD
  }

  isUpdateModalVisible.value = true

  // 加载凭证列表
  try {
    const res = await listCredentials()
    if (res.data.code === 0) {
      credentials.value = res.data.data || []
    }
  } catch {
    // 静默失败
  }
}

/** 判断是否绑定了指定类型的凭证 */
const hasCredential = (type: string) => {
  return credentials.value.some((c) => c.oauthType === type)
}

/** 获取凭证显示文本 */
const getCredentialDisplay = (type: CredentialType) => {
  const cred = credentials.value.find((c) => c.oauthType === type)
  if (!cred) return '未绑定'

  const value = cred.openId || ''
  if (type === CREDENTIAL_TYPE_ENUM.PHONE) {
    // 手机号脱敏：138****8888
    return value.length >= 7
      ? value.substring(0, 3) + '****' + value.substring(value.length - 4)
      : value
  }
  if (type === CREDENTIAL_TYPE_ENUM.EMAIL) {
    // 邮箱脱敏：q****@qq.com
    const atIndex = value.indexOf('@')
    if (atIndex > 0) {
      const prefix = value.substring(0, atIndex)
      const suffix = value.substring(atIndex)
      return prefix.length > 1 ? prefix[0] + '****' + suffix : value
    }
    return value
  }
  if (type === CREDENTIAL_TYPE_ENUM.WECHAT_MP) {
    return '已绑定'
  }
  return value
}

/** 解绑凭证 */
const handleUnbind = (type: CredentialType) => {
  const typeName = CREDENTIAL_TYPE_MAP[type] || '凭证'
  Modal.confirm({
    title: `解绑${typeName}`,
    content: `确定要解绑${typeName}吗？解绑后将无法使用${typeName}登录。`,
    okText: '确认解绑',
    okType: 'danger',
    cancelText: '取消',
    onOk: async () => {
      try {
        const res = await unbind({ type })
        if (res.data.code === 0) {
          message.success(`${typeName}已解绑`)
          // 刷新凭证列表
          const listRes = await listCredentials()
          if (listRes.data.code === 0) {
            credentials.value = listRes.data.data || []
          }
        } else {
          message.error(res.data.message || '解绑失败')
        }
      } catch {
        message.error('解绑失败，请稍后重试')
      }
    },
  })
}

const handleUpdateModalCancel = () => {
  isUpdateModalVisible.value = false
}

const joinDays = computed(() => {
  const createTime = loginUserStore.loginUser.createTime
  if (!createTime) return 0
  const start = new Date(createTime).getTime()
  const now = new Date().getTime()
  return Math.floor((now - start) / (1000 * 60 * 60 * 24))
})

const isPasswordEditing = computed(() => {
  return !!(
    updateUserForm.value.oldPassword ||
    updateUserForm.value.newPassword ||
    updateUserForm.value.checkPassword
  )
})

const handleUpdateUserInfo = async () => {
  const {
    id,
    userAccount,
    userName,
    userAvatar,
    userProfile,
    oldPassword,
    newPassword,
    checkPassword,
  } = updateUserForm.value

  if (isPasswordEditing.value) {
    if (!oldPassword || !newPassword || !checkPassword) {
      message.error('修改密码时，旧密码、新密码和确认密码均不能为空')
      return
    }
    if (newPassword !== checkPassword) {
      message.error('两次输入的新密码不一致')
      return
    }
  }

  const updateBody: any = {
    updateRequest: {
      id,
      userAccount,
      userName,
      userAvatar,
      userProfile,
    },
  }

  if (isPasswordEditing.value) {
    updateBody.editRequest = {
      id,
      oldPassword,
      newPassword,
      checkPassword,
    }
  }

  const res = await updateByUser(updateBody)
  if (res.data.code === 0) {
    message.success('修改成功')
    isUpdateModalVisible.value = false

    // 如果修改了密码，则退出登录并重定向到登录页
    if (isPasswordEditing.value) {
      // 清除重置密码提示
      localStorage.removeItem('needResetPassword')
      await userLogout()
      loginUserStore.setLoginUser({
        userName: '未登录',
      })
      message.info('密码已修改，请重新登录')
      await router.push('/user/login')
    } else {
      // 刷新全局状态中的当前登录用户信息
      loginUserStore.fetchLoginUser()
    }
  } else {
    message.error('修改失败，' + res.data.message)
  }
}
</script>

<style scoped>
.global-header-root {
  height: 100%;
}

.global-header {
  height: 100%;
  display: flex;
  align-items: center;
  gap: 18px;
}

.brand {
  min-width: 220px;
  display: inline-flex;
  align-items: center;
  gap: 12px;
}

.brand-mark {
  width: 46px;
  height: 46px;
  display: inline-flex;
  align-items: center;
  justify-content: center;
  border-radius: 18px;
  background: rgba(255, 255, 255, 0.64);
  box-shadow: inset 0 1px 0 rgba(255, 255, 255, 0.7);
}

.logo {
  width: 34px;
  height: 34px;
  object-fit: contain;
}

.brand-text {
  display: flex;
  flex-direction: column;
  line-height: 1.1;
}

.brand-text strong {
  color: var(--az-text-primary);
  font-size: 18px;
  letter-spacing: -0.03em;
}

.brand-text small {
  margin-top: 3px;
  color: var(--az-text-tertiary);
  font-size: 11px;
  letter-spacing: 0.08em;
  text-transform: uppercase;
}

.nav-links {
  flex: 1;
  display: flex;
  align-items: center;
  justify-content: center;
  gap: 6px;
  min-width: 0;
}

.nav-item {
  height: 42px;
  padding: 0 15px;
  display: inline-flex;
  align-items: center;
  gap: 8px;
  border: 0;
  border-radius: var(--az-radius-pill);
  color: var(--az-text-secondary);
  background: transparent;
  cursor: pointer;
  transition: all var(--az-duration-base) var(--az-ease-soft);
}

.nav-item:hover,
.nav-item.active {
  color: var(--az-text-primary);
  background: rgba(255, 255, 255, 0.62);
  box-shadow: 0 10px 26px rgba(40, 60, 50, 0.1);
  transform: translateY(-1px);
}

.nav-item.disabled {
  opacity: 0.56;
}

.header-actions {
  min-width: 330px;
  display: flex;
  align-items: center;
  justify-content: flex-end;
  gap: 10px;
}

.mobile-nav-toggle {
  display: none;
}

.user-chip {
  height: 42px;
  display: inline-flex;
  align-items: center;
  gap: 8px;
  max-width: 150px;
  padding: 0 12px 0 6px;
  border: 1px solid var(--az-border-subtle);
  border-radius: var(--az-radius-pill);
  color: var(--az-text-primary);
  background: rgba(255, 255, 255, 0.55);
  cursor: pointer;
}

.user-chip span {
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}

/* 重置密码提示 - 发光按钮 */
.password-reset-btn {
  border: 2px solid #ff4d4f !important;
  animation: glow-border 2s ease-in-out infinite;
  position: relative;
}

.password-reset-btn:hover {
  border-color: #ff7875 !important;
}

@keyframes glow-border {
  0%,
  100% {
    box-shadow:
      0 0 5px rgba(255, 77, 79, 0.3),
      0 0 10px rgba(255, 77, 79, 0.1);
  }
  50% {
    box-shadow:
      0 0 10px rgba(255, 77, 79, 0.6),
      0 0 20px rgba(255, 77, 79, 0.3),
      0 0 30px rgba(255, 77, 79, 0.1);
  }
}

/* 重置密码感叹号图标 */
.password-reset-icon {
  color: #ff4d4f;
  font-size: 16px;
  animation: icon-pulse 1.5s ease-in-out infinite;
  filter: drop-shadow(0 0 4px rgba(255, 77, 79, 0.6));
}

@keyframes icon-pulse {
  0%,
  100% {
    transform: scale(1);
    opacity: 1;
  }
  50% {
    transform: scale(1.2);
    opacity: 0.8;
  }
}

/* 重置密码提示横幅 */
.password-reset-banner {
  background: linear-gradient(135deg, #fff1f0, #fffbe6) !important;
  cursor: default !important;
  display: flex;
  align-items: center;
  gap: 8px;
  padding: 10px 14px;
  border-bottom: 2px solid #ff4d4f;
  border-left: 3px solid #ff4d4f;
}

.password-reset-banner span {
  color: #cf1322;
  font-size: 13px;
  font-weight: 500;
}

@media (max-width: 1120px) {
  .brand {
    min-width: auto;
  }

  .brand-text small {
    display: none;
  }

  .nav-item > span:not(.anticon) {
    display: none;
  }
  .nav-sub-arrow {
    margin-left: 2px;
    font-size: 10px;
    opacity: 0.5;
  }
  .nav-item:hover .nav-sub-arrow {
    opacity: 0.8;
  }

  .header-actions {
    min-width: auto;
  }
}

@media (max-width: 960px) {
  .global-header {
    justify-content: space-between;
    gap: 10px;
  }

  .nav-links,
  .desktop-about,
  .user-chip .user-name {
    display: none;
  }

  .brand {
    gap: 7px;
  }

  .brand-mark,
  .mobile-nav-toggle,
  .user-chip {
    width: 40px;
    height: 40px;
    flex-shrink: 0;
  }

  .logo {
    width: 27px;
    height: 27px;
  }

  .header-actions {
    gap: 6px;
  }

  .user-chip {
    justify-content: center;
    padding: 0;
  }

  .password-reset-icon {
    position: absolute;
    inset: auto -2px -1px auto;
    background: #fff;
    border-radius: 50%;
  }

  .mobile-nav-toggle {
    display: inline-grid;
    place-items: center;
    padding: 0;
    border: 1px solid var(--az-border-subtle);
    border-radius: 12px;
    background: var(--az-surface-strong);
    color: var(--az-text-primary);
    font-size: 18px;
    cursor: pointer;
  }

  :global(.mobile-nav-overlay .ant-dropdown-menu) {
    max-height: min(70dvh, 440px);
    overflow-y: auto;
  }

  :global(.mobile-nav-overlay .ant-dropdown-menu-title-content > .anticon) {
    margin-inline-end: 6px;
  }
}

/* ══════════════════════════════════════════════════════
   修改个人信息弹窗（左右布局）
═══════════════════════════════════════════════════════ */
.profile-modal {
  display: flex;
  min-height: 480px;
}

/* ── 左侧面板 ─────────────────────────────────────── */
.profile-left {
  flex: 0 0 280px;
  background: linear-gradient(
    160deg,
    rgba(127, 155, 138, 0.12) 0%,
    rgba(181, 166, 203, 0.1) 60%,
    rgba(138, 168, 200, 0.08) 100%
  );
  border-right: 1px solid rgba(0, 0, 0, 0.06);
  display: flex;
  flex-direction: column;
  padding: 24px 20px;
}

.profile-user-info {
  display: flex;
  flex-direction: column;
  align-items: center;
  padding-bottom: 20px;
  border-bottom: 1px solid rgba(0, 0, 0, 0.06);
  margin-bottom: 20px;
}

.profile-username {
  margin: 12px 0 4px;
  font-size: 18px;
  font-weight: 700;
  color: var(--az-text-primary);
}

.profile-account {
  margin: 0;
  font-size: 13px;
  color: var(--az-text-tertiary);
}

.profile-join-info {
  margin-top: 8px;
  font-size: 12px;
  color: var(--az-text-tertiary);
  text-align: center;
}

.profile-join-days {
  color: orangered;
  font-weight: 700;
  font-size: 14px;
}

/* ── 凭证列表 ─────────────────────────────────────── */
.profile-credentials {
  flex: 1;
}

.credentials-title {
  margin: 0 0 12px;
  font-size: 13px;
  font-weight: 600;
  color: var(--az-text-secondary);
  text-transform: uppercase;
  letter-spacing: 0.05em;
}

.credential-list {
  display: flex;
  flex-direction: column;
  gap: 10px;
}

.credential-item {
  display: flex;
  align-items: center;
  gap: 10px;
  padding: 10px 12px;
  border-radius: 12px;
  background: rgba(255, 255, 255, 0.6);
  border: 1px solid rgba(0, 0, 0, 0.04);
  transition: all 0.2s ease;
}

.credential-item:hover {
  background: rgba(255, 255, 255, 0.9);
  box-shadow: 0 2px 8px rgba(0, 0, 0, 0.06);
}

.credential-icon {
  width: 36px;
  height: 36px;
  border-radius: 10px;
  display: flex;
  align-items: center;
  justify-content: center;
  flex-shrink: 0;
}

.phone-icon {
  background: rgba(127, 155, 138, 0.15);
  color: #5f7f6d;
}

.email-icon {
  background: rgba(138, 168, 200, 0.15);
  color: #5f86a8;
}

.wechat-icon {
  background: rgba(7, 193, 96, 0.15);
  color: #07c160;
}

.credential-info {
  flex: 1;
  min-width: 0;
  display: flex;
  flex-direction: column;
  gap: 2px;
}

.credential-label {
  font-size: 11px;
  color: var(--az-text-tertiary);
}

.credential-value {
  font-size: 13px;
  color: var(--az-text-secondary);
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.credential-value.bound {
  color: var(--az-text-primary);
  font-weight: 500;
}

.credential-unbind-btn {
  padding: 4px 10px;
  border-radius: 8px;
  border: 1px solid rgba(255, 77, 79, 0.3);
  background: rgba(255, 77, 79, 0.06);
  color: #ff4d4f;
  font-size: 12px;
  cursor: pointer;
  transition: all 0.2s ease;
  flex-shrink: 0;
}

.credential-unbind-btn:hover {
  background: rgba(255, 77, 79, 0.12);
  border-color: rgba(255, 77, 79, 0.5);
}

.credential-bind-btn {
  padding: 4px 10px;
  border-radius: 8px;
  border: 1px solid rgba(127, 155, 138, 0.3);
  background: rgba(127, 155, 138, 0.06);
  color: var(--az-accent-strong);
  font-size: 12px;
  cursor: pointer;
  transition: all 0.2s ease;
  flex-shrink: 0;
}

.credential-bind-btn:hover {
  background: rgba(127, 155, 138, 0.12);
  border-color: rgba(127, 155, 138, 0.5);
}

/* ── 右侧面板 ─────────────────────────────────────── */
.profile-right {
  flex: 1;
  padding: 24px 28px;
  overflow-y: auto;
}

/* 头像编辑行 */
.avatar-edit-row {
  display: flex;
  align-items: center;
  gap: 16px;
}

/* 上传组件样式覆盖 */
.avatar-uploader :deep(.ant-upload) {
  width: 88px;
  height: 88px;
  border-radius: 16px;
  border: 2px dashed rgba(0, 0, 0, 0.12);
  background: rgba(255, 255, 255, 0.6);
  cursor: pointer;
  transition: all 0.2s ease;
  display: flex;
  align-items: center;
  justify-content: center;
  padding: 0;
  overflow: hidden;
}

.avatar-uploader :deep(.ant-upload:hover) {
  border-color: var(--az-accent);
  background: rgba(255, 255, 255, 0.9);
}

.avatar-placeholder {
  display: flex;
  flex-direction: column;
  align-items: center;
  gap: 4px;
  color: var(--az-text-tertiary);
  font-size: 12px;
}

.avatar-placeholder svg {
  font-size: 20px;
}

.avatar-actions {
  display: flex;
  flex-direction: column;
  gap: 4px;
}

.avatar-hint {
  font-size: 12px;
  color: var(--az-text-tertiary);
}

/* ── 响应式 ─────────────────────────────────────────── */
@media (max-width: 640px) {
  .profile-modal {
    flex-direction: column;
  }

  .profile-left {
    flex: 0 0 auto;
    border-right: none;
    border-bottom: 1px solid rgba(0, 0, 0, 0.06);
  }

  .credential-list {
    flex-direction: row;
    flex-wrap: wrap;
  }

  .credential-item {
    flex: 1;
    min-width: 140px;
  }
}
</style>
