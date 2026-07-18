# im-system-ui

基于 `Vue 3 + Vite + TypeScript + Element Plus + Pinia + Axios` 的 IM System 后台管理前端。

## 管理范围

- IM 用户、关系链、群、消息审计、通知、表情、通话管理
- OSS 文件与图片资源管理
- Leaf 发号管理
- 系统用户、角色、菜单与权限管理

## 本地运行

```bash
pnpm install
pnpm dev
```

默认代理到 `http://localhost:8080`，可通过 `VITE_API_PROXY_TARGET` 或 `VITE_API_BASE_URL` 调整。
