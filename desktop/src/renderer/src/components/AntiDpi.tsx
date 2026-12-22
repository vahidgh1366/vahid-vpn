// Per-config anti-DPI: mode (inherit/off/record/tcp/xray), manual Xray fragment
// values, and a real test that rolls back by itself when the mode doesn't work.
import { useState } from 'react'
import { LoaderCircle } from 'lucide-react'
import type { AntiDpiManual, AntiDpiMode, ServerProfile, Settings } from '../../../shared/types'
import { DEFAULT_ANTI_DPI_MANUAL } from '../../../shared/types'
import { antiDpiApplicable, resolveAntiDpi } from '../../../shared/antidpi'
import { api, type PageProps } from '../App'
import { t } from '@/i18n'
import { Button } from '@/components/ui/button'
import { Dialog, DialogContent, DialogDescription, DialogFooter, DialogHeader, DialogTitle } from '@/components/ui/dialog'
import { Input } from '@/components/ui/input'
import { Label } from '@/components/ui/label'
import { Select, SelectContent, SelectItem, SelectTrigger, SelectValue } from '@/components/ui/select'

export const ANTI_DPI_LABELS: Record<AntiDpiMode, string> = {
  off: 'Off',
  record: 'TLS record fragment',
  tcp: 'TCP fragment',
  xray: 'Xray fragment (manual)'
}

export function antiDpiBadge(server: ServerProfile, settings: Settings): string | undefined {
  const r = resolveAntiDpi(server, settings)
  return r.mode === 'off' ? undefined : ANTI_DPI_LABELS[r.mode]
}

export function AntiDpiDialog({ server: s, settings, run, onClose }: { server: ServerProfile; settings: Settings; run: PageProps['run']; onClose: () => void }) {
  const resolved = resolveAntiDpi(s, settings)
  const [mode, setMode] = useState<string>(s.antiDpi ?? 'inherit')
  const [manual, setManual] = useState<AntiDpiManual>(s.antiDpiManual ?? settings.antiDpiManual ?? DEFAULT_ANTI_DPI_MANUAL)
  const [busy, setBusy] = useState<'test' | 'save'>()
  const [result, setResult] = useState<string>()
  const applicable = antiDpiApplicable(s)
  const chosen = (mode === 'inherit' ? resolved.mode : mode) as AntiDpiMode

  const test = async () => {
    setBusy('test')
    setResult(undefined)
    let message: string | undefined
    await run(async () => {
      const r = await api.testAntiDpi(s.id, chosen, chosen === 'xray' ? manual : undefined)
      message = r.ok
        ? t('Works ({ms} ms). This mode is kept for this config.', { ms: r.latency ?? 0 })
        : r.rolledBack
          ? t('No answer with this mode, so it was rolled back to {mode}.', { mode: r.previousMode ? t(ANTI_DPI_LABELS[r.previousMode]) : t('the global default') })
          : t('No answer through this config with that mode.')
      return r
    })
    setResult(message)
    setBusy(undefined)
  }
  const save = async () => {
    setBusy('save')
    let ok = false
    await run(
      () => api.setServerAntiDpi(s.id, mode === 'inherit' ? undefined : (mode as AntiDpiMode), chosen === 'xray' ? manual : undefined),
      () => ((ok = true), t('Anti-DPI saved for this config'))
    )
    setBusy(undefined)
    if (ok) onClose()
  }

  return (
    <Dialog open onOpenChange={(open) => !open && onClose()}>
      <DialogContent onClick={(e) => e.stopPropagation()}>
        <DialogHeader>
          <DialogTitle>{t('Anti-DPI fragmentation')}</DialogTitle>
          <DialogDescription>
            {t('Splits the TLS hello so filtering cannot read the server name in one packet. Off by default; try Record first, then TCP, then Xray manual. Testing really connects through this config and rolls back by itself if the mode does not work.')}
          </DialogDescription>
        </DialogHeader>
        <div className="flex flex-col gap-3">
          <div className="flex flex-col gap-1.5">
            <Label>{t('Mode for this config')}</Label>
            <Select value={mode} onValueChange={setMode}>
              <SelectTrigger className="w-full" aria-label={t('Mode for this config')}>
                <SelectValue />
              </SelectTrigger>
              <SelectContent>
                <SelectItem value="inherit">{t('Use global default ({mode})', { mode: t(ANTI_DPI_LABELS[settings.antiDpiDefault]) })}</SelectItem>
                {(Object.keys(ANTI_DPI_LABELS) as AntiDpiMode[]).map((m) => (
                  <SelectItem key={m} value={m} disabled={m !== 'off' && !applicable}>
                    {t(ANTI_DPI_LABELS[m])}
                  </SelectItem>
                ))}
              </SelectContent>
            </Select>
            {!applicable && <p className="text-muted-foreground text-xs">{t('This config does not speak TLS over TCP, so fragmentation does not apply to it.')}</p>}
            {chosen === 'xray' && !s.xray && <p className="text-destructive text-xs">{t('Xray cannot run this config, so Xray fragmentation is not available for it.')}</p>}
          </div>
          {chosen === 'xray' && (
            <div className="grid grid-cols-3 gap-3">
              {(
                [
                  ['packets', t('Packets'), 'tlshello'],
                  ['length', t('Length (bytes)'), '100-200'],
                  ['delay', t('Delay (ms)'), '10-20']
                ] as [keyof AntiDpiManual, string, string][]
              ).map(([key, label, placeholder]) => (
                <div key={key} className="flex flex-col gap-1.5">
                  <Label>{label}</Label>
                  <Input dir="ltr" className="font-mono text-xs" value={manual[key]} placeholder={placeholder} spellCheck={false} onChange={(e) => setManual((m) => ({ ...m, [key]: e.target.value }))} />
                </div>
              ))}
            </div>
          )}
          {result && <p className="bg-muted/60 rounded-lg px-3 py-2 text-sm">{result}</p>}
        </div>
        <DialogFooter>
          <Button variant="ghost" onClick={onClose}>
            {t('Close')}
          </Button>
          <Button variant="outline" disabled={!!busy} onClick={save}>
            {busy === 'save' && <LoaderCircle className="animate-spin" />}
            {t('Save without testing')}
          </Button>
          <Button disabled={!!busy || (chosen !== 'off' && !applicable)} onClick={test}>
            {busy === 'test' && <LoaderCircle className="animate-spin" />}
            {t('Test and keep if it works')}
          </Button>
        </DialogFooter>
      </DialogContent>
    </Dialog>
  )
}
