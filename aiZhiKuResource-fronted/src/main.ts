import { createApp } from 'vue'
import { createPinia } from 'pinia'

import App from '@/App.vue'
import router from '@/router'
import Antd from 'ant-design-vue'
import 'ant-design-vue/dist/reset.css'
import '@/styles/theme.css'
import '@/access/index.ts'
// import VueCropper from 'vue-cropper';
// import 'vue-cropper/dist/index.css'; // 引入 vue-cropper 的样式  先换成新的 cropper-next-vue

const app = createApp(App)
app.use(Antd)
app.use(createPinia())
// app.use(VueCropper)

app.use(router)
app.mount('#app')
