// Creates/edits manual PattNG-style profiles from editor fields. Every type
// becomes a real server profile through the ordinary link parser (or, for
// Aether, a saved Free WARP config), so connecting, testing, chaining and
// deleting all work exactly like an imported config.
import { encodeManualLink, type ManualType } from '../shared/manual'
import type { ServerProfile, WarpMethod } from '../shared/types'
import { parseLink } from './parser'
import { applyWarpConfigPatch, isWarp, newWarpServer } from './warp'

/** Servers that may be Policy/Proxy Chain members: ordinary configs, never groups or built-in ways. */
export function isGroupMember(s: ServerProfile): boolean {
  return !s.group && !s.way && !s.firefox && s.engine !== 'aether' && s.protocol !== 'chain' && s.protocol !== 'emergency'
}

export function createManualServer(
  type: ManualType,
  fields: Record<string, string>,
  allServers: ServerProfile[],
  existing?: ServerProfile
): ServerProfile {
  const clean: Record<string, string> = {}
  for (const [k, v] of Object.entries(fields ?? {})) clean[k] = String(v ?? '')
  let server: ServerProfile
  if (type === 'aether') {
    server = existing && isWarp(existing) ? { ...existing } : { ...newWarpServer(), warp: { method: 'h3', peer: '[2606:4700:103::1]:443' } }
    const psiphon = clean.psiphon && clean.psiphon !== 'off' ? clean.psiphon : undefined
    applyWarpConfigPatch(server, {
      name: clean.remarks?.trim() || 'Aether',
      peer: clean.peer?.trim() || '[2606:4700:103::1]:443',
      method: (clean.method || 'h3') as WarpMethod,
      sni: clean.sni?.trim() || undefined,
      scan: (clean.scan || undefined) as never,
      ipVersion: (clean.ipVersion || undefined) as never,
      psiphon,
      fingerprint: clean.fingerprint?.trim() || undefined,
      dialMode: clean.dialMode && clean.dialMode !== 'default' ? clean.dialMode : undefined,
      opener: (clean.opener && clean.opener !== 'auto' ? clean.opener : undefined) as never,
      obfuscation: clean.obfuscation?.trim() || undefined,
      exitNode: clean.exitNode?.trim() || undefined,
      exitDialMode: clean.exitDialMode && clean.exitDialMode !== 'default' ? clean.exitDialMode : undefined,
      tor: clean.tor && clean.tor !== 'off' ? clean.tor : undefined,
      mtu: Number(clean.mtu) || undefined,
      quickReconnect: clean.quickReconnect === 'true' ? true : clean.quickReconnect === 'false' ? false : undefined,
      profileIdentity: clean.profileIdentity?.trim() || undefined
    })
  } else {
    if (type === 'policy' || type === 'proxychain') {
      const members = (clean.members || '').split(',').map((x) => x.trim()).filter(Boolean)
      if (members.length < 2) throw new Error(type === 'policy' ? 'Policy group needs at least two members' : 'Proxy Chain needs at least two members')
      if (new Set(members).size !== members.length) throw new Error('A member is chosen twice')
      for (const id of members) {
        if (existing && id === existing.id) throw new Error('A group cannot contain itself')
        const member = allServers.find((s) => s.id === id)
        if (!member) throw new Error('One chosen member no longer exists; pick the members again')
        if (!isGroupMember(member)) throw new Error(`"${member.name}" cannot be a group member (groups and built-in ways cannot be nested)`)
      }
      clean.members = members.join(',')
    }
    server = parseLink(encodeManualLink(type, clean))
  }
  server.manualFields = clean
  if (existing) {
    server.id = existing.id
    // Editing detaches a subscription copy into a manual config (like Android);
    // the next subscription update brings its own copy back.
    server.subscriptionId = undefined
    server.latency = undefined
    if (existing.warp?.seeded && server.warp) server.warp = { ...server.warp, seeded: true }
    if (existing.warp?.shared && server.warp) server.warp = { ...server.warp, shared: true }
  }
  return server
}

/** Resolves a group's members from the full list; throws a plain reason when one is gone or unusable. */
export function resolveGroup(server: ServerProfile, allServers: ServerProfile[]): ServerProfile {
  if (!server.group) return server
  const members = server.group.members.map((id) => {
    const member = allServers.find((s) => s.id === id)
    if (!member) throw new Error(`"${server.name}" has a member that was deleted; edit the group and pick its members again`)
    if (!isGroupMember(member)) throw new Error(`"${member.name}" cannot run inside "${server.name}"`)
    return member
  })
  if (members.length < 2) throw new Error(`"${server.name}" needs at least two members`)
  return { ...server, groupMembers: members }
}
