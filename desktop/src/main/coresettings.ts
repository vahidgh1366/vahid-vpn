// Global PattNG core settings applied to a server before it runs: Allow
// insecure, Mux and Fragment/finalmask. Only what the bundled cores really
// execute is applied (Xray mux/finalmask, TLS insecure on both cores); the
// rest of the PattNG keys stay stored and labelled in Settings.
import { pattngBool, pattngValue } from '../shared/pattng'
import type { ServerProfile, Settings } from '../shared/types'

type Json = Record<string, any>

/** Returns a copy of `server` with the global core settings applied. Group members are transformed too. */
export function withCoreSettings(server: ServerProfile, settings: Settings | undefined): ServerProfile {
  if (!settings) return server
  const out: ServerProfile = { ...server }
  if (out.groupMembers) out.groupMembers = out.groupMembers.map((m) => withCoreSettings(m, settings))
  const insecure = pattngBool(settings, 'allowInsecure')
  const mux = pattngBool(settings, 'mux')
  const fragment = pattngBool(settings, 'fragment')
  const finalMaskRaw = pattngValue(settings, 'finalMask').trim()
  if (!insecure && !mux && !fragment && !finalMaskRaw) return out

  if (insecure && !out.xrayOnly) {
    const outbound = structuredClone(out.outbound) as Json
    if (outbound.tls?.enabled) {
      outbound.tls.insecure = true
      out.outbound = outbound as ServerProfile['outbound']
    }
  }
  if (out.xray) {
    const xray = structuredClone(out.xray) as Json
    if (insecure && xray.streamSettings?.security === 'tls') {
      xray.streamSettings.tlsSettings = { ...xray.streamSettings.tlsSettings, allowInsecure: true }
    }
    if (mux && !xray.mux) {
      xray.mux = {
        enabled: true,
        concurrency: Number(pattngValue(settings, 'muxConcurrency')) || 8,
        xudpConcurrency: Number(pattngValue(settings, 'xudpConcurrency')) || 16
      }
    }
    let mask: unknown
    if (finalMaskRaw) {
      try {
        mask = JSON.parse(finalMaskRaw)
      } catch {
        throw new Error('Global finalmask is not valid JSON (Settings → PattNG → Mux)')
      }
    } else if (fragment) {
      mask = {
        tcp: [{ type: 'fragment', settings: { packets: 'tlshello', length: pattngValue(settings, 'fragmentLength') || '10-20', delay: pattngValue(settings, 'fragmentDelay') || '10-20' } }]
      }
    }
    if (mask && typeof mask === 'object') {
      xray.streamSettings = { ...xray.streamSettings, finalmask: mask }
      // A finalmask config only Xray can run: keep it on Xray.
      if (out.engine !== 'aether') out.engine = 'xray'
    }
    out.xray = xray
  }
  return out
}
