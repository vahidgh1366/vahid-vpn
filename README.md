# Bridge VPN Vahid — Chain Proxy Xray

## وی‌پی‌ان وحید، پروکسی زنجیره‌ای ایکس‌ری

**English** · [فارسی](README.fa.md)

[![License: GPL-3.0-or-later](https://img.shields.io/badge/license-GPL--3.0--or--later-blue.svg)](LICENSE)
[![Release](https://img.shields.io/github/v/release/vahidgh1366/vahid-vpn?label=release)](https://github.com/vahidgh1366/vahid-vpn/releases/latest)
[![Build](https://img.shields.io/github/actions/workflow/status/vahidgh1366/vahid-vpn/build.yml?branch=main&label=build)](https://github.com/vahidgh1366/vahid-vpn/actions/workflows/build.yml)

![Vahid VPN Bridge](docs/vahid-vpn-icon-1024.png)

**Vahid VPN Bridge** is an open-source (GPL-3.0-or-later) anti-censorship client by
**Vahid Gheiby** — [vahidgheiby.ir](https://vahidgheiby.ir) — for **Android phone,
tablet and Android TV, Windows x64/x86 (64/32-bit) and Linux x86_64**. It puts free services and your
own configs in one app: **Firefox VPN (Mozilla), WARP/Aether, Psiphon, Tor, Opera,
VeePN and VPN Gate**, plus a full **V2Ray/Xray/sing-box** client for single links and
subscription groups. Its signature feature is **Proxy Chain**: a free service
connects first, your personal config connects through it, and the final exit IP is
your own server's. If the first hop fails, the app tries the others by itself.

- Telegram: [t.me/no_filterinternet](https://t.me/no_filterinternet) (VPN channel,
  «اینترنت برای همه یا هیچکس») · [t.me/fcsignal_crypto](https://t.me/fcsignal_crypto)
  (signals channel, «سیگنال و رمز ارز رایگان»)
- YouTube: [Crypto Masterclass](https://www.youtube.com/@Crypto.Masterclass)
- Downloads: [GitHub Releases](https://github.com/vahidgh1366/vahid-vpn/releases/latest)
  — Android universal / arm64-v8a (V8) / armeabi-v7a (V7) APKs, Windows x64
  and x86 (32-bit) installers, Linux x86_64 `.deb` (Ubuntu/Debian), `.rpm`
  (Fedora/RHEL), Arch `.pkg.tar.zst`, AppImage and portable `.tar.gz`, plus
  the Android guide, icon and `SHA256SUMS.txt` (13 files).
  Verify downloads against `SHA256SUMS.txt`; download APKs completely (an
  incomplete file shows "package appears to be invalid"). The Windows installer
  is unsigned, so SmartScreen may warn.

> **Open-source boundary.** The app source (Android + desktop) is public in this
> repository under GPL-3.0-or-later. The **server/sales panel, installer/wizard,
> download page, private configs, credentials and tokens are not** — see
> [What is not in this repository](#what-is-not-in-this-repository). Release
> binaries are built from this source with maintainer-only build-time values
> injected (panel address, one profile identity, signing key); the public
> defaults are inert placeholders (`panel.example.com`, no identity). See
> [docs/panel-integration.md](docs/panel-integration.md).

## Three connection modes

1. **Free service, direct** — Firefox VPN, WARP/Aether, VeePN, Psiphon, Opera,
   VPN Gate or Tor, with no config to find. When every personal config is down,
   free internet still works.
2. **Your config, direct** — VLESS / VMess / Trojan / Shadowsocks / Hysteria2 /
   TUIC / SOCKS / HTTP / WireGuard, from a single link, a file, QR, clipboard or
   a named subscription group. Fastest when it works.
3. **Proxy Chain (combined)** — the free service you picked first, then the chain
   default config; exit IP is your server:

```mermaid
flowchart LR
    A[Phone / PC] --> B[First hop: Firefox / WARP / VeePN / ...]
    B --> C[Your V2Ray/Xray config]
    C --> D[Internet with your server IP]
```

If the first hop does not connect, or connects but your config does not answer
through it, the app tries the other services one by one. "Connected" is shown
only after a real request has left through your config. Note: Mozilla only passes
ports 80/443/8080/8443, so a personal config on another port (e.g. 444) cannot go
through Firefox; the app puts Firefox last in the chain queue in that case.

## v0.13.0 — Aether/Chain fix, Shifter, new desktop & Android UI

Everything since v0.12.9 in one release. Full bilingual notes:
[docs/release-notes-0.13.0.md](docs/release-notes-0.13.0.md).

- **Aether / Proxy Chain fixed:** single Aether (Free WARP) connect and Chain
  mode (free service first, then your config; exit IP is your server's)
  re-checked and fixed; chain tick off = single connect. Same three default
  Aether profiles as 0.12.9; your configs/subscriptions are untouched.
- **Cores:** Xray-core **v26.12.22**; feature set aligned with
  **PattNG v2.4.7-P85**.
- **Shifter (honest limits):** new Shifter tab; Shifter is selectable like
  the other services and uses the main connect button. The free **Web Proxy**
  needs no account but is a **browser-tab proxy only** — not a system VPN and
  it does not carry other apps' traffic. The **Residential** card needs your
  own Shifter Residential account/credentials (paid plan); none are bundled
  and without them it does not connect — the app says so instead of faking it.
- **Desktop:** new UI mirroring mobile, animated world map/globe with origin
  country coloured separately, **Light/Dark/System theme**, **system tray**,
  **in-app update** from GitHub Releases, auto-start off by default, scroll
  and resize fixes, correct origin country, consistent icon, CPU optimisation,
  embedded Persian font (Yekan Bakh).
- **Android:** new UI with animated map, Light/Dark/System theme, speed test
  fixed, in-app Web Proxy (browser tab only), first-install popup with both
  channels, embedded Persian font.
- **Channels:** [@no_filterinternet](https://t.me/no_filterinternet) (VPN) and
  [@fcsignal_crypto](https://t.me/fcsignal_crypto) (signals).
- macOS/iOS: still no ready package (no darwin cores/Mac here, no IPA without
  Xcode + paid Apple Developer + NetworkExtension approval); the developer
  handoff package was updated to 0.13.0. See Honest gaps below.

## v0.12.9 — PattNG v2.4.7-P84 alignment (previous release)

PattNG features have been added, aligned with **PattNG v2.4.7-P84**
([patterniha/PattNG](https://github.com/patterniha/PattNG), credited below).
Full bilingual notes: [docs/release-notes-0.12.9.md](docs/release-notes-0.12.9.md).

### Exactly three default Aether profiles

Fresh installs seed only these three (editable/deletable; deleted ones never
return; same set and migration on Android and desktop):

1. **Aether (wifi)** — `162.159.198.2:443`, MASQUE, HTTP/3, scan=ironclad,
   ip=both, opener=stun.
2. **Ather/Mobile** — `[2606:4700:103::1]:443`, MASQUE, HTTP/3,
   masqueSni=www.chess.com, scan=balanced, obfuscation=automatic,
   exit-node=freedom, exit dialMode=default, Psiphon/Tor off, ip=both,
   MTU 1280, quick-reconnect on.
3. **Masque -> Psiphon king** (updated) — `162.159.199.2:4443`, MASQUE, HTTP/3,
   scan=balanced, ip=v4, fingerprint=go, dialMode=oob.0,
   masqueSni=www.chess.com, obfuscation=automatic, **no opener**.

On upgrade, untouched previous defaults (All/Hamrah, Aether (irancell),
Aether (irancell 2), older King forms) are replaced/removed in favour of these
three, with no duplicates. Manual and subscription configs, and same-name
configs you genuinely edited, are preserved. A default you already deleted
stays deleted.

**Identity note (open source):** the supplied Ather/Mobile profile also carries
an `identity` value. That value is credential-shaped, so it is **not published**
in this repository. In public builds the parameter is omitted
(`VAHID_MOBILE_IDENTITY` build-time injection, empty by default): the profile
still seeds, and Aether uses/creates its local identity (Android falls back to
the profile name for its identity folder), so it connects with a locally
created identity instead of the supplied one. No other default carries a
credential; these are public endpoint profiles, not subscriptions.

### PattNG features

- Full editors — dropdowns, not free text, for fixed choices: ECH on/off, Scan
  mode, Obfuscation (Automatic/Off/Light/Firewall/Balanced/GFW/Aggressive),
  Fingerprint (Chrome/Chrome 120/Firefox/Semi-Python/Go/Chrome-PQ), Opener
  (Automatic/STUN/QUIC v2/Off), exit-node, finalMask presets
  (default/tlshello-0-len/tlshello/udp-noise/merge), dialMode
  (default/oob.0/oob.0,0/ttl.10/Decoy222.auto.chatgpt.com), Psiphon
  (off/inside/around/only, exit country, handshake-through-Psiphon country,
  connection/tactics), Tor (off/inside/around/only), IP version
  (both/IPv4/IPv6/auto), targetStrategy, transport/security/network/ALPN/flow
  and protocol fields.
- Add-server menu, reordered by importance, no duplicates: Clipboard, QR, local
  file, link/subscription, Policy group, Proxy Chain (multi-member; exit IP is
  the last member), VMess, VLESS, Shadowsocks, SOCKS, HTTP, Trojan, WireGuard
  (incl. corporate `.conf` import and chaining), Hysteria2, MASQUE, AETHER
  (manual form + Get new WARP keys + scan/test endpoint), Custom
  outbound/config, free public configs.
- Advanced TLS links (`cs`/`cp`/`esr=1`/`fp=unsafe`) run through Xray; Aether
  import keeps fingerprint/opener/dialMode and unknown parameters round-trip,
  with aliases (`sni`/`masqueSni`, `ip`/`ipVersion`) understood.
- Policy groups (leastPing/fallback/selector/random/roundRobin), subscription
  auto-update, routing/DNS (direct/proxy domains, custom rules, remote/direct
  DNS, GeoIP/GeoSite update, `.srs` rule-sets), backup/export/import, WebDAV.
- Settings reorganised with the PattNG core/Xray, routing/DNS, geo, backup and
  subscription options; fixed-choice fields are Persian dropdowns and edits
  save and survive reopening.

### Fixes and other changes

- **King profile fixed:** PattNG's hidden defaults are now honoured (MASQUE SNI
  www.chess.com, Opener Automatic when the link carries no opener), and
  fingerprint/dialMode are preserved. The previously non-working King profile
  was confirmed working on the test phone.
- **Anti-DPI removed:** the anti-DPI section was removed and is no longer
  claimed; it was not proven to restore upload. Saving core settings forces it
  off. (Legacy `antiDpi` fields remain in storage/code only so old settings
  migrate safely to `off`; there is no anti-DPI UI or claim.)
- **Crash/bug reporting:** a crash only leaves a sanitized note on the device
  (links, tokens, UUIDs, IPs and keys redacted); nothing is sent until you
  review the exact text and tap Send.
- Firefox VPN login/signup fix (free saved ports instead of the taken
  dashboard/internal ports; login/create/retry always visible), duplicate
  Add-server entries removed, winged-V icon in app/notification/quick-settings,
  in-app update from GitHub Releases, panel-managed startup popup (second
  button «کانال وحید»), account sign-in with your own subscription, free
  services and Proxy Chain kept.
- Desktop parity: same three defaults with migration; Aether profile fields
  (obfuscation/exit-node/Psiphon-off/Tor/MTU/quick-reconnect) preserved in links
  and passed to the core where it supports them. The desktop Add-server menu
  now matches Android (QR image/camera, clipboard, file, Policy group, Proxy
  Chain, VMess, VLESS, Shadowsocks, SOCKS, HTTP, Trojan, WireGuard, corporate
  WireGuard `.conf`, Hysteria2, MASQUE, Aether manual, custom outbound,
  subscription/paste links), every manual type has a real editor, and PattNG
  settings (UI/VPN/Core/DNS/Log/Mux/Observatory/Advanced, routing, backup)
  are present; settings the bundled core cannot execute are labelled
  **Stored only**, never claimed active.
- **Windows 32-bit (x86) honest limits:** official ia32 cores (sing-box, Xray,
  Tor, MasterDnsVPN, Windows Packet Filter x86). Aether/Psiphon, the Fox core
  and the Google relay publish no official Windows ia32 core, so they are
  absent from the 32-bit build and the app says so; own configs, Policy
  groups and Proxy Chains work there. Use the 64-bit build for Free
  WARP/Psiphon/Firefox VPN/Google relay.
- Android TV: same APK, leanback banner, D-pad navigation with a visible focus
  ring starting on Connect. Persian/English UI, light/dark, speed test
  (ping/download/upload) on the dashboard.

### Honest gaps

- **Decoy222:** the `dialMode=Decoy222.auto.chatgpt.com` value is preserved and
  listed as a source, but the bundled official Xray/Aether cores do not
  include the Decoy222 engine, so it may be ignored; it is not claimed active.
- **Fingerprints:** Chrome and Chrome-PQ run as themselves in the bundled
  Aether core. Other values (including Go) are preserved verbatim in the profile
  and shown with a warning, but currently run as Chrome.
- exit-node supports freedom/direct and a chosen server; other exit-node forms
  are not faked. Some Aether modes depend on the operator/network and can only
  be proven on a real phone/line.
- **macOS:** no package in this release. There are no macOS (darwin) builds of
  the bundled cores here, no Mac to sign/notarize or verify on, and an Electron
  package carrying Linux cores would not run — so none was shipped. The
  electron-builder mac config (dmg/zip arm64+x64, hardened runtime,
  entitlements, icns, notarization placeholder) is in place and
  `npm run dist:mac` refuses to package until real darwin cores exist
  (`desktop/docs/MACOS.md`).
- **iPhone/iOS:** no IPA/TestFlight in this release. It needs a Mac with Xcode,
  a paid Apple Developer account with NetworkExtension entitlement approval,
  and an iOS arm64 core (libbox XCFramework); Xray/Aether subprocesses cannot
  run on iOS. A signing-ready scaffold (XcodeGen `project.yml`, Info.plists,
  entitlements, privacy manifests, 1024 icon, App Store checklist) was
  prepared so this needs no rewrite once those exist; it has not been
  compiled (Linux, no Xcode/SDK).

## Screenshots

| Dashboard | Servers | Firefox VPN |
|---|---|---|
| ![Dashboard](android/docs/home-fa.png) | ![Servers](android/docs/servers-fa.png) | ![Firefox VPN](android/docs/firefox-fa.png) |

| Proxy Chain | Free ways | Desktop |
|---|---|---|
| ![Proxy Chain](android/docs/app-chain-fa.jpg) | ![Free ways](android/docs/app-free-ways-fa.jpg) | ![Desktop dashboard](desktop/docs/dashboard-fa.png) |

<sub>Accounts, servers and addresses in screenshots are sample data.</sub>

## Build from source

Repository layout:

```
android/    Android app (Kotlin/Compose, sing-box libbox + Xray/Aether cores)
desktop/    Windows/Linux app (Electron + React/TypeScript)
docs/       release notes, panel-integration contract, upstream READMEs
.github/    CI, release and history-purge workflows, issue templates, FUNDING
```

Runtime cores (sing-box, Xray, Aether/Psiphon, Firefox core, Tor, free-ways
helpers, geo rule-sets) are **not committed as binaries**; the fetch scripts
download/build them from their upstream releases and verify hashes where
upstream publishes them. The commercial Yekan Bakh font is likewise not
committed (desktop falls back to system fonts; Android uses bundled
Vazirmatn/Geist under OFL — see `android/licenses/`).

### Android

Requirements: JDK 17, Android SDK (compileSdk 36), Gradle 9.7.0, Go 1.26.10
(for libbox and the free-ways helpers), Android NDK r28 for libbox.

```bash
cd android
# 1) sing-box libbox.aar -> app/libs/  (CI job "libbox" in .github/workflows/build.yml
#    shows the exact gomobile command; or reuse a libbox.aar you built)
# 2) cores + rule-sets (hash-checked):
bash .github/get-xray.sh
bash .github/get-aether.sh
bash .github/get-fox.sh
bash .github/get-free.sh   # builds native/free + native/hello, fetches Tor
mkdir -p app/src/main/assets/rules
for n in geoip-ir.srs geosite-ir.srs; do
  curl -fsSL -o "app/src/main/assets/rules/$n" \
    "https://raw.githubusercontent.com/Chocolate4U/Iran-sing-box-rules/rule-set/$n"
done
# 3) test + build (unsigned release unless BRIDGE_KEYSTORE is set):
gradle --no-daemon :app:testDebugUnitTest
gradle --no-daemon :app:assembleRelease   # universal + arm64-v8a + armeabi-v7a + x86_64
```

Optional build-time values (never commit real ones):
`VAHID_PANEL_BASE` (default `https://panel.example.com`),
`VAHID_MOBILE_IDENTITY` (default empty), `BRIDGE_KEYSTORE` +
`BRIDGE_KEYSTORE_PASSWORD` (release signing; without them the APK is unsigned
and will not install over the signed release).

### Desktop (Windows/Linux)

Requirements: Node.js 22+, Go (for native helpers/cores fetch).

```bash
cd desktop
npm ci
npm run typecheck
npm run selftest          # unit/self tests, no network account needed
npm run fetch-cores       # downloads/builds cores into resources-win/ + resources-linux/
npm run build             # electron-vite build
npm run dist:linux        # .deb + AppImage + .rpm (x64)
npm run dist:win          # NSIS installer (x64; builds on Linux without wine)
```

Optional build-time values: `VAHID_PANEL_BASE`, `VAHID_MOBILE_IDENTITY`
(same defaults as Android; injected via `electron.vite.config.ts` define).

> **Naming note:** artifact names and IDs still say `Private`
> (`Vahid-VPN-Bridge-Private-…`, `io.github.m4hdisa.bridge.chain.private`,
> `ir.vahidgheiby.vahid-vpn-bridge-private`). That is legacy naming kept so
> updates install over existing installs and the in-app updater keeps working;
> the app source itself is open. Do not rename them in a fork you expect to
> upgrade existing users.

## What is not in this repository

- The **server management / sales panel** (accounts, subscriptions delivery,
  Sanaei/3x-ui integration server-side, report inbox, popup/announcement
  management), its installer/server wizard and the download page.
- Any real panel address, credential, token, subscription URL or private
  config. The client code talks to `panel.example.com` by default; see
  [docs/panel-integration.md](docs/panel-integration.md) for the client-side
  API contract a self-hoster would implement.
- Signing keys/keystores, the commercial Yekan Bakh font, and prebuilt core
  binaries (fetched at build time instead).

**Server management panel for selling VPN:** the panel is available separately
at low cost, with customization for your brand and extra features on request.
Contact: [vahidgheiby.ir](https://vahidgheiby.ir/) or Telegram
[@Fcsignal_airdrop](https://t.me/Fcsignal_airdrop). The app itself, including
account sign-in against your own panel, is fully open source above.

## Credits

- **PattNG** — [patterniha/PattNG](https://github.com/patterniha/PattNG) by
  patterniha (GPL-3.0); feature set and link formats aligned with
  **PattNG v2.4.7-P85** (0.13.0; previously v2.4.7-P84). PattNG is a fork of
  [v2rayNG](https://github.com/2dust/v2rayNG) by 2dust (GPL-3.0).
- **Decoy222** — SNI-spoofing dialMode listed as a source (value
  preserved; engine not bundled, see Honest gaps).
- **Bridge** — [m4hdisa/Bridge-Android](https://github.com/m4hdisa/Bridge-Android)
  and [m4hdisa/Bridge-app](https://github.com/m4hdisa/Bridge-app) (GPL-3.0),
  the base this app is built on. Upstream READMEs are kept in
  [docs/upstream/](docs/upstream/).
- The unofficial Firefox VPN core is used unmodified. This app is not
  made or endorsed by Mozilla; Firefox is a Mozilla Foundation trademark.
- Cores and data fetched at build time keep their own licenses: sing-box,
  Xray-core, Aether + Psiphon tunnel core, Tor/lyrebird, Iran sing-box
  rule-sets, Geist/Vazirmatn fonts (OFL). See in-app Licenses and the fetch
  scripts for exact versions and sources.

## Donate

- **USDT (TRC20):** `TC2JW8Bff4adN1Zg94JczHQK4BsGiB5HG7`
- **USDT (BEP20):** `0xef063c9bc83f9d30d1196d58c005d214432cb5a5`

## Contributing / security

See [CONTRIBUTING.md](CONTRIBUTING.md), [SECURITY.md](SECURITY.md) and
[CODE_OF_CONDUCT.md](CODE_OF_CONDUCT.md). Never paste a real config link,
subscription URL, token or panel address into an issue, PR or screenshot —
redact first (the in-app crash report already does this for you).

## License

GPL-3.0-or-later — full text in [LICENSE](LICENSE). Based on Bridge-Android /
Bridge-app (GPL-3.0); PattNG-aligned features credited above.
