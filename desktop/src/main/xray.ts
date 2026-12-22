// Xray-core support (written for Xray 26.x).
// sing-box stays in charge of TUN, per-app routing, DNS and health checks. Configs
// that only Xray understands (xhttp, VLESS Encryption, TCP HTTP camouflage...) run in
// a local xray.exe, and sing-box's "proxy" outbound becomes a SOCKS hop into it:
//   app -> TUN -> sing-box (rules) -> socks 127.0.0.1 -> xray.exe -> VPN server
import { decodeBase64 } from './parser'

export type XrayOutbound = Record<string, any>

class XrayLinkError extends Error {}

function truthy(v: string | null | undefined): boolean {
  return v === '1' || v === 'true'
}

function list(v: string | null | undefined): string[] | undefined {
  const items = (v || '').split(',').map((s) => s.trim()).filter(Boolean)
  return items.length ? items : undefined
}

function clean<T extends Record<string, any>>(o: T): T {
  for (const k of Object.keys(o)) if (o[k] === undefined || o[k] === '' || o[k] === null) delete o[k]
  return o
}

interface StreamParams {
  type?: string | null
  security?: string | null
  sni?: string | null
  fp?: string | null
  alpn?: string | null
  insecure?: boolean
  pbk?: string | null
  sid?: string | null
  spx?: string | null
  pqv?: string | null
  host?: string | null
  path?: string | null
  mode?: string | null
  extra?: string | null
  serviceName?: string | null
  authority?: string | null
  headerType?: string | null
  seed?: string | null
}

/** Builds Xray streamSettings from share-link style parameters. */
function buildStream(p: StreamParams): Record<string, any> {
  const type = (p.type || 'raw').toLowerCase()
  const stream: Record<string, any> = {}
  switch (type) {
    case 'raw':
    case 'tcp':
    case '':
      stream.method = 'raw'
      if ((p.headerType || '').toLowerCase() === 'http') {
        stream.rawSettings = {
          header: { type: 'http', request: clean({ path: list(p.path) || ['/'], headers: p.host ? { Host: list(p.host) } : undefined }) }
        }
      }
      break
    case 'xhttp':
    case 'splithttp': {
      stream.method = 'xhttp'
      const xhttp: Record<string, any> = clean({ host: p.host || undefined, path: p.path || '/', mode: p.mode || 'auto' })
      if (p.extra) {
        try {
          xhttp.extra = JSON.parse(p.extra)
        } catch {
          // Ignore a malformed "extra"; the basic settings still work.
        }
      }
      stream.xhttpSettings = xhttp
      break
    }
    case 'ws':
    case 'websocket':
      stream.method = 'websocket'
      stream.wsSettings = clean({ path: p.path || '/', host: p.host || undefined })
      break
    case 'httpupgrade':
      stream.method = 'httpupgrade'
      stream.httpupgradeSettings = clean({ path: p.path || '/', host: p.host || undefined })
      break
    case 'grpc':
      stream.method = 'grpc'
      stream.grpcSettings = clean({ serviceName: p.serviceName || p.path || undefined, authority: p.authority || undefined, multiMode: p.mode === 'multi' || undefined })
      break
    case 'kcp':
    case 'mkcp':
      stream.method = 'mkcp'
      stream.kcpSettings = clean({ seed: p.seed || undefined })
      break
    case 'http':
    case 'h2':
      stream.method = 'http'
      stream.httpSettings = clean({ host: list(p.host), path: p.path || undefined })
      break
    case 'masque':
      stream.method = 'masque'
      stream.masqueSettings = clean({ host: p.host || undefined, path: p.path || undefined })
      break
    default:
      throw new XrayLinkError(`Transport "${type}" is not supported`)
  }

  const security = (p.security || 'none').toLowerCase()
  if (security === 'tls') {
    stream.security = 'tls'
    stream.tlsSettings = clean({
      serverName: p.sni || p.host || undefined,
      fingerprint: p.fp || 'chrome',
      alpn: list(p.alpn),
      allowInsecure: p.insecure || undefined
    })
  } else if (security === 'reality') {
    if (!p.pbk) throw new XrayLinkError('REALITY link is missing pbk (public key)')
    stream.security = 'reality'
    stream.realitySettings = clean({
      serverName: p.sni || undefined,
      // REALITY needs uTLS, so Xray's "unsafe" (plain Go TLS) is not allowed here.
      fingerprint: p.fp && p.fp !== 'unsafe' ? p.fp : 'chrome',
      password: p.pbk,
      shortId: p.sid || undefined,
      spiderX: p.spx || undefined,
      mldsa65Verify: p.pqv || undefined
    })
  }
  return stream
}

function urlParts(link: string) {
  const url = new URL('http' + link.slice(link.indexOf('://')))
  return {
    user: decodeURIComponent(url.username),
    pass: decodeURIComponent(url.password),
    host: url.hostname.replace(/^\[|\]$/g, ''),
    port: Number(url.port || 443),
    params: url.searchParams
  }
}

function streamFromParams(params: URLSearchParams, defaults: Partial<StreamParams> = {}): Record<string, any> {
  const g = (k: string) => params.get(k)
  const stream = baseStream(g, defaults)
  try {
    // Xray's own share links carry finalmask (fragmenting, for example) as JSON in "fm".
    const mask = JSON.parse(g('fm') || 'null')
    if (mask && typeof mask === 'object') stream.finalmask = mask
  } catch {
    // Ignore a malformed "fm"; the basic settings still work.
  }
  return stream
}

function baseStream(g: (k: string) => string | null, defaults: Partial<StreamParams>): Record<string, any> {
  return buildStream({
    type: g('type'),
    security: g('security') ?? defaults.security,
    sni: g('sni') || g('peer'),
    fp: g('fp'),
    alpn: g('alpn'),
    insecure: truthy(g('allowInsecure')) || truthy(g('insecure')),
    pbk: g('pbk'),
    sid: g('sid'),
    spx: g('spx'),
    pqv: g('pqv'),
    host: g('host'),
    path: g('path'),
    mode: g('mode'),
    extra: g('extra'),
    serviceName: g('serviceName'),
    authority: g('authority'),
    headerType: g('headerType'),
    seed: g('seed')
  })
}

/** Converts a share link into an Xray outbound (without tag). Throws if Xray can't run it. */
export function linkToXray(link: string): XrayOutbound {
  const scheme = link.slice(0, link.indexOf('://')).toLowerCase()
  switch (scheme) {
    case 'vless': {
      const u = urlParts(link)
      if (!u.user) throw new XrayLinkError('VLESS link is missing the UUID')
      const encryption = u.params.get('encryption') || 'none'
      const stream = streamFromParams(u.params)
      return {
        protocol: 'vless',
        settings: clean({ address: u.host, port: u.port, id: u.user, encryption, flow: u.params.get('flow') || undefined }),
        streamSettings: stream
      }
    }
    case 'trojan': {
      const u = urlParts(link)
      if (!u.user) throw new XrayLinkError('Trojan link is missing the password')
      return {
        protocol: 'trojan',
        settings: { address: u.host, port: u.port, password: u.user },
        streamSettings: streamFromParams(u.params, { security: 'tls' })
      }
    }
    case 'vmess': {
      const j = JSON.parse(decodeBase64(link.slice('vmess://'.length))) as Record<string, unknown>
      const s = (k: string) => (j[k] === undefined || j[k] === null ? '' : String(j[k]))
      if (!s('add') || !s('id')) throw new XrayLinkError('VMess link is missing address or id')
      return {
        protocol: 'vmess',
        settings: { address: s('add'), port: Number(s('port') || 443), id: s('id'), security: s('scy') || 'auto' },
        streamSettings: buildStream({
          type: s('net'),
          security: s('tls'),
          sni: s('sni'),
          fp: s('fp'),
          alpn: s('alpn'),
          host: s('host'),
          path: s('path'),
          serviceName: s('path'),
          headerType: s('type'),
          mode: s('mode')
        })
      }
    }
    case 'ss': {
      const u = urlParts(link)
      let userinfo = u.user
      if (!userinfo.includes(':')) {
        try { userinfo = decodeBase64(userinfo) } catch { /* keep */ }
      }
      const method = userinfo.split(':')[0]
      const password = userinfo.slice(userinfo.indexOf(':') + 1)
      if (!method || !password) throw new XrayLinkError('The Shadowsocks link is missing method or password')
      return withMux({ protocol: 'shadowsocks', settings: { address: u.host, port: u.port, method, password }, streamSettings: streamFromParams(u.params) }, u.params)
    }
    case 'socks':
    case 'socks4':
    case 'socks5': {
      const u = urlParts(link)
      let user = u.user
      let pass = u.pass
      if (!pass && user) {
        try {
          const decoded = decodeBase64(user)
          if (decoded.includes(':')) { user = decoded.split(':')[0]; pass = decoded.slice(decoded.indexOf(':') + 1) }
        } catch { /* plain username */ }
      }
      return withMux({ protocol: 'socks', settings: clean({ address: u.host, port: u.port, user: user || undefined, pass: pass || undefined }), streamSettings: streamFromParams(u.params) }, u.params)
    }
    case 'http':
    case 'https': {
      const u = urlParts(link)
      const settings: Record<string, any> = clean({ address: u.host, port: u.port, user: u.user || undefined, pass: u.pass || undefined })
      const headers = u.params.get('headers')
      if (headers) {
        try { settings.headers = JSON.parse(headers) } catch { throw new XrayLinkError('HTTP headers must be a JSON object') }
      }
      return withMux({ protocol: 'http', settings, streamSettings: streamFromParams(u.params, { security: scheme === 'https' ? 'tls' : 'none' }) }, u.params)
    }
    case 'wireguard': {
      const u = urlParts(link)
      const publicKey = u.params.get('publickey') || u.params.get('publicKey')
      if (!publicKey) throw new XrayLinkError('The WireGuard link is missing publickey')
      if (!u.user) throw new XrayLinkError('The WireGuard link is missing the private key')
      const host = u.host.includes(':') ? `[${u.host}]` : u.host
      const peer: Record<string, any> = clean({
        endpoint: `${host}:${u.port}`,
        publicKey,
        preSharedKey: u.params.get('presharedkey') || u.params.get('preSharedKey') || undefined,
        allowedIPs: list(u.params.get('allowedips') || u.params.get('allowed_ips')) || ['0.0.0.0/0', '::/0'],
        keepAlive: Number(u.params.get('persistentkeepalive') || u.params.get('keepalive')) || undefined
      })
      const settings: Record<string, any> = {
        secretKey: u.user,
        address: list(u.params.get('address')) || ['172.16.0.2/32'],
        peers: [peer]
      }
      const mtu = Number(u.params.get('mtu'))
      if (mtu) settings.mtu = mtu
      const reserved = (list(u.params.get('reserved')) || []).map(Number).filter((n) => Number.isInteger(n))
      if (reserved.length) settings.reserved = reserved
      return withMux({ protocol: 'wireguard', settings, streamSettings: streamFromParams(u.params) }, u.params)
    }
    case 'masque': {
      const u = urlParts(link)
      const settings: Record<string, any> = clean({
        address: u.host,
        port: u.port,
        remoteDNS: list(u.params.get('dns')),
        user: u.params.get('username') || undefined,
        pass: u.params.get('password') || undefined
      })
      const stream = streamFromParams(u.params, { security: 'tls', type: 'masque' })
      stream.method = 'masque'
      const masque: Record<string, any> = clean({ host: u.params.get('host') || undefined, path: u.params.get('path') || undefined })
      const headers = u.params.get('headers')
      if (headers) {
        try { masque.headers = JSON.parse(headers) } catch { throw new XrayLinkError('MASQUE headers must be a JSON object') }
      }
      const privateKey = u.user
      const publicKey = u.params.get('publickey') || u.params.get('publicKey')
      if (privateKey || publicKey) {
        if (!privateKey || !publicKey) throw new XrayLinkError('WARP MASQUE needs both private and public keys')
        masque.warp = {
          privateKey,
          publicKey,
          address: list(u.params.get('address')) || ['172.16.0.2/32', '2606:4700:110::2/128']
        }
      }
      stream.masqueSettings = masque
      // ECH: pass through where the bundled Xray understands it (tlsSettings.echConfigList).
      const ech = u.params.get('echConfigList')
      if (ech && stream.tlsSettings) stream.tlsSettings.echConfigList = ech
      const pinned = u.params.get('pcs')
      if (pinned && stream.tlsSettings) stream.tlsSettings.pinnedPeerCertificateChainSha256 = [pinned]
      const vcn = u.params.get('vcn')
      if (vcn && stream.tlsSettings) stream.tlsSettings.verifyPeerCertificateByName = vcn
      return withMux({ protocol: 'masque', settings, streamSettings: stream }, u.params)
    }
    default:
      throw new XrayLinkError(`${scheme}:// links are not handled by the Xray core in Bridge`)
  }
}

/** Xray Mux from link params (mux=1, muxConcurrency, xudpConcurrency). */
function withMux(outbound: XrayOutbound, params: URLSearchParams): XrayOutbound {
  if (params.get('mux') === '1' || params.get('mux') === 'true') {
    outbound.mux = clean({
      enabled: true,
      concurrency: Number(params.get('muxConcurrency')) || undefined,
      xudpConcurrency: Number(params.get('xudpConcurrency')) || undefined
    })
  }
  return outbound
}

/** The VPN server address an Xray outbound connects to. */
export function xrayServer(o: XrayOutbound): { host: string; port: number } {
  if (o.protocol === 'wireguard') {
    const endpoint = String(o.settings?.peers?.[0]?.endpoint ?? '')
    const m = /^\[([^\]]+)\]:(\d+)$/.exec(endpoint) ?? /^([^:]+):(\d+)$/.exec(endpoint)
    return m ? { host: m[1], port: Number(m[2]) } : { host: '', port: 0 }
  }
  return { host: String(o.settings?.address ?? ''), port: Number(o.settings?.port ?? 0) }
}

/** Like withServerIp() for sing-box: dial the resolved IP, keep the domain for SNI / Host. */
export function xrayWithServerIp(o: XrayOutbound, ip: string): XrayOutbound {
  if (o.protocol === 'wireguard') {
    // WireGuard has no SNI/Host to keep: dial the resolved IP in the peer endpoint.
    const out = structuredClone(o)
    for (const peer of out.settings?.peers ?? []) {
      const m = /^\[([^\]]+)\]:(\d+)$/.exec(String(peer.endpoint ?? '')) ?? /^([^:]+):(\d+)$/.exec(String(peer.endpoint ?? ''))
      if (m && m[1] !== ip) peer.endpoint = ip.includes(':') ? `[${ip}]:${m[2]}` : `${ip}:${m[2]}`
    }
    return out
  }
  const host = o.settings?.address
  if (typeof host !== 'string' || host === ip) return o
  const out = structuredClone(o)
  out.settings.address = ip
  const st = out.streamSettings || {}
  if (st.security === 'tls') st.tlsSettings = { serverName: host, ...st.tlsSettings }
  keepHost(st, host)
  return out
}

/** Keeps the server's name in the HTTP Host of ws / httpupgrade / xhttp once Xray dials another address. */
function keepHost(st: Record<string, any>, host: string): void {
  for (const key of ['wsSettings', 'httpupgradeSettings', 'xhttpSettings']) {
    if (st[key] && !st[key].host) st[key].host = host
  }
}

/**
 * Plain VLESS / Trojan: no TLS, no REALITY and no VLESS Encryption. Xray 26 only dials these
 * to a private address, so Bridge points them at a local relay inside the same Xray instead
 * (see buildXrayConfig). The traffic is the same; only the hop to the server changes.
 */
export function needsRelay(o: XrayOutbound): boolean {
  if (o.streamSettings?.security) return false
  if (o.protocol === 'vless') return (o.settings?.encryption || 'none') === 'none'
  return o.protocol === 'trojan'
}

/**
 * One local SOCKS port per outbound; each inbound is routed to its own outbound.
 * `bindInterface` (the real Wi-Fi / Ethernet adapter) makes Xray's connection to the VPN
 * server skip Bridge's TUN. Without it every packet went through TUN twice (app -> TUN ->
 * sing-box -> Xray -> TUN again -> sing-box -> internet), which cost a lot of speed.
 * An entry with `relayPort` (see needsRelay) dials 127.0.0.1:relayPort, where a
 * dokodemo-door inbound forwards the bytes unchanged to the real server.
 */
export function buildXrayConfig(
  entries: { port: number; outbound: XrayOutbound; relayPort?: number }[],
  logLevel = 'warning',
  bindInterface?: string
): Record<string, any> {
  const bind = (o: Record<string, any>) =>
    bindInterface ? { ...o, streamSettings: { ...o.streamSettings, sockopt: { ...o.streamSettings?.sockopt, interface: bindInterface } } } : o
  const inbounds: Record<string, any>[] = []
  const outbounds: Record<string, any>[] = []
  const rules: Record<string, any>[] = []
  entries.forEach((e, i) => {
    inbounds.push({ tag: `in-${i}`, listen: '127.0.0.1', port: e.port, protocol: 'socks', settings: { auth: 'noauth', udp: true } })
    rules.push({ inboundTag: [`in-${i}`], outboundTag: `out-${i}` })
    const o = structuredClone(e.outbound)
    if (!e.relayPort) {
      outbounds.push({ ...bind(o), tag: `out-${i}` })
      return
    }
    const { host, port } = xrayServer(o)
    o.settings.address = '127.0.0.1'
    o.settings.port = e.relayPort
    keepHost((o.streamSettings ??= {}), host)
    outbounds.push({ ...o, tag: `out-${i}` })
    inbounds.push({ tag: `relay-in-${i}`, listen: '127.0.0.1', port: e.relayPort, protocol: 'dokodemo-door', settings: { address: host, port, network: 'tcp,udp' } })
    outbounds.push(bind({ tag: `relay-out-${i}`, protocol: 'freedom' }))
    rules.push({ inboundTag: [`relay-in-${i}`], outboundTag: `relay-out-${i}` })
  })
  return { log: { loglevel: logLevel }, inbounds, outbounds, routing: { rules } }
}
