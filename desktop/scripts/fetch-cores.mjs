// Vahid VPN Bridge: downloads/builds the runtime cores for Windows x64 and Linux x64 into
// resources-win/ and resources-linux/ (electron-builder picks per platform, see electron-builder.yml).
// Versions match upstream Bridge 0.9.0's scripts/fetch-core.mjs. Usage: GO=~/go-toolchain/go/bin/go node scripts/fetch-cores.mjs [win|linux|all]
import { execFileSync } from 'node:child_process'
import { createHash } from 'node:crypto'
import { chmodSync, cpSync, existsSync, mkdirSync, readdirSync, rmSync, statSync, writeFileSync } from 'node:fs'
import { tmpdir } from 'node:os'
import { dirname, join } from 'node:path'
import { fileURLToPath } from 'node:url'

const root = join(dirname(fileURLToPath(import.meta.url)), '..')
const GO = process.env.GO || 'go'
const SING = '1.14.4', XRAY = '26.10.21', AETHER = '2.5.0', ARMAN = '1.0.22', TOR = '16.0.4'
const DNS_VER = 'v2026.11.18.210322-7198b45', GOOGLE_VER = 'v1.9.38'
const manifest = {}
async function dl(url) {
  console.log('GET', url)
  const r = await fetch(url, { redirect: 'follow', headers: { 'User-Agent': 'vahid-vpn-bridge-build' } })
  if (!r.ok) throw new Error(`${r.status} ${url}`)
  const b = Buffer.from(await r.arrayBuffer())
  manifest[url] = createHash('sha256').update(b).digest('hex')
  return b
}
function extract(buf, name, work) {
  mkdirSync(work, { recursive: true })
  const p = join(work, name)
  writeFileSync(p, buf)
  if (name.endsWith('.zip')) execFileSync('python3', ['-m', 'zipfile', '-e', p, work])
  else execFileSync('tar', ['--no-same-owner', '-xf', p, '-C', work])
  return work
}
const find = (dir, re) => {
  const f = readdirSync(dir, { recursive: true }).map(String).find((x) => re.test(x.split('/').pop()) && !/\.(zip|tar\.gz|tgz)$/i.test(x) && statSync(join(dir, x)).isFile())
  if (!f) throw new Error(`not found ${re} in ${dir}: ${readdirSync(dir, { recursive: true }).slice(0, 40)}`)
  return join(dir, f)
}
const put = (src, dst) => { mkdirSync(dirname(dst), { recursive: true }); cpSync(src, dst); try { chmodSync(dst, 0o755) } catch {} }
const work = (n) => { const w = join(root, '.fetch-tmp', `${n}-${Date.now()}`); mkdirSync(w, { recursive: true }); return w }

async function build(target) {
  const win32 = target === 'win32'
  const win = target === 'win' || win32
  const exe = win ? '.exe' : ''
  const out = join(root, `resources-${target}`)
  rmSync(out, { recursive: true, force: true }); mkdirSync(out, { recursive: true })
  // sing-box
  {
    const name = `sing-box-${SING}-${win ? 'windows' : 'linux'}-${win32 ? '386' : 'amd64'}`
    const w = extract(await dl(`https://github.com/SagerNet/sing-box/releases/download/v${SING}/${name}.${win ? 'zip' : 'tar.gz'}`), 's.' + (win ? 'zip' : 'tgz'), work('sing'))
    const dir = join(w, name)
    for (const f of readdirSync(dir)) if (!f.toLowerCase().startsWith('libcronet.')) put(join(dir, f), join(out, 'core', f))
  }
  // xray
  {
    const w = extract(await dl(`https://github.com/XTLS/Xray-core/releases/download/v${XRAY}/Xray-${win ? 'windows' : 'linux'}-${win32 ? '32' : '64'}.zip`), 'x.zip', work('xray'))
    put(find(w, new RegExp(`^xray${exe.replace('.', '\\.')}$`)), join(out, 'xray', `xray${exe}`))
    if (existsSync(join(w, 'LICENSE'))) put(join(w, 'LICENSE'), join(out, 'xray', 'LICENSE'))
  }
  // aether + psiphon (checksum file published by Aether). No official Windows
  // ia32 asset exists in Aether 2.5.0, so the 32-bit build ships without it
  // and the app says so instead of faking it.
  if (win32) {
    mkdirSync(join(out, 'aether'), { recursive: true })
    writeFileSync(join(out, 'aether', 'UNAVAILABLE-32BIT.txt'), 'Aether/Psiphon publish no official Windows ia32 core (checked Aether v2.5.0 assets), so Free WARP/Aether and Psiphon are not in the 32-bit build. Use the 64-bit build for them.\n')
  } else {
    const file = win ? `aether-windows-x86_64.zip` : `aether-linux-x86_64.tar.gz`
    const url = `https://github.com/CluvexStudio/Aether/releases/download/v${AETHER}/${file}`
    const buf = await dl(url)
    const expected = (await dl(`${url}.sha256`)).toString().trim().split(/\s+/)[0].toLowerCase()
    const actual = createHash('sha256').update(buf).digest('hex')
    if (actual !== expected) throw new Error(`Aether checksum mismatch ${actual} != ${expected}`)
    const w = extract(buf, file, work('aether'))
    put(find(w, new RegExp(`^aether${exe.replace('.', '\\.')}$`)), join(out, 'aether', `aether${exe}`))
    put(find(w, new RegExp(`^psiphon-tunnel-core${exe.replace('.', '\\.')}$`)), join(out, 'aether', 'pt', `psiphon-tunnel-core${exe}`))
    for (const f of readdirSync(w, { recursive: true }).map(String).filter((x) => /LICENSE|THIRD-PARTY/i.test(x) && statSync(join(w, x)).isFile()))
      put(join(w, f), join(out, 'aether', 'licenses', f.split('/').pop()))
    writeFileSync(join(out, 'aether', 'SOURCE.txt'), `Aether ${AETHER} by CluvexStudio, AGPL-3.0. Source: https://github.com/CluvexStudio/Aether/tree/v${AETHER}\nPsiphon tunnel core unmodified from same release, GPL-3.0, source https://github.com/Psiphon-Labs/psiphon-tunnel-core\n`)
  }
  // tor
  {
    const file = `tor-expert-bundle-${win ? 'windows' : 'linux'}-${win32 ? 'i686' : 'x86_64'}-${TOR}.tar.gz`
    const buf = await dl(`https://dist.torproject.org/torbrowser/${TOR}/${file}`).catch(() => dl(`https://archive.torproject.org/tor-package-archive/torbrowser/${TOR}/${file}`))
    if (win && !win32 && createHash('sha256').update(buf).digest('hex') !== 'a604c095282582fb7a466a47c945715f0ea148cbe8bbfe71a070970c702dbbd9') throw new Error('tor win checksum mismatch')
    const w = extract(buf, file, work('tor'))
    put(existsSync(join(w, 'tor', `tor${exe}`)) ? join(w, 'tor', `tor${exe}`) : find(w, new RegExp(`^tor${exe.replace('.', '\\.')}$`)), join(out, 'tor', `tor${exe}`))
    if (!win) for (const f of readdirSync(join(w, 'tor')).filter((x) => x.endsWith('.so.3') || x.endsWith('.so.7'))) put(join(w, 'tor', f), join(out, 'tor', f))
    put(find(w, new RegExp(`^lyrebird${exe.replace('.', '\\.')}$`)), join(out, 'tor', `lyrebird${exe}`))
    put(find(w, /^pt_config\.json$/), join(out, 'tor', 'pt_config.json'))
    put(find(w, /^geoip$/), join(out, 'tor', 'geoip'))
    writeFileSync(join(out, 'tor', 'SOURCE.txt'), `Tor Expert Bundle ${TOR} unmodified from the Tor Project. Source: https://gitlab.torproject.org/tpo/core/tor\n`)
  }
  // arman core -> bridge-fox. No official Windows ia32 asset in Arman 1.0.22.
  if (win32) {
    mkdirSync(join(out, 'fox'), { recursive: true })
    writeFileSync(join(out, 'fox', 'UNAVAILABLE-32BIT.txt'), 'Arman/Fox publishes no official Windows ia32 core (checked v1.0.22 assets), so Firefox VPN is not in the 32-bit build. Use the 64-bit build for it.\n')
  } else {
    let buf, w
    if (win) {
      buf = await dl(`https://github.com/armanlife/arman-vpn-client/releases/download/v${ARMAN}/Arman-VPN-${ARMAN}-Windows-x64.zip`)
      if (createHash('sha256').update(buf).digest('hex') !== '68ee3c2d7783f2af675c54da715a75e356c255436042b4223c2610a919fc32bb') throw new Error('arman win checksum mismatch')
      w = extract(buf, 'a.zip', work('arman'))
      put(find(w, /^arman-vpn-core\.exe$/), join(out, 'fox', 'bridge-fox.exe'))
    } else {
      buf = await dl(`https://github.com/armanlife/arman-vpn-client/releases/download/v${ARMAN}/arman-vpn-core-${ARMAN}-linux-amd64.tar.gz`)
      w = extract(buf, 'a.tgz', work('arman'))
      put(find(w, /^arman-vpn-core$/), join(out, 'fox', 'bridge-fox'))
    }
    writeFileSync(join(out, 'fox', 'LICENSE'), await dl(`https://raw.githubusercontent.com/armanlife/arman-vpn-client/v${ARMAN}/LICENSE`))
    writeFileSync(join(out, 'fox', 'SOURCE.txt'), `Arman VPN core ${ARMAN} renamed to bridge-fox${exe}, otherwise unmodified, GPL-3.0. Source: https://github.com/armanlife/arman-vpn-client/tree/v${ARMAN}\n`)
  }
  // own ways (dns tunnel + google relay)
  {
    const dnsFile = win32 ? 'MasterDnsVPN_Client_Windows_X86.zip' : win ? 'MasterDnsVPN_Client_Windows_AMD64.zip' : 'MasterDnsVPN_Client_Linux_AMD64.tar.gz'
    const w1 = extract(await dl(`https://github.com/masterking32/MasterDnsVPN/releases/download/${DNS_VER}/${dnsFile}`), dnsFile, work('dns'))
    put(find(w1, new RegExp(`^MasterDnsVPN_Client.*${exe.replace('.', '\\.')}$`, 'i')), join(out, 'ownways', `masterdnsvpn${exe}`))
    const toml = readdirSync(w1, { recursive: true }).map(String).find((x) => x.endsWith('client_config.toml'))
    if (toml) put(join(w1, toml), join(out, 'ownways', 'masterdnsvpn.toml'))
    if (win32) {
      writeFileSync(join(out, 'ownways', 'GOOGLE-RELAY-UNAVAILABLE-32BIT.txt'), 'MasterHttpRelayVPN-RUST publishes no official Windows ia32 core (checked v1.9.38 assets), so the Google relay is not in the 32-bit build. Use the 64-bit build for it.\n')
    } else {
      const gFile = win ? 'mhrv-rs-windows-amd64.zip' : 'mhrv-rs-linux-amd64.tar.gz'
      const w2 = extract(await dl(`https://github.com/therealaleph/MasterHttpRelayVPN-RUST/releases/download/${GOOGLE_VER}/${gFile}`), gFile, work('google'))
      put(find(w2, new RegExp(`^mhrv-rs${exe.replace('.', '\\.')}$`)), join(out, 'ownways', `mhrv-rs${exe}`))
    }
    writeFileSync(join(out, 'ownways', 'Code.gs'), await dl(`https://raw.githubusercontent.com/therealaleph/MasterHttpRelayVPN-RUST/${GOOGLE_VER}/assets/apps_script/Code.gs`))
    writeFileSync(join(out, 'ownways', 'SOURCE.txt'), `MasterDnsVPN ${DNS_VER} (MIT) and MasterHttpRelayVPN-RUST ${GOOGLE_VER} (MIT), unmodified.\n`)
  }
  // rules
  mkdirSync(join(out, 'rules'), { recursive: true })
  for (const f of ['geoip-ir.srs', 'geosite-ir.srs'])
    writeFileSync(join(out, 'rules', f), await dl(`https://raw.githubusercontent.com/Chocolate4U/Iran-sing-box-rules/rule-set/${f}`))
  // Go helpers: hello + free (+ perapp on Windows)
  const goBuild = (dir, dst) => {
    mkdirSync(dirname(dst), { recursive: true })
    execFileSync(GO, ['build', '-trimpath', '-ldflags', '-s -w -buildid=', '-o', dst, '.'], {
      cwd: join(root, 'native', dir), stdio: 'inherit',
      env: { ...process.env, GOOS: win ? 'windows' : 'linux', GOARCH: win32 ? '386' : 'amd64', CGO_ENABLED: '0' }
    })
  }
  goBuild('hello', join(out, 'hello', `bridge-hello${exe}`))
  goBuild('free', join(out, 'free', `bridge-free${exe}`))
  if (win) {
    goBuild('perapp', join(out, 'perapp', 'bridge-perapp.exe'))
    const msi = await dl(`https://github.com/wiresock/ndisapi/releases/download/v3.6.2/Windows.Packet.Filter.3.6.2.1.${win32 ? 'x86' : 'x64'}.msi`)
    if (!win32 && createHash('sha256').update(msi).digest('hex') !== '9c388c0b7f189f7fa98720bae2caecf7d64f30910838b80b438ecf8956b8502c') throw new Error('driver MSI checksum mismatch')
    writeFileSync(join(out, 'perapp', `WindowsPacketFilter-3.6.2.1-${win32 ? 'x86' : 'x64'}.msi.bin`), msi)
    {
      let ps = (await import('node:fs')).readFileSync(join(root, 'scripts', 'install-driver.ps1'), 'utf8')
      if (win32) ps = ps.replace('WindowsPacketFilter-3.6.2.1-x64.msi.bin', 'WindowsPacketFilter-3.6.2.1-x86.msi.bin').replace('9c388c0b7f189f7fa98720bae2caecf7d64f30910838b80b438ecf8956b8502c', createHash('sha256').update(msi).digest('hex'))
      writeFileSync(join(out, 'perapp', 'install-driver.ps1'), ps)
    }
    // EULA text is inside the MSI; extract printable UTF-16 strings around it as a best effort on Linux.
    const text = msi.toString('utf16le')
    const i = text.indexOf('Windows Packet Filter')
    writeFileSync(join(out, 'perapp', 'WindowsPacketFilter-EULA.txt'),
      'Windows Packet Filter 3.6.2.1 by NT KERNEL, freeware for non-commercial use; its full EULA is shown by its installer (the .msi.bin beside this file) and at https://www.ntkernel.com/windows-packet-filter/\n' +
      (i >= 0 ? text.slice(i, i + 4000).replace(/[^\x09\x0a\x0d\x20-\x7e]/g, '') : ''))
    writeFileSync(join(out, 'perapp', 'SOURCE.txt'), 'bridge-perapp.exe: part of Bridge/Vahid VPN Bridge (GPL-3.0-or-later), source native/perapp. Windows Packet Filter MSI unmodified.\n')
  }
  cpSync(join(root, 'resources', 'icon.png'), join(out, 'icon.png'))
  cpSync(join(root, 'resources', 'sni.txt'), join(out, 'sni.txt'))
  console.log(target, 'resources ->', out)
}
const which = process.argv[2] || 'all'
if (which === 'all' || which === 'win') await build('win')
if (which === 'all' || which === 'linux') await build('linux')
if (which === 'win32') await build('win32')
writeFileSync(join(root, 'resources-manifest.json'), JSON.stringify(manifest, null, 2))
console.log('manifest hashes:', Object.keys(manifest).length)
