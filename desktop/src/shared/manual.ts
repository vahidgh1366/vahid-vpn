// Manual (PattNG-style) server profiles: the Add-servers menu, the editor field
// specs and the link encoding shared by the window, the main process and tests.
// Standard protocols encode to their standard share link; MASQUE, Policy group,
// Proxy Chain and Custom outbound use the same explicit schemes as Android, so a
// link copied from the phone imports here and the other way round.

export type ManualType =
  | 'policy' | 'proxychain' | 'vmess' | 'vless' | 'shadowsocks' | 'socks' | 'http'
  | 'trojan' | 'wireguard' | 'hysteria2' | 'masque' | 'aether' | 'custom'

export const MANUAL_TYPES: ManualType[] = [
  'policy', 'proxychain', 'vmess', 'vless', 'shadowsocks', 'socks', 'http',
  'trojan', 'wireguard', 'hysteria2', 'masque', 'aether', 'custom'
]

/** One Add-servers menu entry. `manual` opens the editor for that type. */
export interface AddMenuItem {
  id: string
  label: string
  manual?: ManualType
}

/**
 * The Add-servers menu, in the order Vahid asked for (mobile importance order):
 * QR, clipboard, file, then every manual type, with the desktop's subscription
 * and paste entries kept at the end so nothing that worked before disappears.
 */
export const ADD_SERVER_MENU: AddMenuItem[] = [
  { id: 'qr', label: 'Scan QR code…' },
  { id: 'clipboard', label: 'Links from clipboard' },
  { id: 'file', label: 'Import from file…' },
  { id: 'policy', label: 'Add Policy group…', manual: 'policy' },
  { id: 'proxychain', label: 'Add Proxy Chain…', manual: 'proxychain' },
  { id: 'vmess', label: 'Add VMess…', manual: 'vmess' },
  { id: 'vless', label: 'Add VLESS…', manual: 'vless' },
  { id: 'shadowsocks', label: 'Add Shadowsocks…', manual: 'shadowsocks' },
  { id: 'socks', label: 'Add SOCKS…', manual: 'socks' },
  { id: 'http', label: 'Add HTTP…', manual: 'http' },
  { id: 'trojan', label: 'Add Trojan…', manual: 'trojan' },
  { id: 'wireguard', label: 'Add WireGuard…', manual: 'wireguard' },
  { id: 'wireguard-conf', label: 'Corporate WireGuard (.conf)…' },
  { id: 'hysteria2', label: 'Add Hysteria2…', manual: 'hysteria2' },
  { id: 'masque', label: 'Add MASQUE…', manual: 'masque' },
  { id: 'aether', label: 'Add Aether manually…', manual: 'aether' },
  { id: 'custom', label: 'Add custom outbound…', manual: 'custom' },
  { id: 'subscription', label: 'Subscription link…' },
  { id: 'paste', label: 'Paste links…' }
]

export function manualTitle(type: ManualType): string {
  return ADD_SERVER_MENU.find((m) => m.manual === type)?.label.replace(/…$/, '') ?? `Add ${type}`
}

/** Which manual editor a server link belongs to, if any (for the Edit button). */
export function manualTypeOf(link: string): ManualType | undefined {
  const scheme = link.trim().slice(0, link.indexOf('://')).toLowerCase()
  switch (scheme) {
    case 'ss': return 'shadowsocks'
    case 'socks': case 'socks4': case 'socks5': return 'socks'
    case 'http': case 'https': return 'http'
    case 'hy2': return 'hysteria2'
    default: return (MANUAL_TYPES as string[]).includes(scheme) ? (scheme as ManualType) : undefined
  }
}

export interface ManualField {
  key: string
  label: string
  /** A dropdown with exactly these values ('' shows as "(default)"). */
  options?: string[]
  optionLabels?: Record<string, string>
  bool?: boolean
  multiline?: boolean
  number?: boolean
  password?: boolean
  hint?: string
  section?: string
}

const f = (key: string, label: string, extra: Partial<ManualField> = {}): ManualField => ({ key, label, ...extra })

export const NETWORKS = ['tcp', 'ws', 'xhttp', 'grpc', 'httpupgrade', 'kcp', 'quic', 'http', 'h2']
export const SECURITIES = ['none', 'tls', 'reality']
export const FINGERPRINTS = ['', 'chrome', 'firefox', 'safari', 'ios', 'android', 'edge', '360', 'qq', 'random', 'randomized', 'unsafe']
export const AETHER_COUNTRIES = ['', 'AU', 'AT', 'BE', 'BR', 'BG', 'CA', 'CZ', 'DK', 'EE', 'FI', 'FR', 'DE', 'GR', 'HU', 'IS', 'IE', 'IT', 'JP', 'LV', 'LT', 'NL', 'NO', 'PL', 'PT', 'RO', 'SG', 'SK', 'ES', 'SE', 'CH', 'GB', 'US']
const DIAL_MODES = ['default', 'oob.0', 'oob.0,0', 'ttl.10', 'Decoy222.auto.chatgpt.com']
const DIAL_HINT = 'Decoy222 is an upstream source; the bundled official Xray/Aether core may ignore dialMode. It is kept in the profile, never claimed as active.'
const TARGET_STRATEGIES = ['default', 'AsIs', 'UseIP', 'UseIPv4', 'UseIPv6', 'UseIPv4v6', 'UseIPv6v4', 'ForceIP', 'ForceIPv4', 'ForceIPv6', 'ForceIPv4v6', 'ForceIPv6v4']
const FINALMASK_PRESETS = ['default', 'tlshello-0-len', 'tlshello', 'udp-noise', 'merge']

function streamFields(reality = true): ManualField[] {
  return [
    f('network', 'Transport / Network', { options: NETWORKS, section: 'Transport & TLS' }),
    f('tlsSecurity', 'Security', { options: SECURITIES }),
    f('host', 'Host / Authority'),
    f('path', 'Path / XHTTP path'),
    f('serviceName', 'gRPC serviceName'),
    f('authority', 'gRPC authority'),
    f('mode', 'XHTTP mode', { options: ['', 'auto', 'packet-up', 'stream-up', 'stream-one'] }),
    f('extra', 'XHTTP extra (JSON)', { multiline: true }),
    f('headerType', 'Header type', { options: ['none', 'http', 'srtp', 'utp', 'wechat-video', 'dtls', 'wireguard'] }),
    f('seed', 'KCP seed'),
    f('sni', 'SNI / Server name'),
    f('fingerprint', 'TLS fingerprint (fp)', { options: FINGERPRINTS, hint: 'uTLS fingerprint the core sends. "unsafe" is Xray-only.' }),
    f('alpn', 'ALPN', { options: ['', 'http/1.1', 'h2', 'h2,http/1.1', 'h3'] }),
    f('allowInsecure', 'Allow insecure', { bool: true }),
    ...(reality
      ? [
          f('publicKey', 'Reality public key (pbk)'),
          f('shortId', 'Reality short ID (sid)'),
          f('spiderX', 'Reality spiderX (spx)'),
          f('pqv', 'Reality pqv')
        ]
      : []),
    f('cipherSuites', 'cipherSuites (cs)', { section: 'Advanced (kept in the profile; applied where the core supports it)' }),
    f('curvePreferences', 'curvePreferences (cp)'),
    f('enableSessionResumption', 'Session resumption (esr)', { bool: true }),
    f('finalMask', 'finalmask (fm) raw JSON', { multiline: true }),
    f('mux', 'Mux', { bool: true }),
    f('muxConcurrency', 'Mux concurrency', { number: true }),
    f('xudpConcurrency', 'XUDP concurrency', { number: true })
  ]
}

export function manualFields(type: ManualType): ManualField[] {
  switch (type) {
    case 'vmess':
      return [
        f('remarks', 'Remarks'), f('address', 'Address'), f('port', 'Port', { number: true }),
        f('uuid', 'UUID'), f('alterId', 'AlterId', { number: true }),
        f('vmessSecurity', 'VMess security', { options: ['auto', 'aes-128-gcm', 'chacha20-poly1305', 'none', 'zero'] }),
        ...streamFields(false)
      ]
    case 'vless':
      return [
        f('remarks', 'Remarks'), f('address', 'Address'), f('port', 'Port', { number: true }),
        f('uuid', 'UUID'), f('encryption', 'Encryption', { options: ['none'], hint: 'VLESS Encryption links import from clipboard/file and run on Xray; the manual editor writes encryption=none like Android.' }),
        f('flow', 'Flow', { options: ['', 'xtls-rprx-vision', 'xtls-rprx-vision-udp443'] }),
        ...streamFields()
      ]
    case 'trojan':
      return [f('remarks', 'Remarks'), f('address', 'Address'), f('port', 'Port', { number: true }), f('password', 'Password', { password: true }), ...streamFields()]
    case 'shadowsocks':
      return [
        f('remarks', 'Remarks'), f('address', 'Address'), f('port', 'Port', { number: true }),
        f('method', 'Method', { options: ['aes-128-gcm', 'aes-256-gcm', 'chacha20-ietf-poly1305', 'xchacha20-ietf-poly1305', '2022-blake3-aes-128-gcm', '2022-blake3-aes-256-gcm', '2022-blake3-chacha20-poly1305', 'none'] }),
        f('password', 'Password', { password: true }),
        f('plugin', 'Plugin', { options: ['', 'obfs-local', 'simple-obfs', 'v2ray-plugin'] }),
        f('pluginOpts', 'Plugin options'),
        f('finalMask', 'finalmask (fm) raw JSON', { multiline: true }),
        f('mux', 'Mux', { bool: true }), f('muxConcurrency', 'Mux concurrency', { number: true }), f('xudpConcurrency', 'XUDP concurrency', { number: true })
      ]
    case 'socks':
      return [
        f('remarks', 'Remarks'), f('address', 'Address'), f('port', 'Port', { number: true }),
        f('version', 'SOCKS version', { options: ['5', '4', '4a'] }),
        f('username', 'Username'), f('password', 'Password', { password: true }),
        f('finalMask', 'finalmask (fm) raw JSON', { multiline: true }),
        f('mux', 'Mux', { bool: true }), f('muxConcurrency', 'Mux concurrency', { number: true }), f('xudpConcurrency', 'XUDP concurrency', { number: true })
      ]
    case 'http':
      return [
        f('remarks', 'Remarks'), f('address', 'Address'), f('port', 'Port', { number: true }),
        f('username', 'Username'), f('password', 'Password', { password: true }),
        f('tlsSecurity', 'Security', { options: ['none', 'tls'] }),
        f('sni', 'SNI / Server name'),
        f('alpn', 'ALPN', { options: ['', 'http/1.1', 'h2', 'h2,http/1.1', 'h3'] }),
        f('allowInsecure', 'Allow insecure', { bool: true }),
        f('headers', 'Headers (JSON object, e.g. {"X-Test":"1"})', { multiline: true, hint: 'Custom headers run on the Xray core.' }),
        f('finalMask', 'finalmask (fm) raw JSON', { multiline: true }),
        f('mux', 'Mux', { bool: true }), f('muxConcurrency', 'Mux concurrency', { number: true }), f('xudpConcurrency', 'XUDP concurrency', { number: true })
      ]
    case 'wireguard':
      return [
        f('remarks', 'Remarks'), f('address', 'Endpoint address'), f('port', 'Endpoint port', { number: true }),
        f('privateKey', 'Private key', { password: true }), f('publicKey', 'Peer public key'), f('presharedKey', 'Preshared key', { password: true }),
        f('localAddress', 'Local address'), f('allowedIps', 'Allowed IPs'), f('reserved', 'Reserved'),
        f('mtu', 'MTU', { number: true }), f('keepalive', 'Persistent keepalive', { number: true }), f('dns', 'DNS')
      ]
    case 'hysteria2':
      return [
        f('remarks', 'Remarks'), f('address', 'Address'), f('port', 'Port', { number: true }), f('password', 'Password', { password: true }),
        f('sni', 'SNI / Server name'), f('allowInsecure', 'Allow insecure', { bool: true }),
        f('alpn', 'ALPN', { options: ['', 'http/1.1', 'h2', 'h2,http/1.1', 'h3'] }),
        f('obfs', 'Obfs', { options: ['', 'salamander'] }), f('obfsPassword', 'Obfs password', { password: true }),
        f('portRange', 'Port hopping range'), f('upMbps', 'Up Mbps', { number: true }), f('downMbps', 'Down Mbps', { number: true })
      ]
    case 'masque':
      return [
        f('remarks', 'Remarks'), f('address', 'Address'), f('port', 'Port', { number: true }),
        f('privateKey', 'WARP private key', { password: true }), f('publicKey', 'WARP public key'),
        f('localAddress', 'Local address'), f('remoteDns', 'Remote DNS'),
        f('host', 'MASQUE host'), f('path', 'MASQUE path'),
        f('headers', 'Headers JSON', { multiline: true }),
        f('username', 'Username'), f('password', 'Password', { password: true }),
        f('sni', 'SNI / Server name', { section: 'TLS' }),
        f('fingerprint', 'TLS fingerprint (fp)', { options: FINGERPRINTS }),
        f('alpn', 'ALPN', { options: ['h3', 'h2'] }),
        f('allowInsecure', 'Allow insecure', { bool: true }),
        f('cipherSuites', 'cipherSuites (cs)'),
        f('curvePreferences', 'Curve', { options: ['', 'X25519MLKEM768', 'X25519', 'X25519MLKEM768,X25519'] }),
        f('enableSessionResumption', 'Session resumption (esr)', { bool: true }),
        f('echConfigList', 'echConfigList (ECH)', { multiline: true, hint: 'Encrypted Client Hello config list; kept in the profile and passed to Xray where supported.' }),
        f('echOutbound', 'echOutbound (JSON)', { multiline: true }),
        f('verifyPeerCertByName', 'verifyPeerCertByName'),
        f('pinnedCA256', 'Certificate fingerprint (pinnedCA256)'),
        f('finalMaskPreset', 'finalMask preset', { options: FINALMASK_PRESETS, section: 'Advanced (kept in the profile; applied where the core supports it)' }),
        f('dialMode', 'dialMode', { options: DIAL_MODES, hint: DIAL_HINT }),
        f('tcpUserTimeout', 'tcpUserTimeout (ms)', { number: true }),
        f('targetStrategy', 'targetStrategy', { options: TARGET_STRATEGIES }),
        f('finalMask', 'finalmask (fm) raw JSON', { multiline: true }),
        f('mux', 'Mux', { bool: true }), f('muxConcurrency', 'Mux concurrency', { number: true }), f('xudpConcurrency', 'XUDP concurrency', { number: true })
      ]
    case 'aether':
      return [
        f('remarks', 'Remarks'),
        f('method', 'Method', {
          options: ['h3', 'h2', 'h2-fragment', 'h2-hidden', 'h3-ipv6', 'h2-ipv6', 'wireguard', 'gool', 'gool-h3', 'mim', 'mim-h2'],
          optionLabels: {
            h3: 'MASQUE over HTTP/3', h2: 'MASQUE over HTTP/2', 'h2-fragment': 'HTTP/2 + fragment', 'h2-hidden': 'HTTP/2, hidden name',
            'h3-ipv6': 'HTTP/3 over IPv6', 'h2-ipv6': 'HTTP/2 over IPv6', wireguard: 'WireGuard (WARP)',
            gool: 'Gool (WARP in WARP)', 'gool-h3': 'Gool over HTTP/3', mim: 'MASQUE in MASQUE (HTTP/3)', 'mim-h2': 'MASQUE in MASQUE (HTTP/2)'
          }
        }),
        f('peer', 'Gateway (ip:port)', { hint: 'A Cloudflare WARP gateway, e.g. [2606:4700:103::1]:443 or 162.159.198.2:443.' }),
        f('sni', 'MASQUE SNI (comma list allowed)'),
        f('ech', 'Encrypted Client Hello (ECH)', { bool: true, hint: 'Kept in the profile; the bundled Aether core decides whether it can use it.' }),
        f('scan', 'Scan mode', { options: ['balanced', 'turbo', 'thorough', 'verified', 'ironclad'] }),
        f('obfuscation', 'Obfuscation', { options: ['automatic', 'off', 'light', 'firewall', 'balanced', 'gfw', 'aggressive'] }),
        f('fingerprint', 'Fingerprint', { options: ['chrome', 'chrome-120', 'firefox', 'semi-python', 'go', 'chrome-pq'], hint: 'Kept verbatim (go stays go); the bundled core runs what it supports and the rest is preserved, not claimed.' }),
        f('opener', 'Opener (HTTP/3)', { options: ['auto', 'stun', 'quic-v2', 'off'] }),
        f('dialMode', 'dialMode', { options: DIAL_MODES, hint: DIAL_HINT }),
        f('exitNode', 'exit-node', { options: ['freedom'], hint: 'Kept in the profile; desktop exit-node routing is not executed by the bundled core, so only freedom is offered here. An imported exit-node value is preserved.' }),
        f('exitFinalMaskPreset', 'exit-node finalMask preset', { options: FINALMASK_PRESETS }),
        f('exitFinalMask', 'exit-node finalMask raw JSON', { multiline: true }),
        f('exitDialMode', 'exit-node dialMode', { options: TARGET_STRATEGIES }),
        f('psiphon', 'Psiphon', {
          options: ['off', 'auto', ...AETHER_COUNTRIES.filter(Boolean)],
          optionLabels: { off: 'Off', auto: 'Auto (best country)' },
          section: 'Psiphon / Tor',
          hint: 'Psiphon inside this config: auto or an exit country. This is the desktop-supported form.'
        }),
        f('tor', 'Tor', { options: ['off', 'inside', 'around', 'only'], optionLabels: { off: 'Off', inside: 'WARP → Tor', around: 'Tor → WARP', only: 'Tor only' }, hint: 'Kept in the profile; use the Tor way / Advanced connection to run Tor on desktop today.' }),
        f('ipVersion', 'IP version', { options: ['both', 'ipv4', 'ipv6'] }),
        f('mtu', 'MTU', { number: true }),
        f('quickReconnect', 'Quick reconnect', { bool: true }),
        f('profileIdentity', 'Identity (profile label)'),
        f('extraParams', 'Extra params (key=value&key=value)', { hint: 'Unknown imported params, kept verbatim.' })
      ]
    case 'policy':
      return [
        f('remarks', 'Remarks'),
        f('mode', 'Policy mode', { options: ['leastPing', 'fallback', 'selector', 'random', 'roundRobin'], hint: 'leastPing/fallback/random/roundRobin run as a sing-box urltest group; selector keeps the first member until you switch.' }),
        f('testUrl', 'Test URL'), f('interval', 'Interval (seconds)', { number: true }), f('tolerance', 'Tolerance (ms)', { number: true })
      ]
    case 'proxychain':
      return [f('remarks', 'Remarks')]
    case 'custom':
      return [
        f('remarks', 'Remarks'),
        f('json', 'Custom outbound / config JSON', { multiline: true, hint: 'An Xray outbound (protocol), a sing-box outbound (type), or a full config — the first usable proxy outbound is used.' })
      ]
  }
}

export function manualDefaults(type: ManualType): Record<string, string> {
  const out: Record<string, string> = {
    remarks: '',
    address: '',
    port: type === 'socks' ? '1080' : type === 'http' ? '8080' : type === 'wireguard' ? '51820' : '443',
    network: 'tcp',
    tlsSecurity: type === 'trojan' || type === 'masque' ? 'tls' : 'none',
    headerType: 'none',
    alterId: '0',
    vmessSecurity: 'auto',
    encryption: 'none',
    method: type === 'aether' ? 'h3' : 'aes-256-gcm',
    version: '5',
    localAddress: type === 'wireguard' ? '172.16.0.2/32' : type === 'masque' ? '172.16.0.2/32,2606:4700:110::2/128' : '',
    allowedIps: '0.0.0.0/0, ::/0',
    mtu: '1280',
    keepalive: '25',
    peer: '[2606:4700:103::1]:443',
    sni: type === 'aether' ? 'www.chess.com' : '',
    scan: 'balanced',
    obfuscation: 'automatic',
    fingerprint: type === 'aether' ? 'chrome' : '',
    opener: 'auto',
    dialMode: 'default',
    exitNode: 'freedom',
    exitDialMode: 'default',
    exitFinalMaskPreset: 'default',
    psiphon: 'off',
    tor: 'off',
    ipVersion: 'both',
    mode: 'leastPing',
    testUrl: 'https://www.gstatic.com/generate_204',
    interval: '180',
    tolerance: '50',
    muxConcurrency: '8',
    xudpConcurrency: '16',
    alpn: type === 'masque' ? 'h3' : '',
    headers: type === 'masque' ? '{}' : '',
    remoteDns: type === 'masque' ? '1.1.1.1' : '',
    finalMaskPreset: 'default',
    targetStrategy: 'default',
    json: '{\n  "type": "socks",\n  "server": "127.0.0.1",\n  "server_port": 1080,\n  "version": "5"\n}'
  }
  return out
}

// ---------- encoding (fields -> link), mirroring Android PattngProfiles.encode ----------

const enc = encodeURIComponent
const b64 = (s: string) => {
  const bytes = new TextEncoder().encode(s)
  let bin = ''
  for (const b of bytes) bin += String.fromCharCode(b)
  return btoa(bin)
}
const b64url = (s: string) => b64(s).replace(/\+/g, '-').replace(/\//g, '_').replace(/=+$/, '')

function hostPart(address: string): string {
  const a = address.trim()
  return a.includes(':') && !a.startsWith('[') ? `[${a}]` : a
}

function queryString(pairs: [string, string][]): string {
  const q = pairs.filter(([, v]) => v !== undefined && v !== '').map(([k, v]) => `${k}=${enc(v)}`).join('&')
  return q ? `?${q}` : ''
}

function urlLink(scheme: string, userinfo: string, f: Record<string, string>, pairs: [string, string][], name: string): string {
  const auth = userinfo ? `${userinfo}@` : ''
  return `${scheme}://${auth}${hostPart(f.address)}:${f.port}${queryString(pairs)}#${enc(name)}`
}

function userPass(f: Record<string, string>): string {
  if (!f.username && !f.password) return ''
  return f.password ? `${enc(f.username || '')}:${enc(f.password)}` : enc(f.username || '')
}

function streamParams(f: Record<string, string>): [string, string][] {
  return [
    ['type', f.network || 'tcp'], ['security', f.tlsSecurity || 'none'],
    ['host', f.host || ''], ['path', f.path || ''], ['serviceName', f.serviceName || ''],
    ['authority', f.authority || ''], ['mode', f.mode || ''], ['extra', f.extra || ''],
    ['headerType', f.headerType || ''], ['seed', f.seed || ''],
    ['sni', f.sni || ''], ['fp', f.fingerprint || ''], ['alpn', f.alpn || ''],
    ['allowInsecure', f.allowInsecure === 'true' ? '1' : ''],
    ['pbk', f.publicKey || ''], ['sid', f.shortId || ''], ['spx', f.spiderX || ''], ['pqv', f.pqv || ''],
    ['cs', f.cipherSuites || ''], ['cp', f.curvePreferences || ''],
    ['esr', f.enableSessionResumption === 'true' ? '1' : ''],
    ['fm', f.finalMask || ''], ['mux', f.mux === 'true' ? '1' : ''],
    ['muxConcurrency', f.mux === 'true' ? f.muxConcurrency || '' : ''],
    ['xudpConcurrency', f.mux === 'true' ? f.xudpConcurrency || '' : '']
  ]
}

function req(f: Record<string, string>, key: string, label: string): string {
  const v = (f[key] || '').trim()
  if (!v) throw new Error(`${label} is required`)
  return v
}

function checkPort(f: Record<string, string>): void {
  const port = Number(f.port)
  if (!Number.isInteger(port) || port < 1 || port > 65535) throw new Error('Port must be between 1 and 65535')
}

/** Encodes editor fields into the server link. Throws with a plain reason. Aether is handled by the main process (it is a WARP config, not a plain link profile). */
export function encodeManualLink(type: ManualType, raw: Record<string, string>): string {
  const f: Record<string, string> = {}
  for (const [k, v] of Object.entries(raw)) f[k] = String(v ?? '').trim()
  const name = f.remarks || manualTitle(type).replace(/^Add /, '')
  switch (type) {
    case 'vmess': {
      req(f, 'address', 'Address'); checkPort(f); req(f, 'uuid', 'UUID')
      const j: Record<string, unknown> = {
        v: '2', ps: name, add: f.address, port: f.port, id: f.uuid,
        aid: Number(f.alterId || 0), scy: f.vmessSecurity || 'auto',
        net: f.network || 'tcp', type: f.headerType || 'none',
        host: f.host || '', path: f.path || '',
        tls: f.tlsSecurity === 'tls' ? 'tls' : '', sni: f.sni || '', alpn: f.alpn || '', fp: f.fingerprint || ''
      }
      for (const [k, v] of streamParams(f)) if (['cs', 'cp', 'esr', 'fm', 'mux', 'muxConcurrency', 'xudpConcurrency'].includes(k) && v) j[k] = v
      if (f.allowInsecure === 'true') j.allowInsecure = '1'
      return 'vmess://' + b64(JSON.stringify(j))
    }
    case 'vless':
      req(f, 'address', 'Address'); checkPort(f)
      return urlLink('vless', enc(req(f, 'uuid', 'UUID')), f, [...streamParams(f), ['encryption', f.encryption || 'none'], ['flow', f.flow || '']], name)
    case 'trojan':
      req(f, 'address', 'Address'); checkPort(f)
      return urlLink('trojan', enc(req(f, 'password', 'Password')), f, streamParams(f), name)
    case 'shadowsocks': {
      req(f, 'address', 'Address'); checkPort(f)
      const user = b64(`${req(f, 'method', 'Method')}:${req(f, 'password', 'Password')}`)
      const plugin = f.plugin ? f.plugin + (f.pluginOpts ? `;${f.pluginOpts}` : '') : ''
      return urlLink('ss', user, f, [['plugin', plugin], ['fm', f.finalMask || ''], ['mux', f.mux === 'true' ? '1' : '']], name)
    }
    case 'socks':
      req(f, 'address', 'Address'); checkPort(f)
      return urlLink(f.version === '4' || f.version === '4a' ? 'socks4' : 'socks5', userPass(f), f, [['fm', f.finalMask || ''], ['mux', f.mux === 'true' ? '1' : '']], name)
    case 'http':
      req(f, 'address', 'Address'); checkPort(f)
      return urlLink(f.tlsSecurity === 'tls' ? 'https' : 'http', userPass(f), f, [
        ['security', f.tlsSecurity || 'none'], ['sni', f.sni || ''], ['alpn', f.alpn || ''],
        ['allowInsecure', f.allowInsecure === 'true' ? '1' : ''], ['headers', f.headers || ''],
        ['fm', f.finalMask || ''], ['mux', f.mux === 'true' ? '1' : '']
      ], name)
    case 'wireguard':
      req(f, 'address', 'Endpoint address'); checkPort(f)
      return urlLink('wireguard', enc(req(f, 'privateKey', 'Private key')), f, [
        ['publickey', req(f, 'publicKey', 'Peer public key')], ['presharedkey', f.presharedKey || ''],
        ['address', f.localAddress || '172.16.0.2/32'], ['allowedips', f.allowedIps || '0.0.0.0/0,::/0'],
        ['reserved', f.reserved || ''], ['mtu', f.mtu || ''], ['persistentkeepalive', f.keepalive || ''], ['dns', f.dns || '']
      ], name)
    case 'hysteria2':
      req(f, 'address', 'Address'); checkPort(f)
      return urlLink('hysteria2', enc(f.password || ''), f, [
        ['sni', f.sni || ''], ['insecure', f.allowInsecure === 'true' ? '1' : ''],
        ['alpn', f.alpn || 'h3'], ['obfs', f.obfs || ''], ['obfs-password', f.obfsPassword || ''],
        ['mport', f.portRange || ''], ['up', f.upMbps || ''], ['down', f.downMbps || '']
      ], name)
    case 'masque':
      req(f, 'address', 'Address'); checkPort(f)
      return urlLink('masque', enc(f.privateKey || ''), f, [
        ['type', 'masque'], ['security', 'tls'], ['publickey', f.publicKey || ''],
        ['address', f.localAddress || ''], ['dns', f.remoteDns || ''],
        ['host', f.host || ''], ['path', f.path || ''], ['headers', f.headers && f.headers !== '{}' ? f.headers : ''],
        ['username', f.username || ''], ['password', f.password || ''],
        ['sni', f.sni || ''], ['fp', f.fingerprint || ''], ['alpn', f.alpn || 'h3'],
        ['allowInsecure', f.allowInsecure === 'true' ? '1' : ''],
        ['cs', f.cipherSuites || ''], ['cp', f.curvePreferences || ''],
        ['esr', f.enableSessionResumption === 'true' ? '1' : ''],
        ['echConfigList', f.echConfigList || ''], ['echOutbound', f.echOutbound || ''],
        ['vcn', f.verifyPeerCertByName || ''], ['pcs', f.pinnedCA256 || ''],
        ['finalMaskPreset', f.finalMaskPreset && f.finalMaskPreset !== 'default' ? f.finalMaskPreset : ''],
        ['dialMode', f.dialMode && f.dialMode !== 'default' ? f.dialMode : ''],
        ['tut', f.tcpUserTimeout || ''], ['targetStrategy', f.targetStrategy && f.targetStrategy !== 'default' ? f.targetStrategy : ''],
        ['fm', f.finalMask || ''], ['mux', f.mux === 'true' ? '1' : ''],
        ['muxConcurrency', f.mux === 'true' ? f.muxConcurrency || '' : ''],
        ['xudpConcurrency', f.mux === 'true' ? f.xudpConcurrency || '' : '']
      ], name)
    case 'policy': {
      const members = req(f, 'members', 'Members').split(',').map((s) => s.trim()).filter(Boolean)
      if (members.length < 2) throw new Error('Policy group needs at least two members')
      return `policy://${members.join(',')}${queryString([['mode', f.mode || 'leastPing'], ['url', f.testUrl || ''], ['interval', f.interval || ''], ['tolerance', f.tolerance || '']])}#${enc(name)}`
    }
    case 'proxychain': {
      const members = req(f, 'members', 'Members').split(',').map((s) => s.trim()).filter(Boolean)
      if (members.length < 2) throw new Error('Proxy Chain needs at least two members')
      return `proxychain://${members.join(',')}#${enc(name)}`
    }
    case 'custom': {
      const rawJson = req(f, 'json', 'Custom outbound JSON')
      JSON.parse(rawJson)
      return `custom://${b64url(rawJson)}#${enc(name)}`
    }
    case 'aether':
      throw new Error('Aether profiles are saved as WARP configs, not plain links')
  }
}

// ---------- decoding (link -> editor fields), for editing imported configs ----------

function safeDecode(s: string): string {
  try { return decodeURIComponent(s) } catch { return s }
}

function decodeB64Text(s: string): string {
  const t = s.replace(/-/g, '+').replace(/_/g, '/')
  const padded = t + '='.repeat((4 - (t.length % 4)) % 4)
  const bin = atob(padded)
  return new TextDecoder().decode(Uint8Array.from(bin, (c) => c.charCodeAt(0)))
}

/** Editor fields for an existing link; merged over manualDefaults by the caller. */
export function decodeManualLink(link: string): Record<string, string> {
  const type = manualTypeOf(link)
  if (!type) return {}
  const hashAt = link.indexOf('#')
  const name = hashAt >= 0 ? safeDecode(link.slice(hashAt + 1)) : ''
  if (type === 'vmess') {
    try {
      const j = JSON.parse(decodeB64Text(link.slice('vmess://'.length))) as Record<string, unknown>
      const s = (k: string) => (j[k] === undefined || j[k] === null ? '' : String(j[k]))
      return {
        remarks: s('ps'), address: s('add'), port: s('port'), uuid: s('id'), alterId: s('aid'),
        vmessSecurity: s('scy') || 'auto', network: s('net') || 'tcp', headerType: s('type') || 'none',
        host: s('host'), path: s('path'), tlsSecurity: s('tls') === 'tls' ? 'tls' : 'none',
        sni: s('sni'), alpn: s('alpn'), fingerprint: s('fp'),
        allowInsecure: s('allowInsecure') === '1' ? 'true' : 'false',
        cipherSuites: s('cs'), curvePreferences: s('cp'), enableSessionResumption: s('esr') === '1' ? 'true' : 'false',
        finalMask: s('fm'), mux: s('mux') === '1' ? 'true' : 'false', muxConcurrency: s('muxConcurrency'), xudpConcurrency: s('xudpConcurrency')
      }
    } catch { return { remarks: name } }
  }
  if (type === 'policy' || type === 'proxychain') {
    const rest = link.slice(link.indexOf('://') + 3).split('#')[0]
    const [members, qs] = rest.split('?')
    const q = new URLSearchParams(qs || '')
    return {
      remarks: name, members: members.split(',').filter(Boolean).join(','),
      mode: q.get('mode') || 'leastPing', testUrl: q.get('url') || '', interval: q.get('interval') || '', tolerance: q.get('tolerance') || ''
    }
  }
  if (type === 'custom') {
    const raw = link.slice('custom://'.length).split('#')[0]
    let json = ''
    try { json = decodeB64Text(raw) } catch { /* shown empty; saving validates */ }
    return { remarks: name, json }
  }
  if (type === 'aether') return { remarks: name }
  let url: URL
  try { url = new URL('http' + link.slice(link.indexOf('://'))) } catch { return { remarks: name } }
  const q = url.searchParams
  const user = safeDecode(url.username)
  const pass = safeDecode(url.password)
  const out: Record<string, string> = {
    remarks: name,
    address: url.hostname.replace(/^\[|\]$/g, ''),
    port: url.port || '',
    username: user, password: pass,
    network: q.get('type') || 'tcp', tlsSecurity: q.get('security') || (type === 'trojan' ? 'tls' : 'none'),
    host: q.get('host') || '', path: q.get('path') || '', serviceName: q.get('serviceName') || '',
    authority: q.get('authority') || '', mode: q.get('mode') || '', extra: q.get('extra') || '',
    headerType: q.get('headerType') || 'none', seed: q.get('seed') || '',
    sni: q.get('sni') || '', fingerprint: q.get('fp') || '', alpn: q.get('alpn') || '',
    allowInsecure: q.get('allowInsecure') === '1' || q.get('insecure') === '1' ? 'true' : 'false',
    publicKey: q.get('pbk') || q.get('publickey') || '', shortId: q.get('sid') || '', spiderX: q.get('spx') || '', pqv: q.get('pqv') || '',
    cipherSuites: q.get('cs') || '', curvePreferences: q.get('cp') || '',
    enableSessionResumption: q.get('esr') === '1' ? 'true' : 'false',
    finalMask: q.get('fm') || '', mux: q.get('mux') === '1' ? 'true' : 'false',
    muxConcurrency: q.get('muxConcurrency') || '', xudpConcurrency: q.get('xudpConcurrency') || '',
    headers: q.get('headers') || ''
  }
  if (type === 'vless') { out.uuid = user; out.encryption = q.get('encryption') || 'none'; out.flow = q.get('flow') || '' }
  if (type === 'trojan') out.password = user
  if (type === 'shadowsocks') {
    let userinfo = user
    if (!userinfo.includes(':')) { try { userinfo = decodeB64Text(userinfo) } catch { /* keep */ } }
    out.method = userinfo.split(':')[0] || ''
    out.password = userinfo.slice(userinfo.indexOf(':') + 1)
    const plugin = q.get('plugin') || ''
    out.plugin = plugin.split(';')[0] || ''
    out.pluginOpts = plugin.split(';').slice(1).join(';')
  }
  if (type === 'socks') out.version = link.toLowerCase().startsWith('socks4://') ? '4' : '5'
  if (type === 'wireguard') {
    out.privateKey = user
    out.presharedKey = q.get('presharedkey') || ''
    out.localAddress = q.get('address') || ''
    out.allowedIps = q.get('allowedips') || q.get('allowed_ips') || ''
    out.reserved = q.get('reserved') || ''
    out.mtu = q.get('mtu') || ''
    out.keepalive = q.get('persistentkeepalive') || q.get('keepalive') || ''
    out.dns = q.get('dns') || ''
  }
  if (type === 'hysteria2') {
    out.password = pass ? `${user}:${pass}` : user
    out.obfs = q.get('obfs') || ''
    out.obfsPassword = q.get('obfs-password') || ''
    out.portRange = q.get('mport') || ''
    out.upMbps = q.get('up') || ''
    out.downMbps = q.get('down') || ''
  }
  if (type === 'masque') {
    out.privateKey = user
    out.localAddress = q.get('address') || ''
    out.remoteDns = q.get('dns') || ''
    out.username = q.get('username') || ''
    out.password = q.get('password') || ''
    out.echConfigList = q.get('echConfigList') || ''
    out.echOutbound = q.get('echOutbound') || ''
    out.verifyPeerCertByName = q.get('vcn') || ''
    out.pinnedCA256 = q.get('pcs') || ''
    out.finalMaskPreset = q.get('finalMaskPreset') || 'default'
    out.dialMode = q.get('dialMode') || 'default'
    out.tcpUserTimeout = q.get('tut') || ''
    out.targetStrategy = q.get('targetStrategy') || 'default'
  }
  return out
}
