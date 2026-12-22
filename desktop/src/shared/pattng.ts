// PattNG (v2.4.7-P84) settings sections, mirrored from Android: the same keys,
// grouped UI / VPN / Core / DNS / Log / Mux / Observatory / Advanced. Every key
// is stored in Settings.pattng; `wired` says honestly what the desktop cores do
// with it today — 'runtime' changes the running config, 'stored' is kept in the
// profile and labelled as such in the UI, never shown as executed.

export type PattngWiring = 'runtime' | 'stored'

export interface PattngSetting {
  key: string
  label: string
  section: 'UI' | 'VPN' | 'Core' | 'DNS' | 'Log' | 'Mux' | 'Observatory' | 'Advanced'
  kind: 'bool' | 'text' | 'number' | 'select' | 'multiline' | 'password'
  options?: string[]
  def: string
  wired: PattngWiring
  hint?: string
}

const s = (key: string, label: string, section: PattngSetting['section'], kind: PattngSetting['kind'], def: string, wired: PattngWiring, extra: Partial<PattngSetting> = {}): PattngSetting =>
  ({ key, label, section, kind, def, wired, ...(wired === 'stored' && !extra.hint ? { hint: 'No equivalent in the bundled desktop core yet; kept in your profile, not executed.' } : {}), ...extra })

export const PATTNG_SETTINGS: PattngSetting[] = [
  // UI
  s('uiSpeedTest', 'UI: speed test in list', 'UI', 'bool', 'true', 'stored', { hint: 'Desktop list already has Test latency; kept for profile parity.' }),
  s('uiDeleteConfirm', 'UI: confirm before delete', 'UI', 'bool', 'true', 'runtime'),
  s('uiTwoColumn', 'UI: two-column server list', 'UI', 'bool', 'false', 'runtime'),
  s('uiAllTab', 'UI: show All tab', 'UI', 'bool', 'true', 'stored', { hint: 'Desktop has no server tabs; kept for profile parity.' }),
  s('uiDynamicColor', 'UI: dynamic color', 'UI', 'bool', 'false', 'stored'),
  s('language', 'Language (auto/fa/en)', 'UI', 'select', 'auto', 'stored', { options: ['auto', 'fa', 'en'], hint: 'Use Appearance → App language on desktop.' }),
  s('uiFollowSystem', 'UI: follow system theme', 'UI', 'bool', 'true', 'stored'),
  s('sortByDelay', 'Sort by delay', 'UI', 'bool', 'false', 'runtime'),
  // VPN
  s('vpnPreferIpv6', 'VPN: prefer IPv6', 'VPN', 'bool', 'false', 'stored'),
  s('vpnLocalDns', 'VPN: local DNS', 'VPN', 'bool', 'true', 'stored'),
  s('vpnFakeDns', 'VPN: FakeDNS', 'VPN', 'bool', 'true', 'stored', { hint: 'Desktop equivalent is DNS mode (FakeIP/Real) above.' }),
  s('vpnDns', 'VPN DNS', 'VPN', 'text', '1.1.1.1', 'stored'),
  s('vpnHttpProxy', 'VPN: HTTP proxy', 'VPN', 'bool', 'false', 'stored', { hint: 'Desktop local proxy is always mixed SOCKS+HTTP.' }),
  s('vpnBypassLan', 'VPN: bypass LAN', 'VPN', 'bool', 'true', 'runtime'),
  s('vpnInterface', 'VPN interface name', 'VPN', 'text', '', 'stored'),
  s('vpnMtu', 'VPN MTU', 'VPN', 'number', '1500', 'stored', { hint: 'Desktop equivalent is VPN adapter MTU above.' }),
  s('hevTun', 'Hev TUN', 'VPN', 'bool', 'false', 'stored', { hint: 'Android TUN engine; desktop uses sing-box TUN.' }),
  s('vpnLog', 'VPN log', 'VPN', 'bool', 'true', 'stored'),
  s('vpnTimeout', 'VPN timeout (s)', 'VPN', 'number', '30', 'stored'),
  s('ipv6', 'IPv6', 'VPN', 'bool', 'true', 'runtime', { hint: 'Allow IPv6 on the VPN adapter and in DNS.' }),
  // Core
  s('coreSniffing', 'Sniffing', 'Core', 'bool', 'true', 'runtime', { hint: 'Detect domain/protocol for routing (sing-box sniff).' }),
  s('coreSniffingRouteOnly', 'Core: sniffing routeOnly', 'Core', 'bool', 'false', 'stored'),
  s('coreLocalProxy', 'Core: local proxy', 'Core', 'bool', 'true', 'stored', { hint: 'Desktop local proxy always listens; see Local proxy.' }),
  s('coreDynamicPort', 'Core: dynamic local port', 'Core', 'bool', 'false', 'stored'),
  s('coreSocksPort', 'Core SOCKS port', 'Core', 'number', '10808', 'stored', { hint: 'Desktop equivalent is the mixed local proxy port.' }),
  s('coreSocksUdp', 'Core: SOCKS UDP', 'Core', 'bool', 'true', 'stored'),
  s('aetherPort', 'Aether local port', 'Core', 'number', '10819', 'stored', { hint: 'Desktop picks a free local port per tunnel.' }),
  s('allowInsecure', 'Allow insecure (global)', 'Core', 'bool', 'false', 'runtime', { hint: 'Global TLS allowInsecure for Xray/sing-box profiles.' }),
  s('outboundResolve', 'Outbound domain resolve', 'Core', 'bool', 'true', 'stored'),
  s('portHoppingInterval', 'Port hopping interval (s)', 'Core', 'number', '30', 'stored'),
  // DNS
  s('remoteDns', 'Remote DNS', 'DNS', 'text', '1.1.1.1', 'stored'),
  s('directDns2', 'Direct DNS', 'DNS', 'text', '', 'stored'),
  s('dnsParallel', 'DNS: parallel query', 'DNS', 'bool', 'true', 'stored'),
  s('dnsStale', 'DNS: serve stale', 'DNS', 'bool', 'false', 'stored', { hint: 'Desktop DNS already answers optimistically from cache.' }),
  // Log
  s('logLevel2', 'Log level', 'Log', 'select', 'warning', 'stored', { options: ['debug', 'info', 'warning', 'error'], hint: 'Desktop equivalent is Diagnostics → Log level.' }),
  // Mux
  s('mux', 'Mux (global Xray)', 'Mux', 'bool', 'false', 'runtime'),
  s('muxConcurrency', 'Mux concurrency', 'Mux', 'number', '8', 'runtime'),
  s('xudpConcurrency', 'XUDP concurrency', 'Mux', 'number', '16', 'runtime'),
  s('fragment', 'Fragment (global Xray finalmask)', 'Mux', 'bool', 'false', 'runtime', { hint: 'Xray finalmask TCP fragment. Not proven to restore upload; see Anti-DPI note.' }),
  s('fragmentLength', 'Fragment length', 'Mux', 'text', '10-20', 'runtime'),
  s('fragmentDelay', 'Fragment delay', 'Mux', 'text', '10-20', 'runtime'),
  s('finalMask', 'Global finalmask raw JSON', 'Mux', 'text', '', 'runtime'),
  // Observatory
  s('observatory', 'Observatory', 'Observatory', 'bool', 'false', 'stored', { hint: 'Desktop Policy groups run as sing-box urltest, which is the working equivalent.' }),
  s('delayTestUrl', 'Delay test URL', 'Observatory', 'text', 'https://www.gstatic.com/generate_204', 'stored', { hint: 'Desktop equivalent is the latency test URL in settings.' }),
  s('concurrentTests', 'Concurrent tests', 'Observatory', 'number', '16', 'runtime'),
  // Advanced
  s('bootAutoStart', 'Advanced: start on boot', 'Advanced', 'bool', 'false', 'runtime', { hint: 'Starts Bridge when you sign in to Windows/Linux.' }),
  s('systemVpn', 'Advanced: system VPN mode', 'Advanced', 'bool', 'true', 'stored'),
  s('infoUrl', 'IP info URL', 'Advanced', 'text', '', 'stored'),
  s('autoDeleteInvalid', 'Auto-delete invalid configs', 'Advanced', 'bool', 'false', 'stored', { hint: 'Never deletes your configs by itself on desktop.' }),
  s('mode', 'Mode (VPN/root)', 'Advanced', 'select', 'VPN', 'stored', { options: ['VPN', 'root'], hint: 'Android modes; desktop uses Connection mode.' })
]

export const PATTNG_SECTIONS = ['UI', 'VPN', 'Core', 'DNS', 'Log', 'Mux', 'Observatory', 'Advanced'] as const

export function pattngDefaults(): Record<string, string> {
  return Object.fromEntries(PATTNG_SETTINGS.map((x) => [x.key, x.def]))
}

export function pattngValue(settings: { pattng?: Record<string, string> } | undefined, key: string): string {
  return settings?.pattng?.[key] ?? PATTNG_SETTINGS.find((x) => x.key === key)?.def ?? ''
}

export function pattngBool(settings: { pattng?: Record<string, string> } | undefined, key: string): boolean {
  return pattngValue(settings, key) === 'true'
}

/** Parses one custom routing line: "domain:example.com -> direct", "ip:1.2.3.0/24 -> proxy", "port:53 -> direct", "network:udp -> proxy", "protocol:dns -> direct". */
export function parseCustomRule(line: string): Record<string, unknown> | undefined {
  const m = line.trim().match(/^([a-z-]+):(.+?)\s*->\s*(direct|proxy|block)$/i)
  if (!m) return undefined
  const [, kind, value, action] = m
  const outbound = action.toLowerCase()
  const v = value.trim()
  switch (kind.toLowerCase()) {
    case 'domain': return { domain_suffix: [v.replace(/^\./, '')], outbound }
    case 'domain-full': return { domain: [v], outbound }
    case 'domain-keyword': return { domain_keyword: [v], outbound }
    case 'ip': case 'ip-cidr': return { ip_cidr: [v], outbound }
    case 'port': { const p = Number(v); return Number.isInteger(p) && p > 0 && p < 65536 ? { port: [p], outbound } : undefined }
    case 'network': return v === 'tcp' || v === 'udp' ? { network: v, outbound } : undefined
    case 'protocol': return { protocol: v, outbound }
    default: return undefined
  }
}

export function customRouteRules(text: string | undefined): Record<string, unknown>[] {
  return (text ?? '').split(/\r?\n/).map(parseCustomRule).filter((r): r is Record<string, unknown> => !!r)
}
