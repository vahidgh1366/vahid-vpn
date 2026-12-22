// Guard for `npm run dist:mac`: refuses to package a macOS app without real
// darwin cores. There are NO macOS builds of the bundled cores in this repo
// (scripts/fetch-cores.mjs only fetches win/linux/win32), so today this fails
// honestly instead of shipping an Electron shell carrying Linux binaries.
// See docs/MACOS.md for the per-core state and exact remaining steps.
import { existsSync, statSync } from 'node:fs'
import { join } from 'node:path'

const root = join(import.meta.dirname, '..')
const needed = [
  'core/sing-box',
  'xray/xray',
  'aether/aether',
  'aether/pt/psiphon-tunnel-core',
  'tor/tor',
  'tor/lyrebird',
  'tor/pt_config.json',
  'tor/geoip',
  'fox/bridge-fox',
  'hello/bridge-hello',
  'free/bridge-free',
  'ownways/masterdnsvpn',
  'ownways/masterdnsvpn.toml',
  'ownways/mhrv-rs',
  'ownways/Code.gs',
  'rules/geoip-ir.srs',
  'rules/geosite-ir.srs',
  'icon.png',
  'sni.txt'
]
const missing = needed.filter((f) => {
  const p = join(root, 'resources-mac', f)
  return !existsSync(p) || statSync(p).size === 0
})
if (missing.length) {
  console.error(
    `Missing darwin cores in resources-mac/: ${missing.join(', ')}.\n` +
      'No macOS package can be built until real darwin (arm64 + x64) cores exist; see docs/MACOS.md. Nothing was packaged.'
  )
  process.exit(1)
}
console.log(`resources-mac/: all ${needed.length} darwin core files are there`)
