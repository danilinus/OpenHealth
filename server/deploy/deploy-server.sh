#!/bin/bash
# Собирает сервер и обновляет его на хосте: `bash server/deploy/deploy-server.sh [ssh-хост]`.
# Данные (/opt/openhealth/data) и токен не трогаются; нужен sudo на сервере.
set -euo pipefail
HOST="${1:?Укажите ssh-хост сервера}"
cd "$(dirname "$0")/../.."
./gradlew :server:installDist
STAGE="$(mktemp -d)"
mkdir -p "$STAGE/oh-deploy"
cp -r server/build/install/server "$STAGE/oh-deploy/server"
sed 's/\r$//' server/deploy/install.sh > "$STAGE/oh-deploy/install.sh"
tar -C "$STAGE" -cz oh-deploy | ssh "$HOST" 'rm -rf ~/oh-deploy && tar --warning=no-timestamp -xz -C ~ && sudo env OH_TRUST_LAN="'${OH_TRUST_LAN:-}'" bash ~/oh-deploy/install.sh'
