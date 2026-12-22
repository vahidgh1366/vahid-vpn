import { useEffect, useRef, useState } from 'react'
import jsQR from 'jsqr'
import { Camera, ImageUp, LoaderCircle } from 'lucide-react'
import { decodeManualLink, manualDefaults, manualFields, manualTitle, type ManualType } from '../../../shared/manual'
import type { ServerProfile } from '../../../shared/types'
import { api, type PageProps } from '../App'
import { t } from '@/i18n'
import { cn } from '@/lib/utils'
import { Button } from '@/components/ui/button'
import { Dialog, DialogContent, DialogDescription, DialogFooter, DialogHeader, DialogTitle } from '@/components/ui/dialog'
import { Input, Textarea } from '@/components/ui/input'
import { Label } from '@/components/ui/label'
import { Select, SelectContent, SelectItem, SelectTrigger, SelectValue } from '@/components/ui/select'
import { Switch } from '@/components/ui/switch'

/**
 * The PattNG manual editor: one dialog per type, dropdowns for every
 * enumerated value (never free text), member picking with order for
 * Policy/Proxy Chain. Saving goes through the main process, which validates
 * and stores a real profile.
 */
export function ManualEditorDialog({
  type,
  existing,
  servers,
  run,
  onClose
}: {
  type: ManualType
  existing?: ServerProfile
  servers: ServerProfile[]
  run: PageProps['run']
  onClose: () => void
}) {
  const [fields, setFields] = useState<Record<string, string>>(() => {
    const base = manualDefaults(type)
    if (existing) {
      Object.assign(base, decodeManualLink(existing.link), existing.manualFields ?? {})
      if (existing.group) base.members = existing.group.members.join(',')
      if (type === 'aether' && existing.warp) {
        const w = existing.warp
        Object.assign(base, {
          remarks: existing.name,
          method: w.method === 'auto' || w.method === 'auto-foreign' ? 'h3' : w.method,
          peer: w.peer ?? base.peer,
          sni: w.sni ?? '',
          scan: w.scan ?? 'balanced',
          ipVersion: w.ipVersion ?? 'both',
          psiphon: w.psiphon ?? 'off',
          fingerprint: w.fingerprint ?? 'chrome',
          dialMode: w.dialMode ?? 'default',
          opener: w.opener ?? 'auto',
          obfuscation: w.obfuscation ?? 'automatic',
          exitNode: w.exitNode ?? 'freedom',
          exitDialMode: w.exitDialMode ?? 'default',
          tor: w.tor ?? 'off',
          mtu: w.mtu ? String(w.mtu) : base.mtu,
          quickReconnect: w.quickReconnect ? 'true' : 'false',
          profileIdentity: w.profileIdentity ?? ''
        })
      }
      if (!base.remarks) base.remarks = existing.name
    }
    return base
  })
  const [query, setQuery] = useState('')
  const [saving, setSaving] = useState(false)
  const isGroup = type === 'policy' || type === 'proxychain'
  const members = (fields.members || '').split(',').map((x) => x.trim()).filter(Boolean)
  const set = (key: string, value: string) => setFields((f) => ({ ...f, [key]: value }))
  const specs = manualFields(type)
  const candidates = servers.filter(
    (s) => s.id !== existing?.id && !s.group && !s.way && !s.firefox && s.engine !== 'aether' && (!query || s.name.toLowerCase().includes(query.toLowerCase()))
  )

  const save = async () => {
    setSaving(true)
    let ok = false
    await run(
      () => api.saveManualServer(type, fields, existing?.id),
      () => ((ok = true), existing ? t('Config saved') : t('1 server added'))
    )
    setSaving(false)
    if (ok) onClose()
  }

  let lastSection: string | undefined
  return (
    <Dialog open onOpenChange={(open) => !open && onClose()}>
      <DialogContent className="max-h-[88vh] overflow-y-auto sm:max-w-lg">
        <DialogHeader>
          <DialogTitle>{existing ? `${t('Edit')} ${t(manualTitle(type)).replace(/^افزودن /, '')}` : t(manualTitle(type))}</DialogTitle>
          <DialogDescription>
            {type === 'aether'
              ? t('A saved Free WARP (Aether) config. Fields the bundled core cannot execute are kept in the profile and labelled, never claimed as active.')
              : type === 'masque'
                ? t('A MASQUE outbound run by the Xray core. Enumerated values are dropdowns, like Android.')
                : t('Saved as a real server config, exactly like an imported link.')}
          </DialogDescription>
        </DialogHeader>
        <div className="flex flex-col gap-3">
          {type === 'wireguard' && (
            <p className="text-muted-foreground text-xs leading-relaxed">
              {t('For a company .conf file use Corporate WireGuard (.conf) in the Add menu. Here you type the same fields by hand; the private key stays in this app on this computer.')}
            </p>
          )}
          {specs.map((spec) => {
            const section = spec.section && spec.section !== lastSection ? spec.section : undefined
            if (spec.section) lastSection = spec.section
            const value = fields[spec.key] ?? ''
            return (
              <div key={spec.key} className="flex flex-col gap-1.5">
                {section && <div className="text-muted-foreground mt-2 text-xs font-semibold tracking-wide uppercase">{t(section)}</div>}
                {spec.bool ? (
                  <div className="flex items-center justify-between gap-3">
                    <Label>{t(spec.label)}</Label>
                    <Switch checked={value === 'true'} onCheckedChange={(v) => set(spec.key, v ? 'true' : 'false')} />
                  </div>
                ) : spec.options ? (
                  <>
                    <Label>{t(spec.label)}</Label>
                    <Select value={value === '' ? '__default' : value} onValueChange={(v) => set(spec.key, v === '__default' ? '' : v)}>
                      <SelectTrigger className="w-full" aria-label={t(spec.label)}>
                        <SelectValue />
                      </SelectTrigger>
                      <SelectContent>
                        {[...new Set([...spec.options, value])].map((option) => (
                          <SelectItem key={option || '__default'} value={option === '' ? '__default' : option}>
                            {spec.optionLabels?.[option] ? t(spec.optionLabels[option]) : option === '' ? t('(default)') : option}
                          </SelectItem>
                        ))}
                      </SelectContent>
                    </Select>
                  </>
                ) : (
                  <>
                    <Label>{t(spec.label)}</Label>
                    {spec.multiline ? (
                      <Textarea rows={4} dir="ltr" className="font-mono text-xs" value={value} onChange={(e) => set(spec.key, e.target.value)} spellCheck={false} />
                    ) : (
                      <Input
                        dir={spec.key === 'remarks' ? undefined : 'ltr'}
                        type={spec.password ? 'password' : spec.number ? 'number' : 'text'}
                        autoComplete="off"
                        spellCheck={false}
                        value={value}
                        onChange={(e) => set(spec.key, e.target.value)}
                      />
                    )}
                  </>
                )}
                {spec.hint && <p className="text-muted-foreground text-xs leading-relaxed">{t(spec.hint)}</p>}
              </div>
            )
          })}

          {isGroup && (
            <div className="flex flex-col gap-2">
              <div className="text-sm font-medium">{t('Members')}</div>
              <p className="text-muted-foreground text-xs">
                {type === 'policy'
                  ? t('Pick at least two. The group tests them and uses the best (urltest), or keeps the first in selector mode.')
                  : t('Pick at least two, in order: traffic enters the first and leaves from the last. Use ↑ ↓ to reorder.')}
              </p>
              <Input placeholder={t('Search configs')} value={query} onChange={(e) => setQuery(e.target.value)} />
              {candidates.length === 0 && <p className="text-muted-foreground text-sm">{t('No configs yet. Add a server first, then make the group.')}</p>}
              <div className="flex max-h-64 flex-col gap-1 overflow-y-auto">
                {candidates.map((s) => {
                  const order = members.indexOf(s.id)
                  const toggle = () => set('members', (order >= 0 ? members.filter((m) => m !== s.id) : [...members, s.id]).join(','))
                  const move = (dir: -1 | 1) => {
                    const next = [...members]
                    const [item] = next.splice(order, 1)
                    next.splice(order + dir, 0, item)
                    set('members', next.join(','))
                  }
                  return (
                    <div key={s.id} className={cn('flex items-center gap-2 rounded-lg border px-3 py-2', order >= 0 ? 'border-brand/50 bg-primary/8' : 'border-transparent hover:bg-muted/40')}>
                      <input type="checkbox" checked={order >= 0} onChange={toggle} aria-label={s.name} />
                      <button type="button" className="min-w-0 flex-1 text-start" onClick={toggle}>
                        <span className="block truncate text-sm font-medium">{s.name}</span>
                        <span className="text-muted-foreground block truncate font-mono text-xs">
                          {s.protocol} · {s.server}:{s.port}
                        </span>
                      </button>
                      {order >= 0 && (
                        <>
                          <span className="text-sm font-semibold">{order + 1}</span>
                          <Button type="button" variant="ghost" size="icon-sm" disabled={order === 0} onClick={() => move(-1)} aria-label="↑">↑</Button>
                          <Button type="button" variant="ghost" size="icon-sm" disabled={order === members.length - 1} onClick={() => move(1)} aria-label="↓">↓</Button>
                        </>
                      )}
                    </div>
                  )
                })}
              </div>
            </div>
          )}
        </div>
        <DialogFooter>
          <Button variant="ghost" onClick={onClose}>
            {t('Cancel')}
          </Button>
          <Button disabled={saving || (isGroup && members.length < 2)} onClick={save}>
            {saving && <LoaderCircle className="animate-spin" />}
            {t('Save')}
          </Button>
        </DialogFooter>
      </DialogContent>
    </Dialog>
  )
}

/** Decodes a QR image (file or camera frame) with jsQR and imports the text it holds. */
export function QrDialog({ run, onClose }: { run: PageProps['run']; onClose: () => void }) {
  const [error, setError] = useState<string>()
  const [camera, setCamera] = useState(false)
  const videoRef = useRef<HTMLVideoElement>(null)
  const streamRef = useRef<MediaStream | undefined>(undefined)

  const stopCamera = () => {
    streamRef.current?.getTracks().forEach((track) => track.stop())
    streamRef.current = undefined
    setCamera(false)
  }
  useEffect(() => stopCamera, [])

  const importText = async (text: string) => {
    stopCamera()
    let ok = false
    await run(
      () => api.importText(text),
      (r) => ((ok = r.added > 0), r.added === 1 ? t('1 server added') : t('{n} servers added', { n: r.added }))
    )
    if (ok) onClose()
    else setError(t('That QR code did not hold a config Bridge can use.'))
  }

  const decodeCanvas = (canvas: HTMLCanvasElement): string | undefined => {
    const ctx = canvas.getContext('2d')
    if (!ctx) return undefined
    const image = ctx.getImageData(0, 0, canvas.width, canvas.height)
    return jsQR(image.data, image.width, image.height)?.data || undefined
  }

  const fromFile = async (file: File) => {
    setError(undefined)
    try {
      const bitmap = await createImageBitmap(file)
      const canvas = document.createElement('canvas')
      canvas.width = bitmap.width
      canvas.height = bitmap.height
      canvas.getContext('2d')?.drawImage(bitmap, 0, 0)
      const text = decodeCanvas(canvas)
      if (!text) return setError(t('No QR code found in that image. Try a clearer screenshot.'))
      await importText(text)
    } catch (e) {
      setError(e instanceof Error ? e.message : String(e))
    }
  }

  const startCamera = async () => {
    setError(undefined)
    try {
      const stream = await navigator.mediaDevices.getUserMedia({ video: { facingMode: 'environment' } })
      streamRef.current = stream
      setCamera(true)
      requestAnimationFrame(() => {
        if (videoRef.current) {
          videoRef.current.srcObject = stream
          void videoRef.current.play()
        }
      })
      const canvas = document.createElement('canvas')
      const tick = () => {
        if (!streamRef.current) return
        const video = videoRef.current
        if (video && video.videoWidth) {
          canvas.width = video.videoWidth
          canvas.height = video.videoHeight
          canvas.getContext('2d')?.drawImage(video, 0, 0)
          const text = decodeCanvas(canvas)
          if (text) {
            void importText(text)
            return
          }
        }
        requestAnimationFrame(tick)
      }
      requestAnimationFrame(tick)
    } catch {
      setError(t('No camera available or permission was refused. Import a QR image file instead.'))
    }
  }

  return (
    <Dialog open onOpenChange={(open) => !open && (stopCamera(), onClose())}>
      <DialogContent>
        <DialogHeader>
          <DialogTitle>{t('Scan QR code')}</DialogTitle>
          <DialogDescription>{t('Import a QR image file (a screenshot works), or scan with the camera if this computer has one. The code is read on this computer only.')}</DialogDescription>
        </DialogHeader>
        {camera && <video ref={videoRef} className="w-full rounded-lg" muted playsInline />}
        {error && <p className="text-destructive text-sm">{error}</p>}
        <div className="flex flex-wrap gap-2">
          <label className="inline-flex cursor-pointer items-center gap-2 rounded-md border px-3 py-2 text-sm font-medium hover:bg-muted/40">
            <ImageUp className="size-4" />
            {t('Import QR image…')}
            <input
              type="file"
              accept="image/*"
              className="hidden"
              onChange={(e) => {
                const file = e.target.files?.[0]
                if (file) void fromFile(file)
                e.target.value = ''
              }}
            />
          </label>
          {!camera ? (
            <Button variant="outline" onClick={startCamera}>
              <Camera />
              {t('Use camera')}
            </Button>
          ) : (
            <Button variant="outline" onClick={stopCamera}>
              {t('Stop camera')}
            </Button>
          )}
        </div>
        <DialogFooter>
          <Button variant="ghost" onClick={() => (stopCamera(), onClose())}>
            {t('Cancel')}
          </Button>
        </DialogFooter>
      </DialogContent>
    </Dialog>
  )
}
