#!/bin/bash
# Let sing-box create the TUN adapter without running the whole app as root (Full VPN / Per-App).
# System Proxy and Proxy only need no privileges at all.
for d in /opt/"Vahid VPN Bridge Private" /usr/lib/vahid-vpn-bridge-private /opt/vahid-vpn-bridge-private; do
  if [ -x "$d/resources/core/sing-box" ]; then
    setcap cap_net_admin,cap_net_bind_service,cap_net_raw+ep "$d/resources/core/sing-box" 2>/dev/null || true
  fi
done
# Electron sandbox helper
for d in /opt/"Vahid VPN Bridge Private" /usr/lib/vahid-vpn-bridge-private /opt/vahid-vpn-bridge-private; do
  if [ -e "$d/chrome-sandbox" ]; then chown root:root "$d/chrome-sandbox" 2>/dev/null || true; chmod 4755 "$d/chrome-sandbox" 2>/dev/null || true; fi
done