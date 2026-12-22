// Account panel client (build-time/runtime VAHID_PANEL_BASE; open-source default https://panel.example.com). The panel server itself is not in this repository. Register / login there, and the
// panel hands back this user's own subscription, the Telegram channel to show and an
// announcement. No VPN config is hardcoded anywhere: the subscription comes from the panel,
// per account, after sign-in.
import type { AccountAnnouncement, AccountMe, RemoteConfig } from '../shared/types'
import { parseRemoteConfig, validChannelUrl } from './remoteconfig'

export const PANEL_BASE = process.env.VAHID_PANEL_BASE || 'https://panel.example.com'
export { FALLBACK_CHANNEL, validChannelUrl } from './remoteconfig'
export const BRIDGE_CHANNEL = 'https://t.me/Bridge_solution'
/** The subscription group the account's own subscription lives in. */
export const ACCOUNT_SUBSCRIPTION_NAME = 'اشتراک من'

/** The panel answered with an error status; another route to it wouldn't change that. */
export class AccountAnswer extends Error {
  constructor(
    message: string,
    readonly status: number
  ) {
    super(message)
  }
}

type Fetcher = (url: string, init?: RequestInit) => Promise<Response>

function announcementOf(value: unknown): AccountAnnouncement | null {
  if (!value || typeof value !== 'object') return null
  const a = value as Record<string, unknown>
  const id = typeof a.id === 'number' || typeof a.id === 'string' ? a.id : undefined
  const title = typeof a.title === 'string' ? a.title.trim() : ''
  const body = typeof a.body === 'string' ? a.body.trim() : ''
  if (id === undefined || (!title && !body)) return null
  return { id, title, body, updated_at: typeof a.updated_at === 'string' ? a.updated_at : undefined }
}

/** Reads GET /api/me's answer, tolerating missing optional fields. Throws on a shape we can't use. */
export function parseAccountMe(value: unknown): AccountMe {
  if (!value || typeof value !== 'object') throw new Error('The account server sent an answer Bridge could not read')
  const m = value as Record<string, unknown>
  const username = typeof m.username === 'string' ? m.username.trim() : ''
  if (!username) throw new Error('The account server sent an answer Bridge could not read')
  const sub = typeof m.subscription_url === 'string' ? m.subscription_url.trim() : ''
  let subscriptionUrl: string | null = null
  if (sub) {
    try {
      const u = new URL(sub)
      if (u.protocol === 'https:' || u.protocol === 'http:') subscriptionUrl = sub
    } catch {
      subscriptionUrl = null
    }
  }
  return {
    username,
    subscriptionUrl,
    channelUrl: validChannelUrl(m.channel_url),
    announcement: announcementOf(m.announcement),
    enabled: m.enabled !== false
  }
}

/** The panel's own error text when it sends one ({error}, {message} or {detail}), else a plain one. */
export function accountErrorMessage(status: number, body: unknown): string {
  if (body && typeof body === 'object') {
    const b = body as Record<string, unknown>
    for (const key of ['error', 'message', 'detail']) {
      const v = b[key]
      if (typeof v === 'string' && v.trim()) return v.trim()
      if (v && typeof v === 'object' && typeof (v as Record<string, unknown>).message === 'string') return String((v as Record<string, unknown>).message)
    }
  }
  if (status === 401) return 'Wrong username or password, or the session has expired'
  if (status === 403) return 'This account is disabled'
  if (status === 409) return 'That username is already taken'
  if (status === 429) return 'Too many tries; wait a little and try again'
  if (status >= 500) return 'The account server has a problem right now; try again later'
  return `The account server answered HTTP ${status}`
}

async function request(get: Fetcher, path: string, init: RequestInit): Promise<unknown> {
  const res = await get(PANEL_BASE + path, {
    ...init,
    headers: { 'Content-Type': 'application/json', Accept: 'application/json', ...(init.headers as Record<string, string> | undefined) },
    signal: AbortSignal.timeout(20000)
  })
  const text = await res.text().catch(() => '')
  let body: unknown
  try {
    body = text ? JSON.parse(text) : undefined
  } catch {
    body = undefined
  }
  if (!res.ok) throw new AccountAnswer(accountErrorMessage(res.status, body), res.status)
  return body
}

export interface AccountSession {
  token: string
  username: string
}

function sessionOf(body: unknown): AccountSession {
  const b = (body ?? {}) as Record<string, unknown>
  const token = typeof b.token === 'string' ? b.token : ''
  const username = typeof b.username === 'string' ? b.username.trim() : ''
  if (!token || !username) throw new Error('The account server sent an answer Bridge could not read')
  return { token, username }
}

export async function accountRegister(get: Fetcher, username: string, password: string): Promise<AccountSession> {
  return sessionOf(await request(get, '/api/register', { method: 'POST', body: JSON.stringify({ username, password }) }))
}

export async function accountLogin(get: Fetcher, username: string, password: string): Promise<AccountSession> {
  return sessionOf(await request(get, '/api/login', { method: 'POST', body: JSON.stringify({ username, password }) }))
}

/** The public remote config: channel + startup popup. No sign-in needed. */
export async function panelConfig(get: Fetcher): Promise<RemoteConfig> {
  return parseRemoteConfig(await request(get, '/api/config', { method: 'GET' }))
}

export async function accountMe(get: Fetcher, token: string): Promise<AccountMe> {
  return parseAccountMe(await request(get, '/api/me', { method: 'GET', headers: { Authorization: `Bearer ${token}` } }))
}

export interface ReportPayload {
  type: 'crash'
  platform: 'desktop'
  version: string
  os: string
  arch: string
  message: string
  report: string
  note?: string
}

/** Sends a crash/bug report the user previewed and explicitly chose to send. */
export async function sendReport(get: Fetcher, token: string | undefined, payload: ReportPayload): Promise<void> {
  await request(get, '/api/reports', {
    method: 'POST',
    headers: token ? { Authorization: `Bearer ${token}` } : undefined,
    body: JSON.stringify(payload)
  })
}

export async function accountLogout(get: Fetcher, token: string): Promise<void> {
  await request(get, '/api/logout', { method: 'POST', headers: { Authorization: `Bearer ${token}` }, body: '{}' })
}

/** What the user typed, checked before it leaves the PC. The panel has the final word. */
export function checkCredentials(username: string, password: string, registering: boolean): { username: string; password: string } {
  const u = username.trim()
  if (u.length < 3 || u.length > 32 || /\s/.test(u)) throw new Error('Username: 3 to 32 characters, no spaces')
  if (!password) throw new Error('Enter your password')
  if (registering && password.length < 8) throw new Error('Password: at least 8 characters')
  if (password.length > 128) throw new Error('Password is too long')
  return { username: u, password }
}
