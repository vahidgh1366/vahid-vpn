// In-app update: checks the GitHub Releases of vahidgh1366/vahid-vpn (never any panel link),
// picks the asset for this platform/package, downloads it with progress, verifies its SHA256
// (SHA256SUMS.txt from the release when present, else GitHub's own digest), and installs it
// the safest way each platform allows. Never forced: "Later" snoozes the prompt for a day.
import { spawn } from 'node:child_process'
import { chmodSync, copyFileSync, existsSync, readFileSync, renameSync, rmSync } from 'node:fs'
import { app } from 'electron'
import type { UpdateStatus } from '../shared/types'
import { isNewer } from '../shared/version'
import type { Fetcher } from './download'

export const UPDATE_REPO = 'vahidgh1366/vahid-vpn'
export const RELEASES_PAGE = `https://github.com/${UPDATE_REPO}/releases/latest`
/** How long "Later" hides the update prompt for that version. */
export const UPDATE_SNOOZE_MS = 24 * 3600_000

export type UpdatePackage = 'windows' | 'deb' | 'rpm' | 'appimage' | 'unknown'

export interface UpdateTarget {
  platform: string
  arch: string
  packageType: UpdatePackage
  /** The running AppImage file, when packageType is 'appimage' (from the APPIMAGE env var). */
  appImagePath?: string
}

interface GithubAsset {
  name: string
  browser_download_url: string
  size: number
  digest?: string | null
}

interface GithubRelease {
  tag_name: string
  name?: string
  body?: string
  html_url: string
  draft?: boolean
  prerelease?: boolean
  assets: GithubAsset[]
}

export interface Release {
  version: string
  title: string
  notes: string
  pageUrl: string
  installerUrl?: string
  assetName?: string
  packageType?: UpdatePackage
  size?: number
  /** What GitHub worked out itself when the file was uploaded. */
  sha256?: string
  /** The release's SHA256SUMS.txt (or SHA256SUMS-desktop.txt), when it has one. */
  sumsUrl?: string
}

/** Which package this install is, so the matching release asset is downloaded. */
export function detectUpdateTarget(
  platform: string = process.platform,
  arch: string = process.arch,
  env: NodeJS.ProcessEnv = process.env,
  osRelease: string = platform === 'linux' ? safeRead('/etc/os-release') : ''
): UpdateTarget {
  if (platform === 'win32') return { platform, arch, packageType: 'windows' }
  if (platform !== 'linux') return { platform, arch, packageType: 'unknown' }
  if (env.APPIMAGE) return { platform, arch, packageType: 'appimage', appImagePath: env.APPIMAGE }
  const id = `${osRelease.match(/^ID=(.*)$/m)?.[1] ?? ''} ${osRelease.match(/^ID_LIKE=(.*)$/m)?.[1] ?? ''}`.toLowerCase()
  if (/debian|ubuntu|mint|pop|elementary|raspbian|kali/.test(id)) return { platform, arch, packageType: 'deb' }
  if (/fedora|rhel|centos|rocky|alma|suse|opensuse|mageia/.test(id)) return { platform, arch, packageType: 'rpm' }
  return { platform, arch, packageType: 'unknown' }
}

function safeRead(file: string): string {
  try {
    return existsSync(file) ? readFileSync(file, 'utf8') : ''
  } catch {
    return ''
  }
}

const archNames = (arch: string): string[] =>
  arch === 'arm64' ? ['arm64', 'aarch64'] : arch === 'ia32' ? ['ia32', 'x86', 'i386', 'i686'] : ['x64', 'amd64', 'x86_64']

/** The release asset for this target, or undefined when the release has none for it. */
export function selectUpdateAsset(assets: GithubAsset[], target: UpdateTarget): GithubAsset | undefined {
  const arch = archNames(target.arch)
  const hasArch = (name: string) => arch.some((a) => name.toLowerCase().includes(a))
  const pick = (test: (name: string) => boolean) =>
    assets.find((a) => test(a.name) && hasArch(a.name)) ?? assets.find((a) => test(a.name) && !/arm64|aarch64|ia32|i386|i686/.test(a.name.toLowerCase()))
  switch (target.packageType) {
    case 'windows':
      return pick((n) => /\.exe$/i.test(n) && !/blockmap/i.test(n))
    case 'deb':
      return pick((n) => /\.deb$/i.test(n))
    case 'rpm':
      return pick((n) => /\.rpm$/i.test(n))
    case 'appimage':
    case 'unknown':
      // An unknown Linux install gets the AppImage: it runs anywhere without a package manager.
      return target.platform === 'linux' ? pick((n) => /\.appimage$/i.test(n)) : undefined
  }
}

/** The hash for `fileName` in a SHA256SUMS.txt body ("<hash>  <name>" lines), if listed. */
export function parseSha256Sums(text: string, fileName: string): string | undefined {
  for (const line of text.split(/\r?\n/)) {
    const m = line.trim().match(/^([0-9a-f]{64})\s+\*?(.+)$/i)
    if (m && m[2].trim().split(/[\\/]/).pop() === fileName) return m[1].toLowerCase()
  }
  return undefined
}

/** Release notes shortened for the prompt: markdown stripped, first lines, capped. */
export function shortNotes(body: string, max = 280): string {
  const lines = (body || '')
    .split(/\r?\n/)
    .map((l) => l.replace(/^#+\s*/, '').replace(/^[-*+]\s+/, '').replace(/[*_`>]/g, '').replace(/\[([^\]]+)\]\([^)]*\)/g, '$1').trim())
    .filter((l) => l && !/^https?:\/\//.test(l))
  let out = ''
  for (const line of lines) {
    if (out && out.length + line.length + 1 > max) break
    out = out ? `${out}\n${line}` : line
    if (out.length >= max) break
  }
  return out.length > max ? `${out.slice(0, max - 1)}…` : out
}

export interface UpdateSnooze {
  version: string
  until: number
}

/** "Later" was pressed for this version and the snooze has not run out. A newer version prompts again. */
export function isSnoozed(snooze: UpdateSnooze | undefined, version: string, now = Date.now()): boolean {
  return !!snooze && snooze.version === version && now < snooze.until
}

export function makeSnooze(version: string, now = Date.now()): UpdateSnooze {
  return { version, until: now + UPDATE_SNOOZE_MS }
}

/**
 * The latest release, asked over `get`. With no target this is the upstream Bridge release
 * (the shutdown kit still fetches its installer from there); the in-app update passes
 * UPDATE_REPO and this machine's target.
 */
export async function latestRelease(get: Fetcher, opts: { repo?: string; target?: UpdateTarget } = {}): Promise<Release> {
  const repo = opts.repo ?? 'm4hdisa/Bridge-app'
  const res = await get(`https://api.github.com/repos/${repo}/releases/latest`, {
    headers: { Accept: 'application/vnd.github+json', 'User-Agent': `Vahid-VPN-Bridge/${app.getVersion()}` }
  })
  if (!res.ok) throw new Error(`GitHub answered HTTP ${res.status}`)
  const r = (await res.json()) as GithubRelease
  const version = r.tag_name.replace(/^v/, '')
  const asset = opts.target
    ? selectUpdateAsset(r.assets, opts.target)
    : (r.assets.find((a) => /^Bridge[ .]Setup.*\.exe$/i.test(a.name)) ?? r.assets.find((a) => /\.exe$/i.test(a.name)))
  const sums = r.assets.find((a) => /^SHA256SUMS(-desktop)?\.txt$/i.test(a.name))
  return {
    version,
    title: r.name || `Vahid VPN Bridge ${version}`,
    notes: shortNotes(r.body || ''),
    pageUrl: r.html_url,
    installerUrl: asset?.browser_download_url,
    assetName: asset?.name,
    packageType: opts.target?.packageType,
    size: asset?.size,
    sha256: asset?.digest?.match(/^sha256:([0-9a-f]{64})$/i)?.[1],
    sumsUrl: sums?.browser_download_url
  }
}

/** Asks GitHub for the latest release. Returns the update when it is newer than this build. */
export async function checkForUpdate(get: Fetcher, current = app.getVersion(), target: UpdateTarget = detectUpdateTarget()): Promise<UpdateStatus> {
  const update = await latestRelease(get, { repo: UPDATE_REPO, target })
  const available = isNewer(update.version, current)
  return { state: available ? 'available' : 'latest', current, checkedAt: Date.now(), ...(available ? { update } : {}) }
}

/**
 * Runs the installer silently over the current install and starts Bridge again afterwards
 * (electron-builder's NSIS supports /S and --force-run). The caller quits the app right after.
 */
export function runInstaller(file: string): void {
  spawn(file, ['/S', '--force-run'], { detached: true, stdio: 'ignore' }).unref()
}

/**
 * Replaces the running AppImage file with the downloaded one (kept executable). The old file
 * is renamed aside first and put back if the copy fails; the caller tells the user to reopen.
 */
export function replaceAppImage(downloaded: string, target: string): void {
  const backup = `${target}.old`
  rmSync(backup, { force: true })
  renameSync(target, backup)
  try {
    copyFileSync(downloaded, target)
    chmodSync(target, 0o755)
  } catch (e) {
    rmSync(target, { force: true })
    renameSync(backup, target)
    throw e
  }
  rmSync(backup, { force: true })
}
