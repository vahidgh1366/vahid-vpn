# macOS build — config ready, no package built (honest state, 2026-12-22)

No .dmg/.zip exists and none was faked. The build machine is Linux with no
Mac, no Apple Developer ID certificate and no notarization credentials.

## What is configured
- `electron-builder.yml` `mac:` — dmg + zip, arm64 and x64 as separate
  artifacts (not universal: the bundled cores are per-arch binaries; a
  universal app would need universal/lipo-merged cores), category
  utilities, hardened runtime, `build/entitlements.mac.plist`
  (allow-jit, allow-unsigned-executable-memory, disable-library-validation,
  network client/server; not sandboxed — the app spawns cores),
  `build/icon.icns` (generated from the 1024 icon; regenerate on a Mac with
  `node scripts/make-icns.mjs`), `extraResources: resources-mac/`.
- Signing: no identity/certificate committed — electron-builder auto-discovers
  a "Developer ID Application" identity in the Mac keychain (or `CSC_LINK` /
  `CSC_KEY_PASSWORD` env). Notarization is `notarize: false` as an explicit
  placeholder: flip it to `true` on the Mac and provide `APPLE_ID`,
  `APPLE_APP_SPECIFIC_PASSWORD`, `APPLE_TEAM_ID` (or an App Store Connect API
  key). An un-notarized build will be blocked by Gatekeeper for other users.
- `npm run dist:mac` first runs `scripts/check-mac-cores.mjs`, which refuses
  to package while darwin cores are missing (today: all of them).

## Bundled cores on darwin — verified from this repo's scripts only
`scripts/fetch-cores.mjs` fetches/builds win, linux and win32 only; it has no
darwin target and no upstream darwin asset URL has been verified here, so no
URL is invented in this doc. Per core:
- sing-box, Xray, Tor (+lyrebird), Aether (+Psiphon), Fox (Arman core),
  MasterDnsVPN, mhrv-rs (Google relay): no darwin binary in this repo;
  whether each upstream publishes darwin arm64/x64 assets at the pinned
  version must be checked on the upstream release page before extending
  fetch-cores.mjs with a `mac` target (with checksums, like win/linux).
- bridge-free / bridge-hello (own Go helpers): source is here, but
  `native/free` has only `hide_linux.go`/`hide_windows.go` (no darwin file,
  so it does not compile for darwin as-is) and `native/hello` has only
  `main_linux.go`/`main_windows.go`. Needs a darwin port + test on a Mac.
- Per-App driver: Windows-only by design (already gated in src); on macOS
  Per-App would fall back to TUN rules like Linux.
- Runtime code: non-Windows branches in `src/main/system.ts` etc. were
  written for Linux; darwin takes those branches unverified. TUN mode on
  macOS needs root/a privileged helper (sing-box utun) — not implemented;
  system-proxy mode is the realistic first macOS mode. All needs a real Mac.

## Exact remaining steps for Vahid
1. A Mac (Apple Silicon covers arm64; x64 artifact can be built there too).
2. Paid Apple Developer Program account; create a "Developer ID Application"
   certificate in the Mac keychain; app-specific password / API key for
   notarization.
3. Verify + fetch darwin arm64/x64 cores (above), extend fetch-cores.mjs,
   port bridge-free/bridge-hello to darwin, fill `resources-mac/`
   (per-arch: build arm64 and x64 separately or make resources-mac arch-aware
   before packaging both).
4. `npm ci && npm run dist:mac`, flip `notarize: true`, staple, then test the
   .dmg on a clean Mac (Gatekeeper, connect in system-proxy mode, TUN
   decision) before calling it a release.
