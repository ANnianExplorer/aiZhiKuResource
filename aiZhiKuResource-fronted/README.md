# aiZhiKuResource-fronted

This template should help get you started developing with Vue 3 in Vite.

## Recommended IDE Setup

[VSCode](https://code.visualstudio.com/) + [Volar](https://marketplace.visualstudio.com/items?itemName=Vue.volar) (and disable Vetur).

## Type Support for `.vue` Imports in TS

TypeScript cannot handle type information for `.vue` imports by default, so we replace the `tsc` CLI with `vue-tsc` for type checking. In editors, we need [Volar](https://marketplace.visualstudio.com/items?itemName=Vue.volar) to make the TypeScript language service aware of `.vue` types.

## Customize configuration

See [Vite Configuration Reference](https://vite.dev/config/).

## Project Setup

```sh
npm install
```

### 团队图片协作编辑

编辑器通过已登录的 HTTP 客户端申请一次性票据，再连接同站点的 `/api/ws/picture/edit`。生产反向代理需将该路径的 WebSocket Upgrade 请求转发至后端。HTTPS 页面使用 WSS。代理访问日志应省略握手 URL 的查询参数，以免记录票据。

默认使用同源连接。跨域部署时，构建前端时设置 `VITE_PICTURE_EDIT_WS_BASE_URL` 指向 WebSocket 服务来源，并在后端的 `PICTURE_EDIT_WS_ALLOWED_ORIGINS` 填写允许访问的页面来源（含协议和非默认端口，多个来源用英文逗号分隔）。

### Compile and Hot-Reload for Development

```sh
npm run dev
```

### Type-Check, Compile and Minify for Production

```sh
npm run build
```

### Lint with [ESLint](https://eslint.org/)

```sh
npm run lint
```
