// Anti-DPI TLS fragmentation: resolving a config's mode and applying it to the
// outbound whichever core runs it. Pure functions, shared by main and the window.
import { DEFAULT_ANTI_DPI_MANUAL, type AntiDpiManual, type AntiDpiMode, type ServerProfile, type Settings } from './types'

export const ANTI_DPI_MODES: AntiDpiMode[] = ['off', 'record', 'tcp', 'xray']

export function isAntiDpiMode(v: unknown): v is AntiDpiMode {
  return v === 'off' || v === 'record' || v === 'tcp' || v === 'xray'
}

const RANGE = /^(\d{1,5})(?:-(\d{1,5}))?$/

function validRange(v: string, min: number, max: number): boolean {
  const m = RANGE.exec(v.trim())
  if (!m) return false
  const a = Number(m[1])
  const b = m[2] === undefined ? a : Number(m[2])
  return a >= min && b <= max && a <= b
}

/** Manual Xray fragment settings, checked; throws with a plain reason when they can't be used. */
export function checkAntiDpiManual(m: Partial<AntiDpiManual> | undefined): AntiDpiManual {
  const out: AntiDpiManual = {
    packets: String(m?.packets ?? DEFAULT_ANTI_DPI_MANUAL.packets).trim().toLowerCase(),
    length: String(m?.length ?? DEFAULT_ANTI_DPI_MANUAL.length).trim(),
    delay: String(m?.delay ?? DEFAULT_ANTI_DPI_MANUAL.delay).trim()
  }
  if (out.packets !== 'tlshello' && !validRange(out.packets, 1, 100)) throw new Error('Anti-DPI packets: use "tlshello" or a range like "1-3"')
  if (!validRange(out.length, 1, 2000)) throw new Error('Anti-DPI length: a number or range in bytes, like "100-200"')
  if (!validRange(out.delay, 0, 1000)) throw new Error('Anti-DPI delay: a number or range in ms, like "10-20"')
  return out
}

export interface ResolvedAntiDpi {
  mode: AntiDpiMode
  manual: AntiDpiManual
  /** The mode came from this config itself, not the global default. */
  explicit: boolean
}

/** A config's anti-DPI mode: its own when set, else the global default ('off' unless changed). */
export function resolveAntiDpi(server: Pick<ServerProfile, 'antiDpi' | 'antiDpiManual'>, settings?: Pick<Settings, 'antiDpiDefault' | 'antiDpiManual'>): ResolvedAntiDpi {
  const explicit = isAntiDpiMode(server.antiDpi)
  const mode = explicit ? server.antiDpi! : isAntiDpiMode(settings?.antiDpiDefault) ? settings!.antiDpiDefault : 'off'
  let manual = DEFAULT_ANTI_DPI_MANUAL
  try {
    manual = checkAntiDpiManual(server.antiDpiManual ?? settings?.antiDpiManual)
  } catch {
    manual = DEFAULT_ANTI_DPI_MANUAL
  }
  return { mode, manual, explicit }
}

/** Whether fragmentation can apply at all: the config must speak TLS (or REALITY) over TCP. */
export function antiDpiApplicable(server: ServerProfile): boolean {
  if (server.wireguard || server.protocol === 'wireguard' || server.protocol === 'hysteria2' || server.protocol === 'tuic') return false
  const tls = (server.outbound as { tls?: { enabled?: boolean } }).tls
  if (tls?.enabled) return true
  const security = (server.xray as { streamSettings?: { security?: string } } | undefined)?.streamSettings?.security
  return security === 'tls' || security === 'reality'
}

type Json = Record<string, any>

/**
 * Applies record/tcp fragmentation to a sing-box outbound (tls.record_fragment /
 * tls.fragment). Explicit 'off' removes both; an inherited 'off' leaves the config
 * exactly as imported, so a link that asked for fragmentation itself keeps it.
 */
export function applySingBoxAntiDpi<T extends Json>(outbound: T, r: ResolvedAntiDpi): T {
  const tls = outbound.tls as Json | undefined
  if (!tls?.enabled) return outbound
  if (r.mode === 'off' && !r.explicit) return outbound
  const out = structuredClone(outbound) as Json
  const t = out.tls as Json
  delete t.fragment
  delete t.record_fragment
  if (r.mode === 'record') t.record_fragment = true
  else if (r.mode === 'tcp') t.fragment = true
  return out as T
}

/** The finalmask fragment entry for a mode: record cuts the hello, tcp cuts the first packets, xray uses the manual values. */
export function xrayFragment(r: ResolvedAntiDpi): Json | undefined {
  if (r.mode === 'off') return undefined
  if (r.mode === 'record') return { type: 'fragment', settings: { packets: 'tlshello', length: '100-200', delay: '10-20' } }
  if (r.mode === 'tcp') return { type: 'fragment', settings: { packets: '1-3', length: '100-200', delay: '10-20' } }
  return { type: 'fragment', settings: { packets: r.manual.packets, length: r.manual.length, delay: r.manual.delay } }
}

/**
 * Applies fragmentation to an Xray outbound through streamSettings.finalmask,
 * keeping any other masks the link carried. Explicit 'off' removes the fragment
 * mask; an inherited 'off' leaves the outbound untouched.
 */
export function applyXrayAntiDpi<T extends Json>(outbound: T, r: ResolvedAntiDpi): T {
  if (r.mode === 'off' && !r.explicit) return outbound
  const security = outbound.streamSettings?.security
  if (security !== 'tls' && security !== 'reality') return outbound
  const out = structuredClone(outbound) as Json
  const stream = (out.streamSettings ??= {}) as Json
  const mask = (stream.finalmask ??= {}) as Json
  const tcp = (Array.isArray(mask.tcp) ? mask.tcp : []).filter((e: Json) => e?.type !== 'fragment')
  const fragment = xrayFragment(r)
  if (fragment) tcp.push(fragment)
  if (tcp.length) mask.tcp = tcp
  else delete mask.tcp
  if (!Object.keys(mask).length) delete stream.finalmask
  return out as T
}

/**
 * The server as the cores should run it under its anti-DPI mode: 'xray' mode moves
 * it to the Xray core (when Xray can run it), record/tcp fragment on whichever core
 * already runs it. The stored profile is never changed; this is a copy for one run.
 */
export function withAntiDpi(server: ServerProfile, settings?: Pick<Settings, 'antiDpiDefault' | 'antiDpiManual'>): ServerProfile {
  const r = resolveAntiDpi(server, settings)
  if (r.mode === 'off' && !r.explicit) return server
  if (!antiDpiApplicable(server)) return server
  if (r.mode === 'xray' && !server.xray) return server
  const out: ServerProfile = { ...server }
  if (r.mode === 'xray') out.engine = 'xray'
  if (out.engine === 'xray' && out.xray) out.xray = applyXrayAntiDpi(out.xray as Json, r)
  else out.outbound = applySingBoxAntiDpi(out.outbound as Json, r) as ServerProfile['outbound']
  return out
}

/** Whether a failed test/connect should roll the mode back: only a fragmenting mode can be the cause. */
export function shouldRollbackAntiDpi(mode: AntiDpiMode, ok: boolean): boolean {
  return !ok && mode !== 'off'
}
