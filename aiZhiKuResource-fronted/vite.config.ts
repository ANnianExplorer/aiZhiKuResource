import { fileURLToPath, URL } from 'node:url'

import { defineConfig } from 'vite'
import vue from '@vitejs/plugin-vue'

// https://vite.dev/config/
export default defineConfig({
  server:{
    port: 3000, // 可以自定义前端端口，默认是 5173
    // cpolar 内网穿透访问开发服务器时，放行 cpolar 临时域名（Vite 默认只允许 localhost）
    allowedHosts: ['.cpolar.cn'], // 点前缀 = 匹配任意 cpolar.cn 子域名；如需彻底放行可改 true
    proxy:{
      '/api':{
        target:'http://localhost:9527',
        changeOrigin:true
      }
    }
  },
  // 预览模式（npm run preview）：服务预构建产物，无按需编译延迟——内网穿透/演示场景远快于 dev
  preview:{
    port: 3000, // 与 dev 同端口，cpolar 转发目标不用改
    allowedHosts: ['.cpolar.cn'],
    proxy:{
      '/api':{
        target:'http://localhost:9527',
        changeOrigin:true
      }
    }
  },
  plugins: [
    vue(),
  ],
  resolve: {
    alias: {
      '@': fileURLToPath(new URL('./src', import.meta.url))
    },
  },
})