#!/usr/bin/env bash
set -euo pipefail

APP_HOME=${APP_HOME:-/opt/lucky-cloud/im-connect}
LOG_HOME=${LOG_HOME:-/var/log/lucky-cloud/im-connect}
CONF_HOME=${CONF_HOME:-/etc/lucky-cloud}
APP_USER=${APP_USER:-lucky}
APP_GROUP=${APP_GROUP:-lucky}
JAR_SOURCE=${JAR_SOURCE:-/tmp/im-connect-springboot-0.0.1-SNAPSHOT.jar}
ENV_SOURCE=${ENV_SOURCE:-/tmp/im-connect-dev.env}

useradd --system --home /opt/lucky-cloud --shell /usr/sbin/nologin "${APP_USER}" 2>/dev/null || true

mkdir -p "${APP_HOME}" "${LOG_HOME}" "${CONF_HOME}"
install -m 0644 "${JAR_SOURCE}" "${APP_HOME}/app.jar"
install -m 0600 "${ENV_SOURCE}" "${CONF_HOME}/im-connect.env"

cat > /etc/sysctl.d/99-im-connect-capacity.conf <<'SYSCTL'
fs.nr_open = 2000000
net.core.somaxconn = 65535
net.ipv4.ip_local_port_range = 1024 65535
net.ipv4.tcp_max_syn_backlog = 65535
net.ipv4.tcp_fin_timeout = 15
net.ipv4.tcp_tw_reuse = 1
net.ipv4.tcp_keepalive_time = 600
net.ipv4.tcp_keepalive_intvl = 30
net.ipv4.tcp_keepalive_probes = 5
net.ipv4.tcp_max_tw_buckets = 2000000
SYSCTL
sysctl --system >/tmp/im-connect-sysctl.log 2>&1 || {
  cat /tmp/im-connect-sysctl.log
  exit 1
}

cat > /etc/security/limits.d/99-im-connect.conf <<'LIMITS'
lucky soft nofile 1000000
lucky hard nofile 1000000
root soft nofile 1000000
root hard nofile 1000000
LIMITS

cat > /etc/systemd/system/im-connect.service <<'SERVICE'
[Unit]
Description=Lucky Cloud IM Connect
After=network-online.target
Wants=network-online.target

[Service]
Type=simple
User=lucky
Group=lucky
WorkingDirectory=/opt/lucky-cloud/im-connect
EnvironmentFile=/etc/lucky-cloud/im-connect.env
ExecStart=/bin/sh -c 'exec /usr/bin/java $JAVA_OPTS -jar /opt/lucky-cloud/im-connect/app.jar'
Restart=always
RestartSec=5
SuccessExitStatus=143
LimitNOFILE=1000000
LimitNPROC=65535
TasksMax=infinity
TimeoutStopSec=30
StandardOutput=append:/var/log/lucky-cloud/im-connect/stdout.log
StandardError=append:/var/log/lucky-cloud/im-connect/stderr.log

[Install]
WantedBy=multi-user.target
SERVICE

chown -R "${APP_USER}:${APP_GROUP}" /opt/lucky-cloud /var/log/lucky-cloud
systemctl daemon-reload
systemctl enable im-connect >/dev/null
systemctl restart im-connect
