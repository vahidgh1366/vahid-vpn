// Crash/bug reports: recorded locally, previewed sanitized, and sent only when the
// user presses Send (POST /api/reports on the panel). Nothing here sends by itself.
import { existsSync, readFileSync, rmSync, writeFileSync } from 'node:fs'
import { join } from 'node:path'
import type { LogLine } from '../shared/types'

export interface PendingCrash {
  at: number
  kind: string
  message: string
  stack?: string
}

const MAX_LOG_LINES = 200
const MAX_CHARS = 60_000

/**
 * Strips what a report must never carry: share links and URLs with their secrets,
 * keys/tokens/passwords, UUIDs, long base64/hex blobs, email addresses, IP
 * addresses, and home-directory paths (which carry the user's name).
 */
export function sanitizeReportText(text: string): string {
  return text
    .replace(/\b(?:vless|vmess|trojan|ss|hysteria2|hy2|tuic|aether|wireguard):\/\/\S+/gi, '[config link removed]')
    .replace(/https?:\/\/[^\s'")]+/gi, (url) => {
      try {
        const u = new URL(url)
        return `${u.protocol}//${u.hostname}/[path removed]`
      } catch {
        return '[url removed]'
      }
    })
    .replace(/\b(private[_-]?key|preshared[_-]?key|public[_-]?key|secret[_-]?key|password|passwd|token|authorization|api[_-]?key|uuid|id)\b\s*[:=]\s*\S+/gi, '$1=[removed]')
    .replace(/\bBearer\s+\S+/gi, 'Bearer [removed]')
    .replace(/[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}/gi, '[uuid removed]')
    .replace(/\b[A-Za-z0-9+/]{40,}={0,2}\b/g, '[key removed]')
    .replace(/\b[0-9a-f]{32,}\b/gi, '[hex removed]')
    .replace(/[\w.+-]+@[\w-]+\.[\w.]+/g, '[email removed]')
    .replace(/\b(?:\d{1,3}\.){3}\d{1,3}\b/g, '[ip removed]')
    .replace(/\b(?:[0-9a-f]{0,4}:){2,7}[0-9a-f]{0,4}\b/gi, (m) => (m.includes('::') || m.split(':').length > 4 ? '[ip removed]' : m))
    .replace(/(?:[A-Za-z]:\\Users\\|\/home\/|\/Users\/)[^\\/\s]+/g, '[home]')
}

export class CrashReports {
  constructor(private dataDir: string) {}

  private get file(): string {
    return join(this.dataDir, 'pending-crash.json')
  }

  /** Records a crash locally for the next report preview. Never sends anything. */
  record(kind: string, message: string, stack?: string): void {
    try {
      const crash: PendingCrash = { at: Date.now(), kind: String(kind).slice(0, 80), message: String(message).slice(0, 2000), stack: stack ? String(stack).slice(0, 8000) : undefined }
      writeFileSync(this.file, JSON.stringify(crash))
    } catch {
      // A report must never take the app down with it.
    }
  }

  pending(): PendingCrash | undefined {
    try {
      if (!existsSync(this.file)) return undefined
      const c = JSON.parse(readFileSync(this.file, 'utf8')) as PendingCrash
      return c && typeof c.message === 'string' ? c : undefined
    } catch {
      return undefined
    }
  }

  clear(): void {
    try {
      rmSync(this.file, { force: true })
    } catch {
      // Already gone.
    }
  }

  /**
   * The exact text that would be sent: version/platform, a coarse settings summary
   * (no server names, hosts or links), the recorded crash if any, and the last log
   * lines — all sanitized.
   */
  preview(info: { version: string; platform: string; arch: string; summary: string[]; logs: LogLine[]; note?: string }): string {
    const crash = this.pending()
    const lines = [
      'Vahid VPN Bridge crash/bug report',
      `version: ${info.version}`,
      `platform: ${info.platform} ${info.arch}`,
      ...info.summary,
      ...(info.note?.trim() ? ['', `user note: ${info.note.trim().slice(0, 2000)}`] : []),
      '',
      crash ? `crash: ${crash.kind} at ${new Date(crash.at).toISOString()}` : 'crash: none recorded (manual bug report)',
      ...(crash ? [crash.message, ...(crash.stack ? [crash.stack] : [])] : []),
      '',
      `last ${Math.min(info.logs.length, MAX_LOG_LINES)} log lines:`,
      ...info.logs.slice(-MAX_LOG_LINES).map((l) => `${new Date(l.time).toISOString()} [${l.level}] ${l.text}`)
    ]
    return sanitizeReportText(lines.join('\n')).slice(0, MAX_CHARS)
  }
}
