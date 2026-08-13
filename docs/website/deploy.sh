#!/bin/bash
# 部署 Lucky 官网到 66.42.60.74（nginx: /var/www/lucky-cloud-site）。
# 用法：./deploy.sh   （先备份服务器旧站，再 rsync 覆盖）
set -euo pipefail
cd "$(dirname "$0")"

HOST="root@66.42.60.74"
KEY="$HOME/.ssh/lucky_dev_ed25519"
DEST="/var/www/lucky-cloud-site"

echo "== 备份旧站 =="
ssh -i "$KEY" -o IdentitiesOnly=yes "$HOST" \
  "[ -d $DEST ] && cp -a $DEST ${DEST}.bak.\$(date +%Y%m%d%H%M%S) || true"

echo "== 同步站点 =="
rsync -az --delete --exclude deploy.sh -e "ssh -i $KEY -o IdentitiesOnly=yes" ./ "$HOST:$DEST/"

echo "== 验证 =="
ssh -i "$KEY" -o IdentitiesOnly=yes "$HOST" \
  "nginx -t >/dev/null 2>&1 && systemctl reload nginx; curl -sk -o /dev/null -w 'https local: %{http_code}\n' https://127.0.0.1/"
echo "DEPLOY-DONE: http://66.42.60.74/"
