# 前端多阶段构建：pnpm 构建静态资源 → nginx 托管 + /api 反代到网关
FROM node:22-alpine AS build
WORKDIR /app
RUN corepack enable
# 先装依赖（利用层缓存）
COPY package.json pnpm-lock.yaml pnpm-workspace.yaml ./
RUN pnpm install --frozen-lockfile
COPY . .
# 同源部署：VITE_API_BASE_URL 留空，由 nginx 把 /api 反代到网关
RUN pnpm build

FROM nginx:1.27-alpine
COPY nginx.conf /etc/nginx/conf.d/default.conf
COPY --from=build /app/dist /usr/share/nginx/html
EXPOSE 80
