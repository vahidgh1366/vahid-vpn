# Panel integration (client contract)

The app source is open; the **server/sales panel is not in this repository**.
This document is the client-side contract so a self-hoster can implement a
compatible panel, and so contributors know exactly what is (and is not)
hardcoded.

## Defaults in public builds

| Value | Public default | Injection |
|---|---|---|
| Panel base URL | `https://panel.example.com` | build-time `VAHID_PANEL_BASE` |
| Ather/Mobile `identity` | omitted (empty) | build-time `VAHID_MOBILE_IDENTITY` |
| Release signing | unsigned | `BRIDGE_KEYSTORE` + `BRIDGE_KEYSTORE_PASSWORD` (Android) |

- Android: `android/app/build.gradle.kts` turns the env vars into
  `BuildConfig.PANEL_BASE` / `BuildConfig.MOBILE_IDENTITY`.
- Desktop: `desktop/electron.vite.config.ts` defines them into the main
  process bundle at build time.
- Never commit a real panel address, identity, token or subscription URL.
  Maintainer release builds inject them from outside the repository.

## Runtime behaviour with the placeholder panel

With `panel.example.com` the app is fully usable without an account: free
services, your own configs/subscriptions, Proxy Chain, PattNG editors and
speed test all work. Account sign-in/register, the panel-managed startup
popup and sending a crash/bug report will simply fail to reach a panel
(the popup falls back to the bundled Bridge + Vahid channel invite, once;
a crash note stays on the device until you choose to send it). Nothing is
sent anywhere automatically.

With no identity injected, the Ather/Mobile default still seeds; Aether
uses/creates its local identity (Android: identity folder falls back to the
profile name), so the profile connects with a locally created identity.

## API the client calls

Base URL = `VAHID_PANEL_BASE`. JSON in/out. Session token is returned by
register/login and sent as `Authorization: Bearer <token>`; on Android it is
stored Keystore-encrypted, and it is never sent anywhere except the panel.

| Endpoint | Auth | Purpose |
|---|---|---|
| `POST /api/register` `{username, password}` | — | Create account, returns session |
| `POST /api/login` `{username, password}` | — | Sign in, returns session |
| `GET /api/me` | Bearer | `{username, subscription_url, channel_url, announcement:{title,body,updated_at}, enabled}` — the account's own subscription is synced into the fixed «اشتراک من» group; no URL removes it |
| `POST /api/logout` | Bearer | Forget the session server-side (best effort) |
| `GET /api/config` | — | Public remote config: channel link + startup popup/announcement (parsed defensively, cached for offline; only https/tg links without credentials may open) |
| `POST /api/reports` | Bearer if signed in | One sanitized crash/bug report the user explicitly reviewed and sent |

Error answers carry `{error}` / `{message}` / `{detail}` text, shown to the
user; `401`/`403` on `/api/me` ends the session locally. Exact parsing lives
in `android/.../Account.kt`, `android/.../Report.kt`,
`android/.../RemotePopup.kt`, `desktop/src/main/account.ts`,
`desktop/src/main/report.ts` and `desktop/src/main/remoteconfig.ts` — those
files are the normative contract.

## Getting the panel

The maintained panel (accounts, subscription delivery, Sanaei/3x-ui
server-side integration, report inbox, popup/announcement management) is
available separately at low cost with brand customization:
[vahidgheiby.ir](https://vahidgheiby.ir/) or Telegram
[@Fcsignal_airdrop](https://t.me/Fcsignal_airdrop).
