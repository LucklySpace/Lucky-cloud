# Lucky Cloud Nginx

本目录提供本地/局域网 HTTPS 入口，适合调试 `im-system-ui`、IM WebSocket、视频通话信令和 LiveKit。

## 使用

```bash
cd deploy/nginx
./nginx-lucky.sh
```

注意：仓库内置的 `deploy/nginx/sbin/nginx` 如果没有编译 `ngx_http_ssl_module`，不能启动 HTTPS。脚本会自动检测并拒绝启动半残配置。macOS 建议安装支持 SSL 的 nginx 后指定：

```bash
brew install nginx
NGINX_BIN=/opt/homebrew/bin/nginx ./nginx-lucky.sh start
```

也可以直接指定动作：

```bash
./nginx-lucky.sh start
./nginx-lucky.sh restart
./nginx-lucky.sh stop
./nginx-lucky.sh status
```

默认端口：

```text
HTTP   8088
HTTPS  8443
```

需要 443 时：

```bash
HTTPS_PORT=443 ./nginx-lucky.sh restart
```

## 局域网访问

脚本会自动探测本机局域网 IP，并生成包含 `localhost`、`127.0.0.1`、局域网 IP 的自签证书。

证书位置：

```text
deploy/nginx/certs/lucky-cloud.crt
deploy/nginx/certs/lucky-cloud.key
```

局域网其它设备访问时，需要信任 `lucky-cloud.crt`，否则浏览器或客户端会提示自签证书不可信。

## 视频通话

Nginx 暴露：

```text
/im/        -> im-gateway -> im-connect WebSocket
/live/      -> im-gateway -> im-live WebSocket 信令
/livekit/   -> LiveKit WebSocket/API，默认 127.0.0.1:7880
```

`im-live` 下发给客户端的 LiveKit 地址建议配置为：

```bash
LIVEKIT_SERVER_URL=wss://<本机局域网IP>:8443/livekit
```

注意：Nginx 只代理 HTTPS/WSS。WebRTC 媒体流仍需要 LiveKit 的 UDP/TCP 端口可达：

```text
UDP 3478   TURN
UDP 50000 ICE UDP mux
TCP 7881   ICE TCP fallback
```

如果手机或其它电脑在局域网里连不上音视频，请同步修改 `deploy/docker/livekit.yaml`：

```yaml
rtc:
  node_ip: <本机局域网IP>
```

然后重启 LiveKit。

## 常用覆盖项

```bash
HTTP_PORT=8088 \
HTTPS_PORT=8443 \
LUCKY_GATEWAY_PORT=9191 \
SYSTEM_PORT=18088 \
LIVEKIT_PORT=7880 \
./nginx-lucky.sh restart
```
