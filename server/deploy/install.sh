#!/bin/bash
# Установка сервера OpenHealth на Debian и производные (запуск от root: sudo bash install.sh).
# Рядом с этим файлом лежит папка server/ (результат `./gradlew :server:installDist`).
# Повторный запуск обновляет программу; данные (/opt/openhealth/data) и токен не трогаются.
set -euo pipefail

HERE="$(cd "$(dirname "$0")" && pwd)"
APP=/opt/openhealth
PORT="${OH_PORT:-8766}"
# Вход без токена из домашней сети: OH_TRUST_LAN=1 sudo -E bash install.sh (включить) / OH_TRUST_LAN=0 (выключить); без переменной остаётся как было.
UNIT=/etc/systemd/system/openhealth.service
TRUST_LAN="${OH_TRUST_LAN:-$(grep -o 'OH_TRUST_LAN=[01]' "$UNIT" 2>/dev/null | cut -d= -f2 || true)}"
TRUST_LAN="${TRUST_LAN:-0}"

APT="-o Acquire::ForceIPv4=true -o Acquire::http::Timeout=30 -o Acquire::Retries=3"
apt-get $APT update -qq
apt-get $APT install -y openjdk-21-jre-headless

id oh >/dev/null 2>&1 || useradd --system --home-dir "$APP" --shell /usr/sbin/nologin oh
mkdir -p "$APP/data"

rm -rf "$APP/app"
cp -r "$HERE/server" "$APP/app"
chmod +x "$APP/app/bin/server"

# токен: создаётся один раз, читается только владельцем и службой
if [ ! -s "$APP/token" ]; then
	head -c 48 /dev/urandom | base64 | tr -d '/+=\n' | head -c 40 > "$APP/token"
fi
chown -R oh:oh "$APP/data"
chown root:oh "$APP/token"
chmod 640 "$APP/token"

cat > /etc/systemd/system/openhealth.service <<EOF
[Unit]
Description=OpenHealth sync server
After=network-online.target
Wants=network-online.target

[Service]
User=oh
Group=oh
WorkingDirectory=$APP
Environment=OH_DATA=$APP/data
Environment=OH_PORT=$PORT
Environment=OH_TRUST_LAN=$TRUST_LAN
Environment=JAVA_OPTS=-Xmx256m
ExecStart=/bin/sh -c 'OH_TOKEN="\$(cat $APP/token)" exec $APP/app/bin/server'
Restart=always
RestartSec=3
NoNewPrivileges=true
ProtectSystem=strict
ReadWritePaths=$APP/data
PrivateTmp=true

[Install]
WantedBy=multi-user.target
EOF

systemctl daemon-reload
systemctl enable openhealth
systemctl restart openhealth
sleep 4
systemctl --no-pager --lines=5 status openhealth || true

echo
echo "Готово. Адрес в приложении: http://<адрес этого компьютера>:$PORT"
echo "Токен: $(cat "$APP/token")"
