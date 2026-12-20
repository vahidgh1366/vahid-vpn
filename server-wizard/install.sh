#!/bin/sh
# Vahid VPN Bridge Private — server Install Wizard
# Installs the panel service only. It deliberately does NOT create an admin
# username/password: on first opening of /install the owner chooses them himself.
set -eu
DOMAIN="${1:-panel.vahidgheiby.cv}"
DEST="/opt/vahid-vpn-panel"
SRC="$(CDPATH= cd -- "$(dirname -- "$0")" && pwd)"

echo "== Vahid VPN Bridge Private — Install Wizard =="
echo "Domain: $DOMAIN"
echo "Note: no admin username/password is created here."
echo "      After install, open https://$DOMAIN/install and choose them yourself."
printf "Continue? [y/N] "
read ans
case "$ans" in y|Y|yes|YES) ;; *) echo "Cancelled."; exit 1;; esac

command -v python3 >/dev/null || { echo "python3 is required"; exit 1; }
id www-data >/dev/null 2>&1 || { echo "www-data user is required"; exit 1; }

mkdir -p "$DEST"
# Keep an existing database; only the program files are refreshed.
cp "$SRC/app.py" "$DEST/app.py"
cp "$SRC/README-fa.md" "$DEST/README-fa.md" 2>/dev/null || true
chown -R www-data:www-data "$DEST"
chmod 750 "$DEST"

if command -v systemctl >/dev/null; then
  cp "$SRC/vahid-vpn-panel.service" /etc/systemd/system/vahid-vpn-panel.service
  systemctl daemon-reload
  systemctl enable --now vahid-vpn-panel
  systemctl --no-pager --lines=5 status vahid-vpn-panel || true
else
  echo "systemd not found; run manually: PANEL_DB=$DEST/panel.db python3 $DEST/app.py"
fi

echo
echo "Installed. Next steps:"
echo "1) Point nginx for $DOMAIN to 127.0.0.1:8791 (see nginx-panel.conf.example) with HTTPS."
echo "2) Read the one-time install code from the server file: $DEST/install-token.txt"
echo "   (only if this is a first install with no admin yet)"
echo "3) Open https://$DOMAIN/install"
echo "4) Enter the code and choose YOUR OWN admin username and password."
echo "   The code is deleted automatically after a successful install."
