// Corporate WireGuard: imports a standard WireGuard .conf ([Interface] + [Peer])
// as a server Bridge runs through the Xray core's wireguard outbound, so it can be
// used alone, tested, kept ready next to other servers, and used as the outer hop
// of a chain. The private key is stored only in that outbound, like every other
// config's credentials; the profile's `link` is a hash, never the file itself.
import { createHash, randomUUID } from 'node:crypto'
import type { ServerProfile } from '../shared/types'

interface Section {
  name: string
  values: Map<string, string[]>
}

function sections(text: string): Section[] {
  const out: Section[] = []
  let current: Section | undefined
  for (const raw of text.split(/\r?\n/)) {
    const line = raw.replace(/\s*[#;].*$/, '').trim()
    if (!line) continue
    const head = /^\[([^\]]+)\]$/.exec(line)
    if (head) {
      current = { name: head[1].trim().toLowerCase(), values: new Map() }
      out.push(current)
      continue
    }
    const eq = line.indexOf('=')
    if (!current || eq < 0) throw new Error('WireGuard config: expected [Interface] and [Peer] sections with Key = Value lines')
    const key = line.slice(0, eq).trim().toLowerCase()
    const value = line.slice(eq + 1).trim()
    current.values.set(key, [...(current.values.get(key) ?? []), value])
  }
  return out
}

const one = (s: Section, key: string): string | undefined => s.values.get(key)?.[0]?.trim() || undefined
const list = (v: string | undefined): string[] =>
  (v ?? '')
    .split(',')
    .map((x) => x.trim())
    .filter(Boolean)

function checkKey(value: string | undefined, what: string): string {
  if (!value) throw new Error(`WireGuard config: missing ${what}`)
  let bytes: Buffer
  try {
    bytes = Buffer.from(value, 'base64')
  } catch {
    bytes = Buffer.alloc(0)
  }
  if (bytes.length !== 32) throw new Error(`WireGuard config: ${what} is not a WireGuard key (32 bytes, base64)`)
  return value
}

function checkCidr(value: string, what: string): string {
  const m = /^(.+)\/(\d{1,3})$/.exec(value)
  if (!m) throw new Error(`WireGuard config: ${what} "${value}" needs a prefix like /32 or /0`)
  const bits = Number(m[2])
  const v6 = m[1].includes(':')
  if (bits > (v6 ? 128 : 32)) throw new Error(`WireGuard config: ${what} "${value}" has an impossible prefix`)
  return value
}

function endpointParts(endpoint: string): { host: string; port: number } {
  const m = /^\[([^\]]+)\]:(\d+)$/.exec(endpoint) ?? /^([^:]+):(\d+)$/.exec(endpoint)
  if (!m) throw new Error(`WireGuard config: Endpoint "${endpoint}" should look like host:port`)
  const port = Number(m[2])
  if (!m[1] || port < 1 || port > 65535) throw new Error(`WireGuard config: Endpoint "${endpoint}" should look like host:port`)
  return { host: m[1], port }
}

export function looksLikeWireGuard(text: string): boolean {
  return /\[interface\]/i.test(text) && /\[peer\]/i.test(text) && /privatekey\s*=/i.test(text)
}

/** Parses a WireGuard .conf into a server profile. Throws with a plain reason when it can't be used. */
export function parseWireGuardConfig(text: string, name?: string): ServerProfile {
  const all = sections(text)
  const iface = all.find((s) => s.name === 'interface')
  const peers = all.filter((s) => s.name === 'peer')
  if (!iface) throw new Error('WireGuard config: missing [Interface]')
  if (!peers.length) throw new Error('WireGuard config: missing [Peer]')
  const privateKey = checkKey(one(iface, 'privatekey'), 'Interface PrivateKey')
  const address = list(one(iface, 'address')).map((a) => checkCidr(a, 'Address'))
  if (!address.length) throw new Error('WireGuard config: missing Interface Address')
  const dns = list(one(iface, 'dns'))
  const mtuRaw = one(iface, 'mtu')
  const mtu = mtuRaw === undefined ? undefined : Number(mtuRaw)
  if (mtu !== undefined && (!Number.isInteger(mtu) || mtu < 576 || mtu > 9000)) throw new Error('WireGuard config: MTU should be between 576 and 9000')

  const xrayPeers = peers.map((peer) => {
    const endpoint = one(peer, 'endpoint')
    if (!endpoint) throw new Error('WireGuard config: a [Peer] is missing its Endpoint')
    endpointParts(endpoint)
    const allowedIps = list(one(peer, 'allowedips')).map((a) => checkCidr(a, 'AllowedIPs'))
    if (!allowedIps.length) throw new Error('WireGuard config: a [Peer] is missing AllowedIPs')
    const keepAliveRaw = one(peer, 'persistentkeepalive')
    const keepAlive = keepAliveRaw === undefined ? undefined : Number(keepAliveRaw)
    if (keepAlive !== undefined && (!Number.isInteger(keepAlive) || keepAlive < 0 || keepAlive > 3600)) throw new Error('WireGuard config: PersistentKeepalive should be seconds, 0 to 3600')
    return {
      publicKey: checkKey(one(peer, 'publickey'), 'Peer PublicKey'),
      ...(one(peer, 'presharedkey') ? { preSharedKey: checkKey(one(peer, 'presharedkey'), 'Peer PresharedKey') } : {}),
      endpoint,
      allowedIPs: allowedIps,
      ...(keepAlive ? { keepAlive } : {})
    }
  })
  const { host, port } = endpointParts(xrayPeers[0].endpoint)
  const allowedIps = [...new Set(xrayPeers.flatMap((p) => p.allowedIPs))]
  const keepAlive = xrayPeers.find((p) => p.keepAlive)?.keepAlive
  // Identity for de-duplication without storing the file (and its private key) twice.
  const link = 'wireguard://' + createHash('sha256').update(text.replace(/\s+/g, '')).digest('hex')
  return {
    id: randomUUID(),
    name: name?.trim() || `WireGuard ${host}`,
    protocol: 'wireguard',
    server: host,
    port,
    link,
    // Placeholder: sing-box gets a SOCKS hop into Xray, which runs the tunnel.
    outbound: { type: 'wireguard', server: host, server_port: port },
    engine: 'xray',
    xrayOnly: true,
    xray: {
      protocol: 'wireguard',
      settings: {
        secretKey: privateKey,
        address,
        peers: xrayPeers,
        ...(mtu ? { mtu } : {}),
        ...(dns.length ? { dns: dns[0] } : {})
      }
    },
    wireguard: { address, allowedIps, dns: dns.length ? dns : undefined, mtu, keepAlive, peers: peers.length }
  }
}
