# Nacos 一键配置发布

`deploy-nacos-config.sh` 用于把 `deploy/nacos/<env>/*.yml` 发布到 Nacos。脚本会先读取 `.env.<env>`，再渲染 YAML 中的 `${VAR}` 或 `${VAR:default}` 占位符，最后逐个调用 Nacos OpenAPI 发布配置。

## 快速使用

先检查将要发布的内容：

```bash
deploy/nacos/deploy-nacos-config.sh --env dev --dry-run
```

确认无误后发布：

```bash
deploy/nacos/deploy-nacos-config.sh --env dev
```

只发布单个 YAML dataId，避免触碰同环境的其他服务配置：

```bash
deploy/nacos/deploy-nacos-config.sh --env dev --data-id im-risk-dev.yml
```

兼容旧入口：

```bash
deploy/nacos/import-nacos-config-dev.sh
deploy/nacos/import-nacos-config-local.sh
deploy/nacos/import-nacos-config-prod.sh
```

## 环境与命名空间

支持的环境：

| 环境 | 配置目录 | 默认 env 文件 | 默认 Nacos namespace |
| --- | --- | --- | --- |
| `local` | `deploy/nacos/local` | `.env.local` | public |
| `dev` | `deploy/nacos/dev` | `.env.dev` | `dev` |
| `prod` | `deploy/nacos/prod` | `.env.prod` | `prod` |

可通过环境变量覆盖：

```bash
NACOS_SERVER_ADDR=127.0.0.1:8848 \
NACOS_CONFIG_GROUP=DEFAULT_GROUP \
NACOS_NAMESPACE=dev \
deploy/nacos/deploy-nacos-config.sh --env dev
```

如果 Nacos 开启认证，设置：

```bash
NACOS_USERNAME=nacos
NACOS_PASSWORD='你的Nacos密码'
deploy/nacos/deploy-nacos-config.sh --env dev
```

## 严格校验

脚本会做这些检查：

- 目标环境必须是 `dev/local/prod`。
- 必须存在 `deploy/nacos/.env.<env>` 和对应配置目录。
- 发布前检查 Nacos readiness，除非显式 `--skip-health`。
- 默认会渲染 `${VAR}` 占位符，缺少无默认值的变量会立即失败。
- 渲染后若仍有未解析占位符，会拒绝发布。
- 每个 `dataId` 发布都检查 HTTP 状态和 Nacos 返回值，失败立即中止。
- `prod` 环境如果仍有 `CHANGE_ME` 值，会拒绝发布。
- `--dry-run` 只渲染和校验，不连接 Nacos 发布；预览会隐藏 password/secret/token 等敏感值。

## 常用选项

```bash
# 只校验和预览
deploy/nacos/deploy-nacos-config.sh --env dev --dry-run

# 发布原始 YAML，不渲染 ${VAR}
deploy/nacos/deploy-nacos-config.sh --env dev --no-render

# Nacos readiness 接口不可用时跳过健康检查
deploy/nacos/deploy-nacos-config.sh --env dev --skip-health

# 只发布指定 YAML dataId
deploy/nacos/deploy-nacos-config.sh --env dev --data-id im-risk-dev.yml
```

## 移动端 CORS 白名单

只有 Gateway 处理 CORS，下游服务不重复写 `Access-Control-*` 响应头。`IM_CORS_ALLOWED_ORIGINS`
必须是逗号分隔的完整 Origin，禁止 `*`、路径、查询参数和片段。local/dev 默认允许 lucky-client
的 Vite 端口与打包后的 Tauri WebView；prod 只允许 `tauri://localhost` 和
`http://tauri.localhost`，不允许开发服务器。

CORS 只约束浏览器/WebView，不能证明请求一定来自官方 App。生产中的客户端真实性仍应通过 OAuth2 PKCE、
Apple App Attest / Google Play Integrity 等设备证明控制，不能把可提取的固定密钥放进客户端代替设备证明。

## Message 启动 Redis WRONGPASS 排查

`message` 模块的 Redisson 会读取 `spring.data.redis.password`。如果 Nacos 中 `im-message-dev.yml` 仍是旧配置，或者发布时 Redis 密码变量错误，就会出现：

```text
RedisWrongPasswordException: WRONGPASS invalid username-password pair
```

dev 环境应由 `.env.dev` 中的 `REDIS_PASSWORD` 渲染到：

```yaml
spring:
  data:
    redis:
      password: <REDIS_PASSWORD>
```

处理步骤：

```bash
deploy/nacos/deploy-nacos-config.sh --env dev --dry-run
deploy/nacos/deploy-nacos-config.sh --env dev
```

发布后重启 `im-message`，确保它读取的是最新 Nacos 配置。
