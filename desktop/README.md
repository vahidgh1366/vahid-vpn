# Vahid VPN Bridge — Desktop (Windows/Linux)

Electron + React/TypeScript app. See the repository root
[README.md](../README.md) / [README.fa.md](../README.fa.md) for features,
downloads, the three default Aether profiles, credits and build instructions.

Quick build (cores are fetched, not committed):

```bash
npm ci
npm run typecheck && npm run selftest
npm run fetch-cores
npm run dist:linux   # or dist:win
```

Upstream Bridge-app READMEs (EN/FA/RU/ZH): `../docs/upstream/`.
License: GPL-3.0-or-later (`../LICENSE`, copy in this folder).

## 0.12.9 desktop parity with Android (PattNG v2.4.7-P84)

The desktop **Add servers** menu now matches the mobile order: QR (import a QR
image file, or scan with the camera), clipboard, file import, Policy group,
Proxy Chain, VMess, VLESS, Shadowsocks, SOCKS, HTTP, Trojan, WireGuard,
Corporate WireGuard (.conf), Hysteria2, MASQUE, Aether manual, custom outbound,
then subscription link and paste links. Every manual type has a real editor
(enumerated values are dropdowns, never free text) and saves a working profile;
existing configs can be edited from their row menu. Policy groups run as
sing-box urltest/selector, Proxy Chains detour member by member, MASQUE and
header-carrying HTTP run on Xray, and custom outbounds accept an Xray outbound,
a sing-box outbound, or a full config (first usable proxy outbound).

Settings gained the PattNG sections (UI / VPN / Core / DNS / Log / Mux /
Observatory / Advanced), routing direct/proxy/custom rules, local-proxy
credentials, a main-menu card and backup/restore by clipboard or file.
Settings the bundled desktop core cannot execute are labelled **Stored only** —
kept in the profile, never claimed as active. The same honesty applies to
Aether exit-node/Tor/fingerprint/dialMode fields: preserved, executed only
where the bundled core supports them. Decoy222 is listed among the sources;
no Decoy222 engine is claimed.

Packages: Windows x64 and x86 installers
(`Vahid-VPN-Bridge-Private-Setup-0.12.9-windows-x64.exe` /
`...-windows-x86.exe`), Linux x86_64 `.deb`, `.rpm`, Arch `.pkg.tar.zst`,
AppImage and portable `.tar.gz`. The 32-bit Windows build uses official ia32
cores (sing-box, Xray, Tor, MasterDnsVPN, Windows Packet Filter x86, Go
helpers built for 386). Aether/Psiphon, the Fox core and the Google relay
publish no official Windows ia32 core, so they are absent from the 32-bit
build and the app says so; own configs, Policy groups and Proxy Chains work.
Build the 32-bit resources with `node scripts/fetch-cores.mjs win32`, then
`npm run dist:win32`.

## macOS / iOS (honest gaps)

No macOS package and no iOS IPA/TestFlight build exist. The Electron mac
build is configured (`electron-builder.yml` `mac:` dmg+zip arm64/x64,
hardened runtime, `build/entitlements.mac.plist`, `build/icon.icns`,
notarization placeholder) but `npm run dist:mac` refuses to package until
real darwin cores exist in `resources-mac/` — see `docs/MACOS.md`. Signing/
notarization needs a Mac + paid Apple Developer account (Developer ID).
iOS needs a Mac with Xcode, NetworkExtension entitlement approval and a
libbox XCFramework; the signing-ready scaffold lives outside this folder.
