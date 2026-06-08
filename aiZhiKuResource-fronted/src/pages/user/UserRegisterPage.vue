<template>
  <div id="userRegisterPage">
    <h2 class="title">AiZhiKuResource - 用户注册</h2>
    <div class="desc">AiZhiKuResource</div>

    <a-form
      :model="formState"
      name="basic"
      label-align="left"
      autocomplete="off"
      @finish="handleSubmit"
    >
      <a-form-item name="userAccount" :rules="[{ required: true, message: '请输入账号' }]">
        <a-input v-model:value="formState.userAccount" placeholder="请输入账号" />
      </a-form-item>

      <a-form-item
        name="userPassword"
        :rules="[
          { required: true, message: '请输入密码' },
          { min: 6, message: '密码不能小于 6 位' },
        ]"
      >
        <a-input-password v-model:value="formState.userPassword" placeholder="请输入密码" />
      </a-form-item>

      <a-form-item
        name="checkPassword"
        :rules="[
          { required: true, message: '请输入确认密码' },
          { min: 6, message: '确认密码不能小于 6 位' },
        ]"
      >
        <a-input-password v-model:value="formState.checkPassword" placeholder="请再次输入密码" />
      </a-form-item>

      <!-- 图形验证码：后端 UserController.register() 必须校验，防止机器人批量注册 -->
      <a-form-item name="captchaCode" :rules="[{ required: true, message: '请输入图形验证码' }]">
        <a-row :gutter="8" align="middle">
          <a-col :flex="1">
            <a-input v-model:value="formState.captchaCode" placeholder="图形验证码" />
          </a-col>
          <a-col>
            <!-- 点击图片可刷新验证码（注册失败后也会自动刷新） -->
            <img
              :src="captchaBase64"
              alt="验证码"
              class="captcha-img"
              title="点击刷新"
              @click="fetchCaptcha"
            />
          </a-col>
        </a-row>
      </a-form-item>

      <div class="tips">
        已有账号？<RouterLink to="/user/login">去登录</RouterLink>
      </div>

      <a-form-item>
        <a-button type="primary" html-type="submit" style="width: 100%">注册</a-button>
      </a-form-item>
    </a-form>
  </div>
</template>

<script setup lang="ts">
import { reactive, ref, onMounted } from 'vue'
import { useRouter } from 'vue-router'
import { message } from 'ant-design-vue'
import { userRegister } from '@/api/userController'
import myAxios from '@/request'

const router = useRouter()

// ── 图形验证码 ────────────────────────────────────────────────────────────
const captchaBase64 = ref('')  // base64 图片
const captchaKey = ref('')     // 验证码 key，注册时一起提交给后端

/**
 * 获取/刷新图形验证码
 * 接口：GET /user/captcha → { base64Image, captchaKey }
 */
const fetchCaptcha = async () => {
  const res = await myAxios.get('/user/captcha')
  if (res.data.code === 0) {
    // 后端返回纯 base64 字符串，img 标签需要完整 data URL 才能渲染
    // 若后端已包含 "data:image/png;base64," 前缀则直接赋值即可
    const raw = res.data.data.base64Image as string
    captchaBase64.value = raw.startsWith('data:') ? raw : `data:image/png;base64,${raw}`
    captchaKey.value = res.data.data.captchaKey
  }
}

// 页面加载时预取验证码
onMounted(fetchCaptcha)

// ── 表单数据 ──────────────────────────────────────────────────────────────
// captchaKey 不在表单字段里显示，由 fetchCaptcha 单独维护，提交时手动拼入
const formState = reactive<{
  userAccount: string
  userPassword: string
  checkPassword: string
  captchaCode: string
}>({
  userAccount: '',
  userPassword: '',
  checkPassword: '',
  captchaCode: '',  // 用户输入的验证码答案
})

// ── 提交注册 ──────────────────────────────────────────────────────────────
const handleSubmit = async (values: any) => {
  // 前端二次校验两次密码是否一致（后端也会校验，这里做快速反馈）
  if (formState.userPassword !== formState.checkPassword) {
    message.error('两次输入的密码不一致')
    return
  }

  // 将 captchaKey 拼入提交数据（后端用它从 Redis 取验证码原文进行比对）
  const res = await userRegister({
    ...values,
    captchaKey: captchaKey.value,
  })

  if (res.data.code === 0 && res.data.data) {
    message.success('注册成功，请登录')
    router.push({ path: '/user/login', replace: true })
  } else {
    message.error('注册失败：' + res.data.message)
    // 注册失败后刷新验证码并清空输入，避免用户再次提交时因验证码已消费而报错
    fetchCaptcha()
    formState.captchaCode = ''
  }
}
</script>

<style scoped>
#userRegisterPage {
  max-width: 360px;
  margin: 0 auto;
}

.title {
  text-align: center;
  margin-bottom: 16px;
}

.desc {
  text-align: center;
  color: #bbb;
  margin-bottom: 16px;
}

.captcha-img {
  height: 32px;
  cursor: pointer;
  border-radius: 4px;
  border: 1px solid #d9d9d9;
  vertical-align: middle;
}

.tips {
  margin-bottom: 16px;
  color: #bbb;
  font-size: 13px;
  text-align: right;
}
</style>
