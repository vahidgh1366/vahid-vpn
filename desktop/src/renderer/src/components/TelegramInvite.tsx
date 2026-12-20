// Asks once, a little after Bridge opens, whether the user wants to follow the Telegram channel
// for news and updates. Settings keeps a link to it for later.
import { useEffect, useState } from 'react'
import { Send } from 'lucide-react'
import { Emoji } from '@/components/Emoji'
import { t } from '@/i18n'
import { Button } from '@/components/ui/button'
import { Dialog, DialogContent, DialogDescription, DialogFooter, DialogHeader, DialogTitle } from '@/components/ui/dialog'

export const TELEGRAM_CHANNEL = 'https://t.me/Bridge_solution'
/** Vahid's channel, until the account panel says otherwise (private edition). */
export const TELEGRAM_CHANNEL_2 = 'https://t.me/fcsignal_crypto'
export const CREATOR_SITE = 'https://vahidgheiby.ir'
let vahidChannel = TELEGRAM_CHANNEL_2
/** The panel's channel_url replaces Vahid's link everywhere; Bridge_solution stays. */
export function setVahidChannel(url: string | undefined): void {
  try {
    const u = new URL(url ?? '')
    vahidChannel = u.protocol === 'https:' ? u.toString() : TELEGRAM_CHANNEL_2
  } catch {
    vahidChannel = TELEGRAM_CHANNEL_2
  }
}
export function getVahidChannel(): string {
  return vahidChannel
}
/** "@name" for a t.me link, else the link without its scheme. */
export function channelHandle(url: string): string {
  try {
    const u = new URL(url)
    if (u.hostname === 't.me' || u.hostname === 'telegram.me') return '@' + u.pathname.replace(/^\//, '')
    return u.hostname + u.pathname
  } catch {
    return url
  }
}
const ASKED = 'bridge.telegramAsked'
/** Long enough that it doesn't get in the way of whatever the user opened Bridge to do. */
const DELAY_MS = 8_000

/** Opens the channel in the user's browser or Telegram (the main process opens links outside Bridge). */
export function openTelegram(): void {
  window.open(TELEGRAM_CHANNEL, '_blank')
}
export function openTelegram2(): void {
  window.open(vahidChannel, '_blank')
}
export function openCreatorSite(): void {
  window.open(CREATOR_SITE, '_blank')
}

export function TelegramInvite({ channelUrl }: { channelUrl?: string }) {
  const [open, setOpen] = useState(false)
  useEffect(() => {
    if (localStorage.getItem(ASKED)) return
    const timer = setTimeout(() => setOpen(true), DELAY_MS)
    return () => clearTimeout(timer)
  }, [])
  const close = () => {
    localStorage.setItem(ASKED, '1')
    setOpen(false)
  }

  return (
    <Dialog open={open} onOpenChange={(o) => !o && close()}>
      <DialogContent className="overflow-hidden sm:max-w-md">
        {/* A soft glow behind the megaphone, in its own gold. */}
        <div aria-hidden className="pointer-events-none absolute inset-x-0 top-0 h-44 bg-[radial-gradient(ellipse_at_top,#F2B53A_0%,transparent_70%)] opacity-25" />
        <DialogHeader className="relative items-center text-center sm:text-center">
          <Emoji name="megaphone" className="my-1 size-24" />
          <DialogTitle>{'Vahid VPN Bridge Private — Telegram'}</DialogTitle>
          <DialogDescription>{t('News, new versions, and new ways through the filtering reach the channel first.')}</DialogDescription>
        </DialogHeader>
        <div dir="ltr" className="text-muted-foreground text-center font-mono text-xs">
          t.me/Bridge_solution · {channelHandle(channelUrl || TELEGRAM_CHANNEL_2)}
        </div>
        <DialogFooter className="sm:justify-center">
          <Button variant="ghost" onClick={close}>
            {t('Not now')}
          </Button>
          <Button
            className="bg-[#229ED9] text-white hover:bg-[#229ED9]/90"
            onClick={() => {
              openTelegram()
              close()
            }}
          >
            <Send />
            {t('Join the channel')}
          </Button>
        </DialogFooter>
      </DialogContent>
    </Dialog>
  )
}
