// Converts share links (vless://, vmess://, trojan://, ss://, hysteria2://, tuic://)
// into sing-box outbound objects.
import { randomUUID } from 'node:crypto'
import { linksFromConfigFile } from './configfile'
import { aetherServerFromLink, WARP_SHARE_SCHEME, warpServerFromLink } from './warp'
import { linkToXray, xrayServer, type XrayOutbound } from './xray'
import { parseWireGuardConfig } from './wireguard'
import type { Outbound, Protocol, ServerProfile } from '../shared/types'

export class UnsupportedLinkError extends Error {}

/** uTLS fingerprints sing-box accepts. Panels sometimes send others (e.g. Xray's "unsafe"). */
const FINGERPRINTS = new Set(['chrome', 'firefox', 'edge', 'safari', '360', 'qq', 'ios', 'android', 'random', 'randomized'])

/**
 * Fixes values sing-box would refuse to start with. Applied when parsing and again
 * when building a config, so servers imported by older versions are fixed too.
 */
export function normalizeOutbound<T extends Record<string, unknown>>(outbound: T): T {
  const tls = outbound.tls as { utls?: { fingerprint?: string } } | undefined
  const fp = tls?.utls?.fingerprint
  if (!tls?.utls || fp === undefined) return outbound
  const fixed = FINGERPRINTS.has(fp.toLowerCase()) ? fp.toLowerCase() : 'chrome'
  if (fixed === fp) return outbound
  return { ...outbound, tls: { ...tls, utls: { ...tls.utls, fingerprint: fixed } } }
}

export function decodeBase64(input: string): string {
  let s = input.trim().replace(/-/g, '+').replace(/_/g, '/').replace(/\s+/g, '')
  while (s.length % 4 !== 0) s += '='
  return Buffer.from(s, 'base64').toString('utf8')
}

function looksLikeBase64(s: string): boolean {
  return /^[A-Za-z0-9+/=_-]+$/.test(s.replace(/\s+/g, ''))
}

/**
 * Pulls share links out of arbitrary text: one link per line, a whole base64-encoded
 * subscription body, or a client's JSON config file.
 */
export function extractLinks(text: string): string[] {
  const trimmed = text.trim()
  if (!trimmed) return []
  if (/^[[{]/.test(trimmed)) return linksFromConfigFile(trimmed)
  let body = trimmed
  if (!trimmed.includes('://') && looksLikeBase64(trimmed)) {
    try {
      body = decodeBase64(trimmed)
    } catch {
      // not base64 after all
    }
    if (/^\s*[[{]/.test(body)) return linksFromConfigFile(body)
  }
  return body
    .split(/\r?\n/)
    .map((l) => l.trim())
    .filter((l) => /^[a-z0-9]+:\/\//i.test(l))
}

/** Best-effort name and "protocol / transport" of any share link, even one that can't be used. */
export function describeLink(link: string): { name: string; kind: string } {
  const scheme = link.slice(0, link.indexOf('://')).toLowerCase()
  try {
    if (scheme === 'vmess') {
      const j = JSON.parse(decodeBase64(link.slice('vmess://'.length)))
      return { name: String(j.ps || j.add || 'vmess'), kind: `vmess / ${j.net || 'tcp'}` }
    }
    const hash = link.indexOf('#')
    const name = hash >= 0 ? safeDecode(link.slice(hash + 1)) : ''
    const query = new URLSearchParams(link.split('#')[0].split('?')[1] || '')
    const transport = query.get('type')
    const security = query.get('security')
    const kind = [scheme, transport, security && security !== 'none' ? security : ''].filter(Boolean).join(' / ')
    return { name: name || link.split('@')[1]?.split(/[?#]/)[0] || scheme, kind }
  } catch {
    return { name: link.slice(0, 40), kind: scheme }
  }
}

/**
 * Parses a share link for whichever core can run it: sing-box when possible,
 * otherwise Xray (xhttp, VLESS Encryption, TCP HTTP camouflage...).
 */
export function parseLink(link: string): ServerProfile {
  if (link.startsWith(WARP_SHARE_SCHEME)) return warpServerFromLink(link)
  if (/^aether:\/\//i.test(link)) return aetherServerFromLink(link)
  const scheme0 = link.slice(0, link.indexOf('://')).toLowerCase()
  if (scheme0 === 'policy' || scheme0 === 'proxychain') return parseGroup(link, scheme0)
  if (scheme0 === 'custom') return parseCustom(link)
  if (scheme0 === 'masque') {
    const xray = linkToXray(link)
    const { host, port } = xrayServer(xray)
    const { name } = describeLink(link)
    return {
      id: randomUUID(), name: name || `MASQUE ${host}`, protocol: 'masque', server: host, port, link,
      outbound: { type: 'masque', server: host, server_port: port },
      engine: 'xray', xray, xrayOnly: true
    }
  }
  if (scheme0 === 'wireguard') {
    // A wireguard:// link (manual editor / Android) becomes the same Xray profile
    // as a corporate .conf; the link itself is kept for Edit/copy.
    const u = parseUrl(link)
    const q = u.params
    const conf = [
      '[Interface]',
      `PrivateKey = ${u.user}`,
      `Address = ${q.get('address') || '172.16.0.2/32'}`,
      q.get('dns') ? `DNS = ${q.get('dns')}` : '',
      q.get('mtu') ? `MTU = ${q.get('mtu')}` : '',
      '',
      '[Peer]',
      `PublicKey = ${q.get('publickey') || q.get('publicKey') || ''}`,
      q.get('presharedkey') ? `PresharedKey = ${q.get('presharedkey')}` : '',
      `AllowedIPs = ${q.get('allowedips') || q.get('allowed_ips') || '0.0.0.0/0, ::/0'}`,
      `Endpoint = ${u.host.includes(':') ? `[${u.host}]` : u.host}:${u.port}`,
      q.get('persistentkeepalive') || q.get('keepalive') ? `PersistentKeepalive = ${q.get('persistentkeepalive') || q.get('keepalive')}` : ''
    ].filter(Boolean).join('\n')
    const profile = parseWireGuardConfig(conf, u.name || undefined)
    return { ...profile, link }
  }
  let xray: XrayOutbound | undefined
  let xrayError: unknown
  try {
    xray = linkToXray(link)
  } catch (e) {
    xrayError = e
  }
  try {
    // Only Xray can fragment or mask the connection the way such a link asks.
    return { ...parseSingBoxLink(link), engine: xray?.streamSettings?.finalmask ? 'xray' : 'sing-box', xray }
  } catch (e) {
    if (!(e instanceof UnsupportedLinkError) || !xray) {
      // Neither core can use it; explain with the more useful error.
      throw e instanceof UnsupportedLinkError && xrayError ? new UnsupportedLinkError(`${e.message}, and Xray can't run it either: ${(xrayError as Error).message}`) : e
    }
    const { host, port } = xrayServer(xray)
    const { name } = describeLink(link)
    const protocol = (link.slice(0, link.indexOf('://')).toLowerCase() === 'ss' ? 'shadowsocks' : link.slice(0, link.indexOf('://')).toLowerCase()) as Protocol
    return {
      id: randomUUID(),
      name: name || `${host}:${port}`,
      protocol,
      server: host,
      port,
      link,
      // Placeholder: at connect time sing-box gets a SOCKS hop into xray.exe instead.
      outbound: { type: protocol, server: host, server_port: port },
      engine: 'xray',
      xray,
      xrayOnly: true
    }
  }
}

function parseSingBoxLink(link: string): ServerProfile {
  const scheme = link.slice(0, link.indexOf('://')).toLowerCase()
  switch (scheme) {
    case 'vless':
      return parseVless(link)
    case 'vmess':
      return parseVmess(link)
    case 'trojan':
      return parseTrojan(link)
    case 'ss':
      return parseShadowsocks(link)
    case 'hysteria2':
    case 'hy2':
      return parseHysteria2(link)
    case 'tuic':
      return parseTuic(link)
    case 'socks':
    case 'socks4':
    case 'socks5':
      return parseSocks(link, scheme)
    case 'http':
    case 'https':
      return parseHttpProxy(link, scheme)
    default:
      throw new UnsupportedLinkError(`Unsupported link type: ${scheme}://`)
  }
}

// ---------- helpers ----------

interface ParsedUrl {
  user: string
  pass: string
  host: string
  port: number
  params: URLSearchParams
  name: string
}

function parseUrl(link: string): ParsedUrl {
  // Swap the scheme for http so the WHATWG parser treats it as a normal URL.
  const url = new URL('http' + link.slice(link.indexOf('://')))
  const host = url.hostname.replace(/^\[|\]$/g, '')
  const port = Number(url.port || 443)
  if (!host) throw new Error('Missing server address')
  return {
    user: decodeURIComponent(url.username),
    pass: decodeURIComponent(url.password),
    host,
    port,
    params: url.searchParams,
    name: safeDecode(url.hash.replace(/^#/, ''))
  }
}

function safeDecode(s: string): string {
  try {
    return decodeURIComponent(s)
  } catch {
    return s
  }
}

function truthy(v: string | null | undefined): boolean {
  return v === '1' || v === 'true'
}

function list(v: string | null | undefined): string[] | undefined {
  if (!v) return undefined
  const items = v.split(',').map((s) => s.trim()).filter(Boolean)
  return items.length ? items : undefined
}

function compact<T extends Record<string, unknown>>(obj: T): T {
  for (const k of Object.keys(obj)) if (obj[k] === undefined || obj[k] === '') delete obj[k]
  return obj
}

interface TlsOptions {
  security?: string | null
  sni?: string | null
  fp?: string | null
  alpn?: string | null
  insecure?: boolean
  publicKey?: string | null
  shortId?: string | null
  fallbackSni?: string
}

function buildTls(o: TlsOptions): Record<string, unknown> | undefined {
  const security = (o.security || '').toLowerCase()
  if (security !== 'tls' && security !== 'reality' && security !== 'xtls') return undefined
  const tls: Record<string, unknown> = compact({
    enabled: true,
    server_name: o.sni || o.fallbackSni,
    insecure: o.insecure || undefined,
    alpn: list(o.alpn)
  })
  const fp = o.fp || (security === 'reality' ? 'chrome' : '')
  if (fp) tls.utls = { enabled: true, fingerprint: fp }
  if (security === 'reality') {
    if (!o.publicKey) throw new Error('REALITY link is missing pbk (public key)')
    tls.reality = compact({ enabled: true, public_key: o.publicKey, short_id: o.shortId || undefined })
  }
  return tls
}

interface TransportOptions {
  type?: string | null
  host?: string | null
  path?: string | null
  serviceName?: string | null
  headerType?: string | null
}

function buildTransport(o: TransportOptions): Record<string, unknown> | undefined {
  const type = (o.type || 'tcp').toLowerCase()
  switch (type) {
    case 'tcp':
    case 'raw':
    case '':
      // Xray's TCP "HTTP header" camouflage has no sing-box equivalent.
      if ((o.headerType || 'none').toLowerCase() === 'http') {
        throw new UnsupportedLinkError('TCP with HTTP header camouflage (headerType=http) is Xray-only, not supported by the sing-box core')
      }
      return undefined
    case 'ws': {
      let path = o.path || '/'
      const t: Record<string, unknown> = { type: 'ws' }
      // Xray-style early data: /path?ed=2048
      const m = path.match(/[?&]ed=(\d+)/)
      if (m) {
        t.max_early_data = Number(m[1])
        t.early_data_header_name = 'Sec-WebSocket-Protocol'
        path = path.replace(/[?&]ed=\d+/, '').replace(/\?$/, '') || '/'
      }
      t.path = path
      if (o.host) t.headers = { Host: o.host }
      return t
    }
    case 'grpc':
      return compact({ type: 'grpc', service_name: o.serviceName || o.path || undefined })
    case 'http':
    case 'h2':
      return compact({ type: 'http', host: list(o.host), path: o.path || undefined })
    case 'httpupgrade':
      return compact({ type: 'httpupgrade', host: o.host || undefined, path: o.path || undefined })
    default:
      throw new UnsupportedLinkError(`Transport "${type}" is not supported by the sing-box core`)
  }
}

function profile(protocol: Protocol, link: string, name: string, server: string, port: number, outbound: Outbound): ServerProfile {
  return {
    id: randomUUID(),
    name: name || `${server}:${port}`,
    protocol,
    server,
    port,
    link,
    outbound: normalizeOutbound(outbound)
  }
}

// ---------- protocols ----------

function parseVless(link: string): ServerProfile {
  const u = parseUrl(link)
  const p = u.params
  if (!u.user) throw new Error('VLESS link is missing the UUID')
  // Xray's post-quantum "VLESS Encryption" (encryption=mlkem768x25519plus...) is not in sing-box;
  // connecting without it just times out, so say so instead.
  const encryption = (p.get('encryption') || 'none').toLowerCase()
  if (encryption !== 'none') throw new UnsupportedLinkError(`VLESS Encryption ("${encryption.split('.')[0]}") is Xray-only, not supported by the sing-box core`)
  const outbound: Outbound = compact({
    type: 'vless' as const,
    server: u.host,
    server_port: u.port,
    uuid: u.user,
    flow: p.get('flow') || undefined,
    // Bridge's own mark on a server it made on Cloudflare, which passes no UDP (see cloudflare.ts).
    network: p.get('tcpOnly') === '1' ? 'tcp' : undefined,
    tls: buildTls({
      security: p.get('security'),
      sni: p.get('sni'),
      fp: p.get('fp'),
      alpn: p.get('alpn'),
      insecure: truthy(p.get('allowInsecure')) || truthy(p.get('insecure')),
      publicKey: p.get('pbk'),
      shortId: p.get('sid'),
      fallbackSni: p.get('host') || undefined
    }),
    transport: buildTransport({
      type: p.get('type'),
      host: p.get('host'),
      path: p.get('path'),
      serviceName: p.get('serviceName'),
      headerType: p.get('headerType')
    })
  })
  return profile('vless', link, u.name, u.host, u.port, outbound)
}

function parseVmess(link: string): ServerProfile {
  const raw = link.slice('vmess://'.length)
  let j: Record<string, unknown>
  try {
    j = JSON.parse(decodeBase64(raw))
  } catch {
    throw new Error('VMess link is not valid base64 JSON')
  }
  const s = (k: string): string => (j[k] === undefined || j[k] === null ? '' : String(j[k]))
  const server = s('add')
  const port = Number(s('port') || 443)
  if (!server || !s('id')) throw new Error('VMess link is missing address or id')
  const outbound: Outbound = compact({
    type: 'vmess' as const,
    server,
    server_port: port,
    uuid: s('id'),
    security: s('scy') || 'auto',
    alter_id: Number(s('aid') || 0),
    tls: buildTls({
      security: s('tls'),
      sni: s('sni'),
      fp: s('fp'),
      alpn: s('alpn'),
      insecure: truthy(s('allowInsecure')) || truthy(s('skip-cert-verify')),
      fallbackSni: s('host') || undefined
    }),
    transport: buildTransport({
      type: s('net'),
      host: s('host'),
      path: s('path'),
      serviceName: s('path'),
      headerType: s('type')
    })
  })
  return profile('vmess', link, s('ps'), server, port, outbound)
}

function parseTrojan(link: string): ServerProfile {
  const u = parseUrl(link)
  const p = u.params
  if (!u.user) throw new Error('Trojan link is missing the password')
  const outbound: Outbound = compact({
    type: 'trojan' as const,
    server: u.host,
    server_port: u.port,
    password: u.user,
    tls: buildTls({
      // Trojan is always TLS unless the link explicitly says otherwise.
      security: p.get('security') || 'tls',
      sni: p.get('sni') || p.get('peer'),
      fp: p.get('fp'),
      alpn: p.get('alpn'),
      insecure: truthy(p.get('allowInsecure')) || truthy(p.get('insecure')),
      publicKey: p.get('pbk'),
      shortId: p.get('sid'),
      fallbackSni: u.host
    }),
    transport: buildTransport({
      type: p.get('type'),
      host: p.get('host'),
      path: p.get('path'),
      serviceName: p.get('serviceName'),
      headerType: p.get('headerType')
    })
  })
  return profile('trojan', link, u.name, u.host, u.port, outbound)
}

function parseShadowsocks(link: string): ServerProfile {
  let rest = link.slice('ss://'.length)
  let name = ''
  const hashAt = rest.indexOf('#')
  if (hashAt >= 0) {
    name = safeDecode(rest.slice(hashAt + 1))
    rest = rest.slice(0, hashAt)
  }
  let query = ''
  const qAt = rest.indexOf('?')
  if (qAt >= 0) {
    query = rest.slice(qAt + 1)
    rest = rest.slice(0, qAt).replace(/\/$/, '')
  }
  // Legacy format: everything before # is base64(method:password@host:port)
  if (!rest.includes('@')) rest = decodeBase64(rest)

  const at = rest.lastIndexOf('@')
  if (at < 0) throw new Error('Shadowsocks link is malformed')
  let userinfo = rest.slice(0, at)
  const hostPort = rest.slice(at + 1)
  userinfo = safeDecode(userinfo)
  if (!userinfo.includes(':')) userinfo = decodeBase64(userinfo)
  const colon = userinfo.indexOf(':')
  const method = userinfo.slice(0, colon)
  const password = userinfo.slice(colon + 1)

  const hp = hostPort.match(/^\[?([^\]]+?)\]?:(\d+)$/)
  if (!hp || !method) throw new Error('Shadowsocks link is malformed')
  const server = hp[1]
  const port = Number(hp[2])

  const outbound: Outbound = { type: 'shadowsocks', server, server_port: port, method, password }
  const plugin = new URLSearchParams(query).get('plugin')
  if (plugin) {
    const [pluginName, ...opts] = plugin.split(';')
    const supported: Record<string, string> = { 'obfs-local': 'obfs-local', 'simple-obfs': 'obfs-local', 'v2ray-plugin': 'v2ray-plugin' }
    if (!supported[pluginName]) throw new UnsupportedLinkError(`Shadowsocks plugin "${pluginName}" is not supported`)
    outbound.plugin = supported[pluginName]
    outbound.plugin_opts = opts.join(';')
  }
  return profile('shadowsocks', link, name, server, port, outbound)
}

function parseHysteria2(link: string): ServerProfile {
  const u = parseUrl(link)
  const p = u.params
  const password = u.pass ? `${u.user}:${u.pass}` : u.user
  const outbound: Outbound = compact({
    type: 'hysteria2' as const,
    server: u.host,
    server_port: u.port,
    password: password || undefined,
    tls: compact({
      enabled: true,
      server_name: p.get('sni') || u.host,
      insecure: truthy(p.get('insecure')) || undefined,
      alpn: list(p.get('alpn')) || ['h3']
    })
  })
  const obfs = p.get('obfs')
  if (obfs && obfs !== 'none') {
    outbound.obfs = { type: obfs, password: p.get('obfs-password') || '' }
  }
  const mport = p.get('mport')
  if (mport) outbound.server_ports = mport.split(',').map((r) => r.replace('-', ':'))
  return profile('hysteria2', link, u.name, u.host, u.port, outbound)
}

function parseTuic(link: string): ServerProfile {
  const u = parseUrl(link)
  const p = u.params
  if (!u.user) throw new Error('TUIC link is missing the UUID')
  const outbound: Outbound = compact({
    type: 'tuic' as const,
    server: u.host,
    server_port: u.port,
    uuid: u.user,
    password: u.pass || undefined,
    congestion_control: p.get('congestion_control') || undefined,
    udp_relay_mode: p.get('udp_relay_mode') || undefined,
    tls: compact({
      enabled: true,
      server_name: p.get('sni') || u.host,
      insecure: truthy(p.get('allow_insecure')) || truthy(p.get('insecure')) || undefined,
      alpn: list(p.get('alpn')) || ['h3']
    })
  })
  return profile('tuic', link, u.name, u.host, u.port, outbound)
}

function parseSocks(link: string, scheme: string): ServerProfile {
  const u = parseUrl(link)
  let username = u.user
  let password = u.pass
  if (!password && username) {
    try {
      const decoded = decodeBase64(username)
      if (decoded.includes(':')) {
        username = decoded.split(':')[0]
        password = decoded.slice(decoded.indexOf(':') + 1)
      }
    } catch { /* plain username */ }
  }
  const outbound: Outbound = compact({
    type: 'socks' as const,
    server: u.host,
    server_port: u.port,
    version: scheme === 'socks4' ? '4' : '5',
    username: username || undefined,
    password: password || undefined
  })
  return profile('socks', link, u.name, u.host, u.port, outbound)
}

function parseHttpProxy(link: string, scheme: string): ServerProfile {
  const u = parseUrl(link)
  const p = u.params
  if (p.get('headers')) throw new UnsupportedLinkError('HTTP proxy with custom headers is Xray-only, not supported by the sing-box core')
  const security = (p.get('security') || (scheme === 'https' ? 'tls' : 'none')).toLowerCase()
  const outbound: Outbound = compact({
    type: 'http' as const,
    server: u.host,
    server_port: u.port,
    username: u.user || undefined,
    password: u.pass || undefined,
    tls:
      security === 'tls' || security === 'xtls'
        ? compact({
            enabled: true,
            server_name: p.get('sni') || u.host,
            insecure: truthy(p.get('allowInsecure')) || truthy(p.get('insecure')) || undefined,
            alpn: list(p.get('alpn'))
          })
        : undefined
  })
  return profile('http', link, u.name, u.host, u.port, outbound)
}

/** policy://id1,id2?mode=leastPing&url=…&interval=…&tolerance=…#Name and proxychain://id1,id2#Name (Android form). */
function parseGroup(link: string, kind: 'policy' | 'proxychain'): ServerProfile {
  const rest = link.slice(link.indexOf('://') + 3)
  const hashAt = rest.indexOf('#')
  const name = hashAt >= 0 ? safeDecode(rest.slice(hashAt + 1)) : ''
  const body = hashAt >= 0 ? rest.slice(0, hashAt) : rest
  const [membersPart, qs] = body.split('?')
  const members = membersPart.split(',').map((x) => x.trim()).filter(Boolean)
  if (members.length < 2) throw new Error(kind === 'policy' ? 'Policy group needs at least two members' : 'Proxy Chain needs at least two members')
  const q = new URLSearchParams(qs || '')
  return {
    id: randomUUID(),
    name: name || (kind === 'policy' ? 'Policy group' : 'Proxy Chain'),
    protocol: kind,
    server: kind === 'policy' ? 'Policy group' : 'Proxy Chain',
    port: 0,
    link,
    outbound: { type: kind },
    group: {
      kind,
      members,
      mode: q.get('mode') || undefined,
      testUrl: q.get('url') || undefined,
      interval: Number(q.get('interval')) || undefined,
      tolerance: Number(q.get('tolerance')) || undefined
    }
  }
}

/** custom://<base64 JSON>#Name — an Xray outbound, a sing-box outbound, or a full config. */
function parseCustom(link: string): ServerProfile {
  const raw = link.slice('custom://'.length).split('#')[0]
  let text: string
  try {
    text = decodeBase64(raw)
  } catch {
    throw new Error('Custom outbound is not valid base64 JSON')
  }
  let root: Record<string, unknown>
  try {
    root = JSON.parse(text) as Record<string, unknown>
  } catch {
    throw new Error('Custom outbound is not valid JSON')
  }
  const outbound = extractCustomOutbound(root)
  if (!outbound) throw new Error('Custom JSON has no usable proxy outbound')
  const { name } = describeLink(link)
  if (typeof outbound.protocol === 'string') {
    if (['freedom', 'blackhole', 'dns', 'loopback'].includes(outbound.protocol)) throw new Error(`Custom outbound protocol "${outbound.protocol}" is not a proxy server`)
    const { host, port } = xrayServer(outbound as XrayOutbound)
    return {
      id: randomUUID(), name: name || 'Custom outbound', protocol: 'custom', server: host || 'custom', port, link,
      outbound: { type: 'custom', server: host, server_port: port },
      engine: 'xray', xray: outbound, xrayOnly: true
    }
  }
  if (typeof outbound.type === 'string') {
    if (['selector', 'urltest', 'direct', 'block', 'dns'].includes(outbound.type)) throw new Error(`Custom outbound type "${outbound.type}" cannot be a server profile`)
    const peers = outbound.peers as { address?: string; port?: number }[] | undefined
    const host = String(outbound.server ?? peers?.[0]?.address ?? '')
    const port = Number(outbound.server_port ?? peers?.[0]?.port ?? 0)
    const clean = { ...outbound } as Outbound
    delete (clean as Record<string, unknown>).tag
    delete (clean as Record<string, unknown>).detour
    return {
      id: randomUUID(), name: name || 'Custom outbound', protocol: 'custom', server: host || 'custom', port, link,
      outbound: clean
    }
  }
  throw new Error('Custom outbound needs protocol (Xray) or type (sing-box)')
}

function extractCustomOutbound(root: Record<string, unknown>): Record<string, unknown> | undefined {
  if (typeof root.protocol === 'string' || typeof root.type === 'string') {
    const o = { ...root }
    delete o.tag
    return o
  }
  const outbounds = root.outbounds as Record<string, unknown>[] | undefined
  if (!Array.isArray(outbounds)) return undefined
  for (const o of outbounds) {
    const protocol = String(o.protocol ?? '')
    const type = String(o.type ?? '')
    if (['freedom', 'blackhole', 'dns', 'loopback'].includes(protocol)) continue
    if (['direct', 'block', 'dns', 'selector', 'urltest'].includes(type)) continue
    if (protocol || type) {
      const clean = { ...o }
      delete clean.tag
      return clean
    }
  }
  return undefined
}
