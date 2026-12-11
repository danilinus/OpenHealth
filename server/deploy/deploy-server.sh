#!/bin/bash
# Собирает сервер и обновляет его на хосте: `bash server/deploy/deploy-server.sh <ssh-хост>`
# (или хост в переменной OH_DEPLOY_HOST — удобно держать в своём окружении, не в репозитории).
# Данные (/opt/openhealth/data) и токен не трогаются; нужен sudo на сервере.
set -euo pipefail
HOST="${1:-${OH_DEPLOY_HOST:-}}"
if [ -z "$HOST" ]; then
	echo "Укажите ssh-хост сервера: bash server/deploy/deploy-server.sh <ssh-хост> (или OH_DEPLOY_HOST)" >&2
	exit 1
fi
cd "$(dirname "$0")/../.."
./gradlew :server:installDist
STAGE="$(mktemp -d)"
mkdir -p "$STAGE/oh-deploy"
cp -r server/build/install/server "$STAGE/oh-deploy/server"
sed 's/\r$//' server/deploy/install.sh > "$STAGE/oh-deploy/install.sh"
tar -C "$STAGE" -cz oh-deploy | ssh "$HOST" 'rm -rf ~/oh-deploy && tar --warning=no-timestamp -xz -C ~ && sudo env OH_TRUST_LAN="'${OH_TRUST_LAN:-}'" bash ~/oh-deploy/install.sh'
