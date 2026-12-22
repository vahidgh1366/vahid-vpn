// Startup popup: the panel's remote announcement (image, buttons, frequency) or, when there
// is none due, the account announcement. Dismissing is remembered by the main process.
import { Megaphone } from 'lucide-react'
import type { AccountInfo, RemoteAnnouncement } from '../../../shared/types'
import { t } from '@/i18n'
import { Emoji } from '@/components/Emoji'
import { Button } from '@/components/ui/button'
import { Dialog, DialogContent, DialogDescription, DialogFooter, DialogHeader, DialogTitle } from '@/components/ui/dialog'

export function AnnouncementDialog({
  account,
  remote,
  dismiss,
  dismissRemote,
  open
}: {
  account: AccountInfo
  remote: RemoteAnnouncement | null
  dismiss: (id: number | string) => void
  dismissRemote: (a: RemoteAnnouncement) => void
  open: (url: string) => void
}) {
  if (remote) {
    const a = remote
    const close = () => dismissRemote(a)
    const act = (url?: string) => {
      if (url) open(url)
      close()
    }
    return (
      <Dialog open onOpenChange={(o) => !o && close()}>
        <DialogContent className="overflow-hidden sm:max-w-md">
          {a.imageUrl ? (
            <img src={a.imageUrl} alt="" className="-mx-6 -mt-6 mb-1 max-h-56 w-[calc(100%+3rem)] object-cover" onError={(e) => (e.currentTarget.style.display = 'none')} />
          ) : (
            <div aria-hidden className="pointer-events-none absolute inset-x-0 top-0 h-44 bg-[radial-gradient(ellipse_at_top,#F2B53A_0%,transparent_70%)] opacity-25" />
          )}
          <DialogHeader className="relative items-center text-center sm:text-center">
            {!a.imageUrl && <Emoji name="megaphone" className="my-1 size-24" />}
            <DialogTitle className="flex items-center gap-2">
              <Megaphone className="text-brand size-5" />
              {a.title || t('Announcement')}
            </DialogTitle>
            {a.body && <DialogDescription className="whitespace-pre-wrap">{a.body}</DialogDescription>}
          </DialogHeader>
          <DialogFooter className="sm:justify-center">
            {a.secondaryText && a.secondaryUrl && (
              <Button variant="outline" onClick={() => act(a.secondaryUrl)}>
                {a.secondaryText}
              </Button>
            )}
            {a.primaryText && a.primaryUrl ? (
              <Button onClick={() => act(a.primaryUrl)}>{a.primaryText}</Button>
            ) : (
              <Button onClick={close}>{t('Got it')}</Button>
            )}
          </DialogFooter>
        </DialogContent>
      </Dialog>
    )
  }
  const a = account.announcement
  if (!a) return null
  const close = () => dismiss(a.id)
  return (
    <Dialog open onOpenChange={(o) => !o && close()}>
      <DialogContent className="overflow-hidden sm:max-w-md">
        <div aria-hidden className="pointer-events-none absolute inset-x-0 top-0 h-44 bg-[radial-gradient(ellipse_at_top,#F2B53A_0%,transparent_70%)] opacity-25" />
        <DialogHeader className="relative items-center text-center sm:text-center">
          <Emoji name="megaphone" className="my-1 size-24" />
          <DialogTitle className="flex items-center gap-2">
            <Megaphone className="text-brand size-5" />
            {a.title || t('Announcement')}
          </DialogTitle>
          {a.body && <DialogDescription className="whitespace-pre-wrap">{a.body}</DialogDescription>}
        </DialogHeader>
        <DialogFooter className="sm:justify-center">
          <Button onClick={close}>{t('Got it')}</Button>
        </DialogFooter>
      </DialogContent>
    </Dialog>
  )
}
