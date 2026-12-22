# Contributing

Thanks for helping Vahid VPN Bridge. Persian and English are both welcome in
issues and pull requests.

## Ground rules

- **Never paste secrets.** No real config links (vless/vmess/trojan/ss/aether
  with credentials), subscription URLs, tokens, passwords, panel addresses,
  identity values or screenshots showing them. Redact first — replace hosts,
  UUIDs and tokens with `example.com` / `00000000-…`. Maintainers will edit or
  delete posts that leak credentials, for your own safety.
- **Honest features only.** Do not add UI for something the bundled cores do
  not actually do, and do not claim a bypass works without a controlled test
  (same network/operator, feature off vs on, upload measured). See the
  anti-DPI removal note in the README: unproven claims get removed.
- **Credit upstream.** PattNG (patterniha), Decoy222 (@parsa222), Bridge
  (m4hdisa), Arman VPN (armanlife) and every fetched core keep their credits
  and licenses. Do not strip attribution.
- **Keep update compatibility.** Do not rename the applicationId, desktop
  appId, or release asset names (`Vahid-VPN-Bridge-Private-…`); existing
  installs upgrade through those names.
- **Panel stays out.** The server/sales panel, installer and private configs
  are not part of this repository. Client-side panel API changes must keep the
  `panel.example.com` default and be documented in
  `docs/panel-integration.md`.

## Development

Android: see "Build from source" in README.md (`cd android`, fetch cores,
`gradle :app:testDebugUnitTest`, `:app:assembleRelease`).
Desktop: `cd desktop && npm ci && npm run typecheck && npm run selftest`.

Before opening a PR:

1. Run the relevant tests (Android unit tests and/or desktop
   `typecheck` + `selftest`) and say what you ran.
2. Test on a real device/network when the change touches connecting, cores,
   routing or defaults — and say which operator/network. Emulator-only is
   fine for UI, not for bypass claims.
3. Keep defaults exactly three Aether profiles unless the change is about
   them; deleted defaults must never reappear, edited same-name configs and
   manual/subscription configs must be preserved.
4. Small, focused commits with a clear message (English or Persian).

## Reporting bugs

Use the bug template. Include app version, platform (Android/TV/Windows/Linux),
operator/network type, connection mode (free/direct/chain) and what happened.
The in-app crash/bug report already redacts links/tokens/UUIDs/IPs/keys —
review its exact text before sending, or paste that redacted text into the
issue instead.
