# Release API 与发布渠道契约

`im-system` 是客户端发布数据的唯一事实来源。后台在“应用发布”中维护应用、版本和资产；`lucky-client` 与 `lucky-mobile` 只读取公开 Release API。旧 `im-platform` updater 接口仅用于兼容，不再承载新版本发布。

## 固定标识

| 客户端 | appCode | bundle/application id | 平台 |
| --- | --- | --- | --- |
| Lucky Desktop | `lucky-desktop` | `com.xy.im` | `windows` / `darwin` / `linux` |
| Lucky Mobile | `lucky-mobile` | `com.xy.mobile` | `android` / `ios` |

渠道统一为 `stable`、`beta`、`alpha`、`canary`、`nightly`、`internal`、`store`。正式客户端默认 `stable`，构建环境可通过客户端各自的 `RELEASE_CHANNEL` 配置切换。

## 公开接口

- 通用检查：`GET /system/api/v1/releases/{appCode}/latest`
- Tauri：`GET /system/api/v1/releases/lucky-desktop/tauri/{target}/{arch}/{currentVersion}`

通用检查必须传 `currentVersion`、`platform`；可传 `currentBuildNumber`、`arch`、`packageType`、`variant`、`channel`。客户端使用 `X-Release-Device-Id` 传稳定安装标识，服务端据此做确定性灰度分桶；`X-Release-Channel` 可作为渠道参数的替代。存在可升级且有匹配资产时返回 `200`，否则返回 `204`。

公开端点只开放 GET，不经过登录鉴权；发布、上传、启停和删除仍由 `/system/api/v1/im-admin/releases/**` 的 `im:release` 权限保护。

## 发布顺序

1. 创建或选择应用，appCode 必须使用上表固定值。
2. 创建草稿版本，填写 SemVer、构建号、渠道、最低系统/客户端版本和灰度比例。
3. 上传各平台资产。Tauri 资产必须包含 updater 签名；其他资产至少保留 SHA-256 校验值。
4. 检查平台、架构、包类型、变体和下载 URL 后，将版本状态改为“已发布”。
5. 先用内部渠道或小比例灰度验证；灰度身份由安装 ID 稳定命中，不应使用随机值。

服务端仅向公共检查返回更高版本（或同版本更高构建号）；`allowDowngrade` 不会使自动更新主动降级。`stable` 渠道会排除预发布记录。

桌面端默认配置不保存生产 Release 地址：开发模式由 `src-tauri/tauri.dev.conf.json` 指向本地网关；正式构建必须显式注入 HTTPS 网关根地址，例如：

```shell
RELEASE_API_BASE_URL=https://api.example.com pnpm tauri:release
```

构建脚本会将地址规范化后注入 Tauri updater；变量缺失、URL 非法或不是 HTTPS 时立即终止，避免把本地或无效端点打入正式安装包。正式构建还必须注入与 `src-tauri/tauri.conf.json` 公钥配对的 `TAURI_SIGNING_PRIVATE_KEY`（以及需要时的密码），否则不能产出可被客户端验签安装的 updater 资产。私钥不得写入仓库或上传发布后台。
