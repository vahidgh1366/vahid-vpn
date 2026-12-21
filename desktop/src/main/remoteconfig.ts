// Remote startup popup: the panel's public GET /api/config (same panel base as the account;
// the panel address itself is never put in GitHub or docs). Parsed defensively, cached last
// good by the caller, shown per frequency/targeting, buttons only to https/tg links.
import type { RemoteAnnouncement, RemoteConfig } from '../shared/types'
import { compareVersions } from '../shared/version'
/** Vahid's channel until the panel says otherwise (bundled offline fallback). */
export const FALLBACK_CHANNEL = 'https://t.me/fcsignal_crypto'

/** Only a plain https link may replace the channel; anything else keeps the fallback. */
export function validChannelUrl(value: unknown): string {
  if (typeof value !== 'string') return FALLBACK_CHANNEL
  try {
    const u = new URL(value.trim())
    if (u.protocol !== 'https:' || u.username || u.password) return FALLBACK_CHANNEL
    return u.toString()
  } catch {
    return FALLBACK_CHANNEL
  }
}

/** Only https or tg links, without credentials, may be opened from a popup. */
export function sanitizePopupUrl(value: unknown): string | undefined {
  if (typeof value !== 'string') return undefined
  try {
    const u = new URL(value.trim())
    if (u.username || u.password) return undefined
    if (u.protocol === 'https:') return u.toString()
    if (u.protocol === 'tg:') return u.toString()
    return undefined
  } catch {
    return undefined
  }
}

const text = (v: unknown, max: number) => (typeof v === 'string' ? v.trim().slice(0, max) : '')
const optText = (v: unknown, max: number) => text(v, max) || undefined

function announcementOf(value: unknown): RemoteAnnouncement | null {
  if (!value || typeof value !== 'object') return null
  const a = value as Record<string, unknown>
  const id = typeof a.id === 'number' || typeof a.id === 'string' ? a.id : undefined
  const title = text(a.title, 160)
  const body = text(a.body, 2000)
  if (id === undefined || (!title && !body)) return null
  const frequency = a.frequency === 'every_launch' || a.frequency === 'daily' ? a.frequency : 'once'
  const imageUrl = sanitizePopupUrl(a.image_url)
  return {
    id,
    version: optText(a.version, 40),
    enabled: a.enabled !== false,
    title,
    body,
    imageUrl: imageUrl?.startsWith('https:') ? imageUrl : undefined,
    primaryText: optText(a.primary_text, 60),
    primaryUrl: sanitizePopupUrl(a.primary_url),
    secondaryText: optText(a.secondary_text, 60),
    secondaryUrl: sanitizePopupUrl(a.secondary_url),
    frequency,
    targetPlatforms: Array.isArray(a.target_platforms) ? a.target_platforms.filter((p): p is string => typeof p === 'string').map((p) => p.trim().toLowerCase()).slice(0, 12) : [],
    minVersion: optText(a.min_version, 40),
    maxVersion: optText(a.max_version, 40),
    startsAt: optText(a.starts_at, 40),
    endsAt: optText(a.ends_at, 40),
    updatedAt: optText(a.updated_at, 40)
  }
}

/** Reads GET /api/config's answer. A missing/broken channel keeps the bundled fallback. */
export function parseRemoteConfig(value: unknown): RemoteConfig {
  const m = value && typeof value === 'object' ? (value as Record<string, unknown>) : {}
  return {
    channelUrl: validChannelUrl(m.channel_url) || FALLBACK_CHANNEL,
    announcement: announcementOf(m.announcement)
  }
}

/** What was remembered about a popup: when it was shown and when it was dismissed. */
export interface AnnouncementSeen {
  shownAt?: number
  dismissedAt?: number
}

/** The identity a dismissal sticks to: a new id or a new version of the same id shows again. */
export function announcementKey(a: Pick<RemoteAnnouncement, 'id' | 'version'>): string {
  return `${a.id}@${a.version ?? ''}`
}

const PLATFORM_NAMES: Record<string, string[]> = {
  win32: ['windows', 'win32', 'win', 'desktop', 'all'],
  linux: ['linux', 'desktop', 'all'],
  darwin: ['macos', 'mac', 'darwin', 'desktop', 'all']
}

export interface PopupContext {
  platform: string
  appVersion: string
  now?: number
  seen?: AnnouncementSeen
  /** Dismissed in this launch already (every_launch still closes for now). */
  dismissedThisLaunch?: boolean
}

/** Whether the popup shows now: enabled, targeted at this platform/version, in its window, and due by frequency. */
export function shouldShowAnnouncement(a: RemoteAnnouncement | null | undefined, ctx: PopupContext): boolean {
  if (!a || !a.enabled || ctx.dismissedThisLaunch) return false
  const now = ctx.now ?? Date.now()
  if (a.targetPlatforms.length) {
    const mine = PLATFORM_NAMES[ctx.platform] ?? [ctx.platform, 'all']
    if (!a.targetPlatforms.some((p) => mine.includes(p))) return false
  }
  if (a.minVersion && compareVersions(ctx.appVersion, a.minVersion) < 0) return false
  if (a.maxVersion && compareVersions(ctx.appVersion, a.maxVersion) > 0) return false
  const starts = a.startsAt ? Date.parse(a.startsAt) : NaN
  if (!Number.isNaN(starts) && now < starts) return false
  const ends = a.endsAt ? Date.parse(a.endsAt) : NaN
  if (!Number.isNaN(ends) && now > ends) return false
  switch (a.frequency) {
    case 'every_launch':
      return true
    case 'daily': {
      const last = Math.max(ctx.seen?.shownAt ?? 0, ctx.seen?.dismissedAt ?? 0)
      return now - last >= 24 * 3600_000
    }
    case 'once':
    default:
      return !ctx.seen?.dismissedAt
  }
}
