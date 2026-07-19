#!/usr/bin/env bash
set -euo pipefail

SCRIPT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
NGINX_PREFIX="$SCRIPT_DIR"
REQUESTED_NGINX_BIN="${NGINX_BIN:-}"
NGINX_BIN=""
NGINX_CONF="$NGINX_PREFIX/conf/nginx.conf"
NGINX_TEMPLATE="$NGINX_PREFIX/conf/lucky-cloud-https.conf.template"
CERT_DIR="$NGINX_PREFIX/certs"
LOG_DIR="$NGINX_PREFIX/logs"
RUN_DIR="$NGINX_PREFIX/run"
PID_FILE="$LOG_DIR/nginx.pid"

HTTP_PORT="${HTTP_PORT:-8088}"
HTTPS_PORT="${HTTPS_PORT:-8443}"
GATEWAY_HOST="${LUCKY_GATEWAY_HOST:-127.0.0.1}"
GATEWAY_PORT="${LUCKY_GATEWAY_PORT:-9191}"
SYSTEM_HOST="${SYSTEM_HOST:-127.0.0.1}"
SYSTEM_PORT="${SYSTEM_PORT:-18088}"
LIVEKIT_HOST="${LIVEKIT_HOST:-127.0.0.1}"
LIVEKIT_PORT="${LIVEKIT_PORT:-7880}"
CLIENT_MAX_BODY_SIZE="${CLIENT_MAX_BODY_SIZE:-1024m}"
SYSTEM_UI_ROOT="${SYSTEM_UI_ROOT:-$SCRIPT_DIR/../../im-system/im-system-ui/dist}"
CERT_DAYS="${CERT_DAYS:-825}"

nginx_has_ssl() {
  local bin="$1"
  [[ -x "$bin" ]] || return 1
  "$bin" -V 2>&1 | grep -q -- '--with-http_ssl_module'
}

select_nginx_bin() {
  local candidates=()
  if [[ -n "$REQUESTED_NGINX_BIN" ]]; then
    candidates+=("$REQUESTED_NGINX_BIN")
  fi
  candidates+=(
    "$NGINX_PREFIX/sbin/nginx"
    "/opt/homebrew/bin/nginx"
    "/usr/local/bin/nginx"
    "/usr/sbin/nginx"
  )
  if command -v nginx >/dev/null 2>&1; then
    candidates+=("$(command -v nginx)")
  fi

  local first_existing=""
  local bin
  for bin in "${candidates[@]}"; do
    [[ -n "$bin" && -x "$bin" ]] || continue
    [[ -n "$first_existing" ]] || first_existing="$bin"
    if nginx_has_ssl "$bin"; then
      NGINX_BIN="$bin"
      return
    fi
  done

  NGINX_BIN="$first_existing"
}

detect_lan_ip() {
  local ip=""
  if command -v ipconfig >/dev/null 2>&1; then
    ip="$(ipconfig getifaddr en0 2>/dev/null || true)"
    [[ -n "$ip" ]] || ip="$(ipconfig getifaddr en1 2>/dev/null || true)"
  fi
  if [[ -z "$ip" ]] && command -v hostname >/dev/null 2>&1; then
    ip="$(hostname -I 2>/dev/null | awk '{print $1}' || true)"
  fi
  if [[ -z "$ip" ]]; then
    ip="$(ifconfig 2>/dev/null | awk '/inet / && $2 !~ /^127\\./ {print $2; exit}' || true)"
  fi
  echo "${LAN_IP:-${ip:-127.0.0.1}}"
}

LAN_IP="$(detect_lan_ip)"

usage() {
  cat <<EOF
Usage:
  ./nginx-lucky.sh [start|stop|restart|reload|status|test|cert|url]

Environment:
  LAN_IP=$LAN_IP
  HTTP_PORT=$HTTP_PORT
  HTTPS_PORT=$HTTPS_PORT
  LUCKY_GATEWAY=$GATEWAY_HOST:$GATEWAY_PORT
  SYSTEM=$SYSTEM_HOST:$SYSTEM_PORT
  IM_WS=via gateway
  LIVE_WS=via gateway
  LIVEKIT=$LIVEKIT_HOST:$LIVEKIT_PORT
  NGINX_BIN=${NGINX_BIN:-auto}
EOF
}

require_ssl_nginx() {
  select_nginx_bin
  if [[ -z "$NGINX_BIN" ]]; then
    cat >&2 <<EOF
nginx not found.

Install nginx with SSL support, or pass NGINX_BIN:
  brew install nginx
  NGINX_BIN=/path/to/nginx ./nginx-lucky.sh start
EOF
    exit 1
  fi
  if ! nginx_has_ssl "$NGINX_BIN"; then
    cat >&2 <<EOF
nginx found but it was built without ngx_http_ssl_module:
  $NGINX_BIN

HTTPS needs nginx built with:
  --with-http_ssl_module

macOS recommended:
  brew install nginx
  NGINX_BIN=/opt/homebrew/bin/nginx ./nginx-lucky.sh start

Current bundled nginx can still serve HTTP, but this script intentionally
does not start a non-HTTPS entry for video call testing.
EOF
    exit 1
  fi
}

ensure_dirs() {
  mkdir -p "$CERT_DIR" "$LOG_DIR" "$RUN_DIR"
}

escape_sed() {
  printf '%s' "$1" | sed -e 's/[\/&]/\\&/g'
}

render_conf() {
  ensure_dirs
  if [[ ! -f "$NGINX_TEMPLATE" ]]; then
    echo "missing template: $NGINX_TEMPLATE" >&2
    exit 1
  fi
  local ui_root
  ui_root="$(cd "$SYSTEM_UI_ROOT" 2>/dev/null && pwd || printf '%s' "$SYSTEM_UI_ROOT")"
  sed \
    -e "s/__HTTP_PORT__/$(escape_sed "$HTTP_PORT")/g" \
    -e "s/__HTTPS_PORT__/$(escape_sed "$HTTPS_PORT")/g" \
    -e "s/__GATEWAY_HOST__/$(escape_sed "$GATEWAY_HOST")/g" \
    -e "s/__GATEWAY_PORT__/$(escape_sed "$GATEWAY_PORT")/g" \
    -e "s/__SYSTEM_HOST__/$(escape_sed "$SYSTEM_HOST")/g" \
    -e "s/__SYSTEM_PORT__/$(escape_sed "$SYSTEM_PORT")/g" \
    -e "s/__LIVEKIT_HOST__/$(escape_sed "$LIVEKIT_HOST")/g" \
    -e "s/__LIVEKIT_PORT__/$(escape_sed "$LIVEKIT_PORT")/g" \
    -e "s/__CLIENT_MAX_BODY_SIZE__/$(escape_sed "$CLIENT_MAX_BODY_SIZE")/g" \
    -e "s/__SSL_CERTIFICATE__/$(escape_sed "$CERT_DIR/lucky-cloud.crt")/g" \
    -e "s/__SSL_CERTIFICATE_KEY__/$(escape_sed "$CERT_DIR/lucky-cloud.key")/g" \
    -e "s/__SYSTEM_UI_ROOT__/$(escape_sed "$ui_root")/g" \
    "$NGINX_TEMPLATE" > "$NGINX_CONF"
}

generate_cert() {
  ensure_dirs
  local key="$CERT_DIR/lucky-cloud.key"
  local crt="$CERT_DIR/lucky-cloud.crt"
  local cnf="$RUN_DIR/lucky-cloud-openssl.cnf"
  if [[ -f "$key" && -f "$crt" && "${FORCE_CERT:-false}" != "true" ]]; then
    return
  fi

  cat > "$cnf" <<EOF
[req]
default_bits = 2048
prompt = no
default_md = sha256
distinguished_name = dn
x509_extensions = v3_req

[dn]
CN = lucky-cloud.local

[v3_req]
basicConstraints = CA:FALSE
keyUsage = digitalSignature, keyEncipherment
extendedKeyUsage = serverAuth
subjectAltName = @alt_names

[alt_names]
DNS.1 = localhost
DNS.2 = lucky-cloud.local
IP.1 = 127.0.0.1
IP.2 = $LAN_IP
EOF

  openssl req -x509 -nodes -newkey rsa:2048 \
    -days "$CERT_DAYS" \
    -keyout "$key" \
    -out "$crt" \
    -config "$cnf" >/dev/null 2>&1
  chmod 600 "$key"
}

is_running() {
  [[ -f "$PID_FILE" ]] && kill -0 "$(cat "$PID_FILE")" >/dev/null 2>&1
}

nginx_cmd() {
  "$NGINX_BIN" -p "$NGINX_PREFIX/" -c "$NGINX_CONF" "$@"
}

test_conf() {
  render_conf
  generate_cert
  nginx_cmd -t
}

start_nginx() {
  render_conf
  generate_cert
  if is_running; then
    echo "nginx already running, pid=$(cat "$PID_FILE")"
    print_urls
    return
  fi
  nginx_cmd
  echo "nginx started"
  print_urls
}

stop_nginx() {
  if ! is_running; then
    echo "nginx is not running"
    return
  fi
  nginx_cmd -s stop
  echo "nginx stopped"
}

reload_nginx() {
  test_conf
  if is_running; then
    nginx_cmd -s reload
    echo "nginx reloaded"
  else
    echo "nginx is not running, starting..."
    start_nginx
  fi
}

restart_nginx() {
  if is_running; then
    nginx_cmd -s stop
    sleep 1
  fi
  start_nginx
}

status_nginx() {
  if is_running; then
    echo "nginx running, pid=$(cat "$PID_FILE")"
  else
    echo "nginx stopped"
  fi
}

print_urls() {
  cat <<EOF

LAN access:
  https://$LAN_IP:$HTTPS_PORT/
  wss://$LAN_IP:$HTTPS_PORT/im/       -> im-gateway -> im-connect
  wss://$LAN_IP:$HTTPS_PORT/live/     -> im-gateway -> im-live
  wss://$LAN_IP:$HTTPS_PORT/livekit

Local access:
  https://localhost:$HTTPS_PORT/

For im-live LiveKit token:
  LIVEKIT_SERVER_URL=wss://$LAN_IP:$HTTPS_PORT/livekit

WebRTC media still needs UDP access to LiveKit:
  UDP 3478, UDP 50000, TCP 7881
EOF
}

menu() {
  cat <<EOF
Lucky Cloud Nginx
1) start
2) restart
3) stop
4) reload
5) status
6) test config
7) regenerate cert
8) show url
0) exit
EOF
  read -r -p "请选择: " choice
  case "$choice" in
    1) start_nginx ;;
    2) restart_nginx ;;
    3) stop_nginx ;;
    4) reload_nginx ;;
    5) status_nginx ;;
    6) test_conf ;;
    7) FORCE_CERT=true generate_cert; echo "cert regenerated: $CERT_DIR/lucky-cloud.crt" ;;
    8) print_urls ;;
    0) exit 0 ;;
    *) echo "invalid choice"; exit 1 ;;
  esac
}

main() {
  require_ssl_nginx

  case "${1:-}" in
    start) start_nginx ;;
    stop) stop_nginx ;;
    restart) restart_nginx ;;
    reload) reload_nginx ;;
    status) status_nginx ;;
    test) test_conf ;;
    cert) FORCE_CERT=true generate_cert; echo "cert regenerated: $CERT_DIR/lucky-cloud.crt" ;;
    url) print_urls ;;
    -h|--help|help) usage ;;
    "") menu ;;
    *) usage; exit 1 ;;
  esac
}

main "$@"
