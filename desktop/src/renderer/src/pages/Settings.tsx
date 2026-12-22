import { useEffect, useState, type ReactNode } from 'react'
import { LoaderCircle, Send } from 'lucide-react'
import { channelHandle, openCreatorSite, openTelegram, openTelegram2 } from '@/components/TelegramInvite'
import type { AntiDpiManual, AntiDpiMode, CrashReportInfo, Settings, UpdateStatus } from '../../../shared/types'
import { LAN_USER } from '../../../shared/lan'
import { ago } from '../format'
import { api, type PageProps } from '../App'
import { cn } from '@/lib/utils'
import { t } from '@/i18n'
import { PageHeader } from '@/components/common'
import { Button } from '@/components/ui/button'
import { Card, CardContent, CardDescription, CardHeader, CardTitle } from '@/components/ui/card'
import { Input, Textarea } from '@/components/ui/input'
import { Select, SelectContent, SelectItem, SelectTrigger, SelectValue } from '@/components/ui/select'
import { Switch } from '@/components/ui/switch'
import { ANTI_DPI_LABELS } from '@/components/AntiDpi'
import { PATTNG_SECTIONS, PATTNG_SETTINGS } from '../../../shared/pattng'
import { Badge } from '@/components/ui/badge'

export function SettingsPage({ state, status, update, account, run, go }: PageProps) {
  const [draft, setDraft] = useState<Settings>(state.settings)
  useEffect(() => setDraft(state.settings), [state.settings])

  const lan = status.state === 'running' ? status.lan : undefined
  const dirty = JSON.stringify(draft) !== JSON.stringify(state.settings)
  const set = <K extends keyof Settings>(k: K, v: Settings[K]) => setDraft((d) => ({ ...d, [k]: v }))

  return (
    <div className={cn(dirty && 'pb-20')}>
      <PageHeader title={t('Settings')} description={t('Changes reconnect Bridge if it\'s connected.')} />

      <div className="flex flex-col gap-4">
        <Card>
          <CardHeader>
            <CardTitle>{t('Appearance')}</CardTitle>
          </CardHeader>
          <CardContent className="divide-y">
            <Row title={t('App language')} description={t('Persian reads right to left. Logs and server names stay as they are.')}>
              <Select value={draft.language} onValueChange={(v) => set('language', v as Settings['language'])}>
                <SelectTrigger className="w-40">
                  <SelectValue />
                </SelectTrigger>
                <SelectContent>
                  <SelectItem value="en">English</SelectItem>
                  <SelectItem value="fa">فارسی</SelectItem>
                </SelectContent>
              </Select>
            </Row>
            <Row title={t('Connect button')} description={t('Dashboard: a round key with a status light that turns green when connected. Classic: the glowing blue button.')}>
              <Select value={draft.buttonStyle} onValueChange={(v) => set('buttonStyle', v as Settings['buttonStyle'])}>
                <SelectTrigger className="w-40">
                  <SelectValue />
                </SelectTrigger>
                <SelectContent>
                  <SelectItem value="dashboard">{t('Dashboard')}</SelectItem>
                  <SelectItem value="classic">{t('Classic')}</SelectItem>
                </SelectContent>
              </Select>
            </Row>
          </CardContent>
        </Card>

        <Card>
          <CardHeader>
            <CardTitle>{t('Routing')}</CardTitle>
            <CardDescription>{t('What goes through the VPN besides your app rules.')}</CardDescription>
          </CardHeader>
          <CardContent className="divide-y">
            <Row title={t('Open Iranian sites directly')} description={t('.ir domains and Iran\'s IP / domain lists skip the VPN, so local sites stay fast and reachable.')}>
              <Switch checked={draft.bypassIran} onCheckedChange={(v) => set('bypassIran', v)} />
            </Row>
          </CardContent>
        </Card>

        <Card>
          <CardHeader>
            <CardTitle>{t('Discord')}</CardTitle>
            <CardDescription>{t('Bridge talks to the Discord app on this PC only; nothing is sent anywhere else.')}</CardDescription>
          </CardHeader>
          <CardContent className="divide-y">
            <Row
              title={t('Show in Discord')}
              description={t('While connected, your Discord profile shows the server you\'re on, the mode, where traffic exits (with its flag) and for how long. Your IP address isn\'t shown. Friends will see that you use a VPN.')}
            >
              <Switch checked={draft.showInDiscord} onCheckedChange={(v) => set('showInDiscord', v)} />
            </Row>
          </CardContent>
        </Card>

        <Card>
          <CardHeader>
            <CardTitle>{t('Servers')}</CardTitle>
            <CardDescription>{t('Keeping ping results fresh. Pick “Auto” in the server list on the Dashboard to always use the best one.')}</CardDescription>
          </CardHeader>
          <CardContent className="divide-y">
            <Row title={t('Ping servers automatically')} description={t('Tests every server when Bridge starts, after subscription updates and every 10 minutes. Uses a little traffic on each server.')}>
              <Switch checked={draft.autoPing} onCheckedChange={(v) => set('autoPing', v)} />
            </Row>
            <Row
              title={t('Ways for days when the internet is cut off')}
              description={t('Adds a section to the Servers page: emergency mode, a kit to take along, and ways to set up beforehand. Hiding it removes nothing you set up.')}
            >
              <Switch checked={draft.cutoffWays} onCheckedChange={(v) => set('cutoffWays', v)} />
            </Row>
          </CardContent>
        </Card>

        <Card>
          <CardHeader>
            <CardTitle>{t('DNS and compatibility')}</CardTitle>
            <CardDescription>{t('For Per-App and Full VPN. The defaults suit a PC with no other VPN or game tool open. If you use one, like EZConnect, choose Real IPs and turn Strict mode off.')}</CardDescription>
          </CardHeader>
          <CardContent className="divide-y">
            <Row title={t('DNS mode')} description={t('FakeIP answers instantly and lets the VPN server look up sites, but breaks tools that pick traffic by IP. Real IPs keep tools like EZConnect working.')}>
              <Select value={draft.dnsMode} onValueChange={(v) => set('dnsMode', v as Settings['dnsMode'])}>
                <SelectTrigger className="w-56">
                  <SelectValue />
                </SelectTrigger>
                <SelectContent>
                  <SelectItem value="fakeip">{t('FakeIP (default)')}</SelectItem>
                  <SelectItem value="real">{t('Real IPs (for other tools)')}</SelectItem>
                </SelectContent>
              </Select>
            </Row>
            <Row title={t('Strict mode')} description={t('Blocks DNS outside Bridge\'s adapter to stop leaks and censored answers. Turn it off if another VPN or game tool is open.')}>
              <Switch checked={draft.strictRoute} onCheckedChange={(v) => set('strictRoute', v)} />
            </Row>
          </CardContent>
        </Card>

        <Card>
          <CardHeader>
            <CardTitle>{t('VPN adapter')}</CardTitle>
            <CardDescription>{t('For Per-App and Full VPN. Use the speed test on the Tools page to compare.')}</CardDescription>
          </CardHeader>
          <CardContent className="divide-y">
            <Row title={t('Network stack')} description={t('How the adapter hands traffic to Bridge. Which one is fastest depends on the PC, so change it only if the speed test says the adapter is costing speed.')}>
              <Select value={draft.tunStack} onValueChange={(v) => set('tunStack', v as Settings['tunStack'])}>
                <SelectTrigger className="w-56">
                  <SelectValue />
                </SelectTrigger>
                <SelectContent>
                  <SelectItem value="mixed">{t('Mixed (default)')}</SelectItem>
                  <SelectItem value="system">System</SelectItem>
                  <SelectItem value="gvisor">gVisor</SelectItem>
                </SelectContent>
              </Select>
            </Row>
            <Row title={t('MTU')} description={t('Empty is automatic (9000), which suits most networks. Find MTU on the Tools page measures your line. Allowed: 1280 to 9000.')}>
              <Input
                type="number"
                min={1280}
                max={9000}
                placeholder={t('Automatic')}
                className="tabular w-28"
                value={draft.tunMtu || ''}
                onChange={(e) => set('tunMtu', Number(e.target.value) || 0)}
              />
            </Row>
          </CardContent>
        </Card>

        <Card>
          <CardHeader>
            <CardTitle>{t('Local proxy')}</CardTitle>
            <CardDescription>{t('SOCKS5 and HTTP on 127.0.0.1, available in every mode.')}</CardDescription>
          </CardHeader>
          <CardContent className="divide-y">
            <Row title={t('Port')} description={t('Point apps here in Proxy only mode, e.g. Telegram\'s proxy settings.')}>
              <Input type="number" min={1024} max={65535} className="tabular w-28" value={draft.mixedPort} onChange={(e) => set('mixedPort', Number(e.target.value))} />
            </Row>
            <Row title={t('Local proxy username')} description={t('Optional. When set, apps using the local proxy must sign in with this username and password.')}>
              <Input dir="ltr" className="w-44" autoComplete="off" value={draft.localProxyUser} onChange={(e) => set('localProxyUser', e.target.value)} />
            </Row>
            <Row title={t('Local proxy password')} description={t('Stored on this computer only.')}>
              <Input dir="ltr" type="password" className="w-44" autoComplete="off" value={draft.localProxyPassword} onChange={(e) => set('localProxyPassword', e.target.value)} />
            </Row>
          </CardContent>
        </Card>

        <Card>
          <CardHeader>
            <CardTitle>{t('Share with other devices')}</CardTitle>
            <CardDescription>{t('Phones, TVs and computers on the same modem or cable use this computer\'s VPN while Bridge is connected.')}</CardDescription>
          </CardHeader>
          <CardContent className="divide-y">
            <Row title={t('Share over LAN')} description={t('Works in every mode. Only devices on your own network get in, and they can\'t reach this computer\'s files or your modem through it.')}>
              <Switch checked={draft.lanShare} onCheckedChange={(v) => set('lanShare', v)} />
            </Row>
            {draft.lanShare && (
              <>
                <Row title={t('Password')} description={t('Turn it on if people you don\'t know use this network. Not every device can enter one: Android\'s Wi-Fi settings can\'t.')}>
                  <div className="flex items-center gap-3">
                    {draft.lanPassword && <span dir="ltr" className="font-mono text-xs select-text">{`${LAN_USER} / ${draft.lanPassword}`}</span>}
                    <Switch checked={!!draft.lanPassword} onCheckedChange={(v) => set('lanPassword', v ? newPassword() : '')} />
                  </div>
                </Row>
                <div className="space-y-2 py-4 text-xs leading-relaxed last:pb-0">
                  <div className="text-sm font-medium">{t('On the other device')}</div>
                  <p className="text-muted-foreground">{t('Open the settings of its Wi-Fi or network, set the proxy to Manual, and enter:')}</p>
                  {lan?.addresses.length ? (
                    <ul className="space-y-1">
                      {lan.addresses.map((a) => (
                        <li key={a}>
                          {t('Address')} <b dir="ltr" className="font-mono select-text">{a}</b> · {t('Port')} <b dir="ltr" className="font-mono select-text">{lan.port}</b>
                        </li>
                      ))}
                    </ul>
                  ) : (
                    <p>{lan ? t('This computer has no address on a local network right now.') : t('The address shows here once you save and connect.')}</p>
                  )}
                  <p className="text-muted-foreground">{t('Apps that ignore the device\'s proxy, and devices without a proxy setting (most game consoles\' games, some TVs), stay on their normal internet. Telegram has its own SOCKS5 setting for the same address.')}</p>
                </div>
              </>
            )}
          </CardContent>
        </Card>

        <Card>
          <CardHeader>
            <CardTitle>{t('Anti-DPI fragmentation')}</CardTitle>
            <CardDescription>{t('Splits the TLS hello so filtering cannot read the server name in one packet. Off by default. This is the global default; each config can override it in its own menu on the Servers page, where it can also be tested with automatic rollback.')}</CardDescription>
          </CardHeader>
          <CardContent className="divide-y">
            <Row title={t('Global default mode')} description={t('Record splits the hello into TLS records (try this first). TCP splits it into TCP segments. Xray manual uses your own fragment sizes on the Xray core.')}>
              <Select value={draft.antiDpiDefault} onValueChange={(v) => set('antiDpiDefault', v as AntiDpiMode)}>
                <SelectTrigger className="w-56">
                  <SelectValue />
                </SelectTrigger>
                <SelectContent>
                  {(Object.keys(ANTI_DPI_LABELS) as AntiDpiMode[]).map((m) => (
                    <SelectItem key={m} value={m}>
                      {t(ANTI_DPI_LABELS[m])}
                    </SelectItem>
                  ))}
                </SelectContent>
              </Select>
            </Row>
            {draft.antiDpiDefault === 'xray' && (
              <Row title={t('Xray fragment values')} description={t('Packets: tlshello or a range like 1-3. Length in bytes, delay in milliseconds; ranges like 100-200.')}>
                <div className="flex gap-2">
                  {(['packets', 'length', 'delay'] as (keyof AntiDpiManual)[]).map((key) => (
                    <Input
                      key={key}
                      dir="ltr"
                      aria-label={key}
                      className="w-24 font-mono text-xs"
                      value={draft.antiDpiManual[key]}
                      spellCheck={false}
                      onChange={(e) => set('antiDpiManual', { ...draft.antiDpiManual, [key]: e.target.value })}
                    />
                  ))}
                </div>
              </Row>
            )}
          </CardContent>
        </Card>

        <CrashReportCard run={run} />

        <Card>
          <CardHeader>
            <CardTitle>{t('Diagnostics')}</CardTitle>
            <CardDescription>{t('For latency tests, health checks and logs.')}</CardDescription>
          </CardHeader>
          <CardContent className="divide-y">
            <Row title={t('Test URL')} description={t('Fetched through each server for latency and health. Should return quickly and be reachable through the VPN.')}>
              <Input className="w-80 font-mono text-xs" value={draft.testUrl} onChange={(e) => set('testUrl', e.target.value)} />
            </Row>
            <Row title={t('Core log level')} description={t('Debug is very detailed; use it only while chasing a problem.')}>
              <Select value={draft.logLevel} onValueChange={(v) => set('logLevel', v as Settings['logLevel'])}>
                <SelectTrigger className="w-32">
                  <SelectValue />
                </SelectTrigger>
                <SelectContent>
                  {(['debug', 'info', 'warn', 'error'] as const).map((l) => (
                    <SelectItem key={l} value={l}>
                      {l}
                    </SelectItem>
                  ))}
                </SelectContent>
              </Select>
            </Row>
          </CardContent>
        </Card>

        <Card>
          <CardHeader>
            <CardTitle>{'Proxy Chain — کانفیگ پیش‌فرض زنجیره'}</CardTitle>
            <CardDescription>{'اول سرویس رایگان وصل می‌شود، بعد کانفیگ شخصی شما از داخل آن؛ آی‌پی خروجی نهایی آی‌پی سرور شخصی شماست. این کانفیگ پیش‌فرض زنجیره است و در «اتصال پیشرفته» از قبل انتخاب شده می‌آید. هیچ کانفیگی داخل برنامه هاردکد نشده است.'}</CardDescription>
          </CardHeader>
          <CardContent className="divide-y">
            <Row title={'کانفیگ پیش‌فرض زنجیره (Default chain config)'} description={'از بین کانفیگ‌های شخصی/اشتراک خودتان انتخاب کنید؛ با تست سرعت در صفحه ابزارها سریع‌ترین را پیدا کنید.'}>
              <Select value={draft.defaultChainServerId || 'none'} onValueChange={(v) => set('defaultChainServerId', v === 'none' ? '' : v)}>
                <SelectTrigger className="w-56"><SelectValue /></SelectTrigger>
                <SelectContent>
                  <SelectItem value="none">{'— انتخاب نشده —'}</SelectItem>
                  {state.servers.filter((x) => !x.way && !x.firefox && x.engine !== 'aether' && !x.publicConfig).map((x) => (
                    <SelectItem key={x.id} value={x.id}>{x.name}</SelectItem>
                  ))}
                </SelectContent>
              </Select>
            </Row>
          </CardContent>
        </Card>


        <Card>
          <CardHeader>
            <CardTitle>{t('Main menu')}</CardTitle>
            <CardDescription>{t('The Android main menu, on desktop pages.')}</CardDescription>
          </CardHeader>
          <CardContent className="flex flex-wrap gap-2">
            <Button variant="outline" size="sm" onClick={() => go('servers')}>{t('Subscriptions')}</Button>
            <Button variant="outline" size="sm" onClick={() => go('apps')}>{t('Per-app proxy')}</Button>
            <Button variant="outline" size="sm" onClick={() => document.getElementById('pattng-routing')?.scrollIntoView({ behavior: 'smooth' })}>{t('Routing')}</Button>
            <Button variant="outline" size="sm" onClick={openTelegram}>{t('Telegram channel')}</Button>
            <Button variant="outline" size="sm" onClick={() => go('logs')}>{t('Logcat')}</Button>
            <Button variant="outline" size="sm" onClick={() => run(() => api.checkUpdate())}>{t('Check for updates')}</Button>
            <Button variant="outline" size="sm" onClick={() => document.getElementById('pattng-backup')?.scrollIntoView({ behavior: 'smooth' })}>{t('Backup & restore')}</Button>
            <Button variant="outline" size="sm" onClick={() => document.getElementById('about-updates')?.scrollIntoView({ behavior: 'smooth' })}>{t('About')}</Button>
          </CardContent>
        </Card>

        <Card id="pattng-routing">
          <CardHeader>
            <CardTitle>{t('Routing rules (PattNG)')}</CardTitle>
            <CardDescription>{t('Applied by sing-box on every connection. One entry per line.')}</CardDescription>
          </CardHeader>
          <CardContent className="flex flex-col gap-4">
            <div className="flex flex-col gap-1.5">
              <div className="text-sm font-medium">{t('Direct domains')}</div>
              <Textarea rows={3} dir="ltr" className="font-mono text-xs" placeholder={'example.ir\nbank.example.com'} value={draft.routingDirect} onChange={(e) => set('routingDirect', e.target.value)} spellCheck={false} />
            </div>
            <div className="flex flex-col gap-1.5">
              <div className="text-sm font-medium">{t('Proxy domains')}</div>
              <Textarea rows={3} dir="ltr" className="font-mono text-xs" placeholder={'youtube.com'} value={draft.routingProxy} onChange={(e) => set('routingProxy', e.target.value)} spellCheck={false} />
            </div>
            <div className="flex flex-col gap-1.5">
              <div className="text-sm font-medium">{t('Custom routing rules')}</div>
              <p className="text-muted-foreground text-xs">{t('Syntax: domain:example.com -> direct · domain-full:www.example.com -> proxy · domain-keyword:video -> proxy · ip:1.2.3.0/24 -> direct · port:853 -> block · network:udp -> proxy · protocol:dns -> direct')}</p>
              <Textarea rows={4} dir="ltr" className="font-mono text-xs" placeholder={'domain:example.com -> direct'} value={draft.customRules} onChange={(e) => set('customRules', e.target.value)} spellCheck={false} />
            </div>
          </CardContent>
        </Card>

        {PATTNG_SECTIONS.map((section) => (
          <Card key={section}>
            <CardHeader>
              <CardTitle>{t('PattNG settings')} — {t(section)}</CardTitle>
              <CardDescription>{t('Same sections as Android. “Stored only” means the bundled desktop core has no equivalent yet: the value is kept in your profile and labelled, never claimed as executed.')}</CardDescription>
            </CardHeader>
            <CardContent className="divide-y">
              {PATTNG_SETTINGS.filter((x) => x.section === section).map((x) => {
                const value = draft.pattng?.[x.key] ?? x.def
                const setPattng = (v: string) => set('pattng', { ...draft.pattng, [x.key]: v })
                return (
                  <Row
                    key={x.key}
                    title={
                      <span className="flex flex-wrap items-center gap-2">
                        {t(x.label)}
                        <Badge variant={x.wired === 'runtime' ? 'secondary' : 'outline'}>{x.wired === 'runtime' ? t('Active') : t('Stored only')}</Badge>
                      </span>
                    }
                    description={x.hint ? t(x.hint) : undefined}
                  >
                    {x.kind === 'bool' ? (
                      <Switch checked={value === 'true'} onCheckedChange={(v) => setPattng(v ? 'true' : 'false')} />
                    ) : x.kind === 'select' ? (
                      <Select value={value === '' ? '__default' : value} onValueChange={(v) => setPattng(v === '__default' ? '' : v)}>
                        <SelectTrigger className="w-44"><SelectValue /></SelectTrigger>
                        <SelectContent>
                          {[...new Set([...(x.options ?? []), value])].map((option) => (
                            <SelectItem key={option || '__default'} value={option === '' ? '__default' : option}>{option === '' ? t('(default)') : option}</SelectItem>
                          ))}
                        </SelectContent>
                      </Select>
                    ) : x.kind === 'multiline' ? (
                      <Textarea rows={3} dir="ltr" className="w-72 font-mono text-xs" value={value} onChange={(e) => setPattng(e.target.value)} spellCheck={false} />
                    ) : (
                      <Input dir="ltr" type={x.kind === 'password' ? 'password' : x.kind === 'number' ? 'number' : 'text'} autoComplete="off" className="w-56" value={value} onChange={(e) => setPattng(e.target.value)} />
                    )}
                  </Row>
                )
              })}
            </CardContent>
          </Card>
        ))}

        <Card id="pattng-backup">
          <CardHeader>
            <CardTitle>{t('Backup & restore')}</CardTitle>
            <CardDescription>{t('Copy every config link, or move them through a file. Links contain their keys — keep the backup private. WebDAV backup is Android-only for now and is listed as a gap, not faked here.')}</CardDescription>
          </CardHeader>
          <CardContent className="flex flex-wrap gap-2">
            <Button variant="outline" size="sm" onClick={() => run(() => navigator.clipboard.writeText(state.servers.filter((x) => x.link && !x.way && x.engine !== 'aether').map((x) => x.link).join('\n')), () => t('All config links copied'))}>
              {t('Copy all config links')}
            </Button>
            <Button
              variant="outline"
              size="sm"
              onClick={() =>
                run(async () => {
                  const text = state.servers.filter((x) => x.link && !x.way && x.engine !== 'aether').map((x) => x.link).join('\n')
                  const url = URL.createObjectURL(new Blob([text], { type: 'text/plain' }))
                  const a = document.createElement('a')
                  a.href = url
                  a.download = 'vahid-vpn-bridge-backup.txt'
                  a.click()
                  URL.revokeObjectURL(url)
                }, () => t('Backup file saved'))
              }
            >
              {t('Export backup file')}
            </Button>
            <Button
              variant="outline"
              size="sm"
              onClick={() =>
                run(
                  async () => {
                    const text = await navigator.clipboard.readText()
                    if (!text.trim()) throw new Error(t('Clipboard is empty'))
                    return api.importText(text)
                  },
                  (r) => (r.added === 1 ? t('1 server added') : t('{n} servers added', { n: r.added }))
                )
              }
            >
              {t('Restore from clipboard')}
            </Button>
            <label className="inline-flex cursor-pointer items-center gap-2 rounded-md border px-3 py-1.5 text-sm font-medium hover:bg-muted/40">
              {t('Import backup file')}
              <input
                type="file"
                accept=".txt,.conf,.json,text/plain"
                className="hidden"
                onChange={(e) => {
                  const file = e.target.files?.[0]
                  e.target.value = ''
                  if (file)
                    void run(
                      async () => api.importText(await file.text()),
                      (r) => (r.added === 1 ? t('1 server added') : t('{n} servers added', { n: r.added }))
                    )
                }}
              />
            </label>
          </CardContent>
        </Card>

        <Card id="about-updates">
          <CardHeader>
            <CardTitle>{t('About and updates')}</CardTitle>
            <CardDescription>{'Vahid VPN Bridge خصوصی — سازنده: وحید غیبی · vahidgheiby.ir'}</CardDescription>
          </CardHeader>
          <CardContent className="divide-y">
            <Row title={`Vahid VPN Bridge Private ${update.current}`} description={updateText(update)}>
              <div className="flex flex-wrap items-center gap-2">
                {(update.state === 'available' || (update.state === 'error' && update.update)) && (
                  <>
                    <Button size="sm" onClick={() => run(() => api.installUpdate())}>
                      {t('Download and update')}{" "}{update.update!.version}
                    </Button>
                    {update.state === 'available' && !update.snoozed && (
                      <Button variant="ghost" size="sm" onClick={() => run(() => api.snoozeUpdate())}>
                        {t('Later')}
                      </Button>
                    )}
                  </>
                )}
                <Button variant="outline" size="sm" disabled={['checking', 'downloading', 'installing'].includes(update.state)} onClick={() => run(() => api.checkUpdate())}>
                  {update.state === 'checking' && <LoaderCircle className="animate-spin" />}
                  {t('Check for updates')}
                </Button>
              </div>
            </Row>
            <Row title={'سازنده: وحید غیبی'} description={'Vahid VPN Bridge خصوصی ساخته‌ی وحید غیبی است. سایت سازنده: vahidgheiby.ir'}>
              <Button variant="outline" size="sm" onClick={openCreatorSite}>vahidgheiby.ir</Button>
            </Row>
            <Row title={t('Telegram channel')} description={'کانال Bridge: t.me/Bridge_solution'}>
              <Button variant="outline" size="sm" onClick={openTelegram}>
                <Send />
                {'@Bridge_solution'}
              </Button>
            </Row>
            <Row title={'کانال تلگرام وحید'} description={`${t('Set by your account panel')}: ${account.channelUrl.replace(/^https:\/\//, '')}`}>
              <Button variant="outline" size="sm" onClick={openTelegram2}>
                <Send />
                {channelHandle(account.channelUrl)}
              </Button>
            </Row>
            <Row
              title={t('Cores')}
              description={t('sing-box (GPL-3.0) and Xray-core (MPL-2.0) run your servers. Free WARP runs on Aether by CluvexStudio (AGPL-3.0, unmodified; source github.com/CluvexStudio/Aether, channel t.me/CluvexStudio).')}
            >
              {null}
            </Row>
          </CardContent>
        </Card>
      </div>

      {dirty && (
        <div className="bg-popover/95 fixed bottom-5 left-1/2 z-40 flex -translate-x-1/2 items-center gap-4 rounded-xl border px-4 py-3 shadow-2xl backdrop-blur [margin-left:7rem] rtl:[margin-left:-7rem]">
          <span className="text-sm">{t('You have unsaved changes')}</span>
          <Button variant="ghost" size="sm" onClick={() => setDraft(state.settings)}>
            {t('Discard')}
          </Button>
          <Button size="sm" onClick={() => run(() => api.updateSettings(draft), () => t('Settings saved'))}>
            {t('Save changes')}
          </Button>
        </div>
      )}
    </div>
  )
}

function CrashReportCard({ run }: { run: PageProps['run'] }) {
  const [info, setInfo] = useState<CrashReportInfo>()
  const [preview, setPreview] = useState<string>()
  const [note, setNote] = useState('')
  const [busy, setBusy] = useState<'preview' | 'send'>()
  useEffect(() => {
    void api.getCrashReport().then(setInfo).catch(() => undefined)
  }, [])
  const loadPreview = async () => {
    setBusy('preview')
    await run(
      () => api.getCrashReport(note.trim() || undefined),
      (r) => {
        setInfo(r)
        setPreview(r.preview)
        return t('Preview ready — nothing has been sent')
      }
    )
    setBusy(undefined)
  }
  const send = async () => {
    if (!preview) return
    setBusy('send')
    let ok = false
    await run(
      () => api.sendCrashReport(note.trim() || undefined, preview),
      () => ((ok = true), t('Report sent. Thank you.'))
    )
    setBusy(undefined)
    if (ok) {
      setPreview(undefined)
      setNote('')
      setInfo(await api.getCrashReport().catch(() => undefined))
    }
  }
  return (
    <Card>
      <CardHeader>
        <CardTitle>{t('Crash and bug report')}</CardTitle>
        <CardDescription>{t('If Bridge crashes, it only remembers it on this computer. Nothing is ever sent by itself: preview the exact cleaned text first, then press Send only if you agree. Server names, links, keys and addresses are removed from the preview.')}</CardDescription>
      </CardHeader>
      <CardContent className="flex flex-col gap-3">
        {info?.pending && (
          <p className="bg-muted/60 rounded-lg px-3 py-2 text-sm">
            {t('A crash was recorded on {when}: {message}', { when: new Date(info.pending.at).toLocaleString(), message: info.pending.message })}
          </p>
        )}
        <Textarea rows={2} value={note} onChange={(e) => { setNote(e.target.value); setPreview(undefined) }} placeholder={t('What happened? (optional)')} />
        {preview && (
          <pre dir="ltr" className="bg-muted/40 max-h-72 overflow-auto rounded-lg border p-3 font-mono text-[11px] leading-relaxed whitespace-pre-wrap select-text">
            {preview}
          </pre>
        )}
        <div className="flex flex-wrap gap-2">
          <Button variant="outline" disabled={!!busy} onClick={loadPreview}>
            {busy === 'preview' && <LoaderCircle className="animate-spin" />}
            {t('Preview cleaned report')}
          </Button>
          <Button disabled={!!busy || !preview} onClick={send}>
            {busy === 'send' && <LoaderCircle className="animate-spin" />}
            {t('Send this exact report')}
          </Button>
        </div>
      </CardContent>
    </Card>
  )
}

/** Easy to type on a phone: no letters or digits that look alike. */
function newPassword(): string {
  const from = 'abcdefghjkmnpqrstuvwxyz23456789'
  return Array.from(crypto.getRandomValues(new Uint32Array(10)), (n) => from[n % from.length]).join('')
}

function updateText(u: UpdateStatus): string {
  switch (u.state) {
    case 'checking':
      return t('Checking for updates…')
    case 'latest':
      return t('You have the latest version (checked {when}).', { when: u.checkedAt ? ago(u.checkedAt) : t('just now') })
    case 'available':
      return [t('Version {version} is available on GitHub. Your servers and settings stay.', { version: u.update!.version }), u.update!.notes, u.note ? t(u.note) : ''].filter(Boolean).join(' ')
    case 'downloading':
      return t('Downloading Bridge {version}… {pct}%', { version: u.update!.version, pct: Math.round((u.progress ?? 0) * 100) })
    case 'installing':
      return t('Installing; Bridge will reopen by itself.')
    case 'error':
      return u.error || t('Could not check for updates.')
    default:
      return t('Not checked yet.')
  }
}

function Row({ title, description, children }: { title: ReactNode; description?: string; children: ReactNode }) {
  return (
    <div className="flex items-center justify-between gap-6 py-4 first:pt-0 last:pb-0">
      <div className="min-w-0">
        <div className="text-sm font-medium">{title}</div>
        {description && <p className="text-muted-foreground mt-0.5 max-w-lg text-xs leading-relaxed">{description}</p>}
      </div>
      <div className="shrink-0">{children}</div>
    </div>
  )
}
