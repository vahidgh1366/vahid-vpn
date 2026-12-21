// Private edition: the account page. Register or sign in once, and the panel's subscription
// for this account appears by itself in the "اشتراک من" group on the Servers page; the
// Telegram channel and announcements come from the panel too.
import { useState } from 'react'
import { CircleAlert, Eye, EyeOff, KeyRound, LoaderCircle, LogOut, Megaphone, RefreshCw, Send, Server, ShieldCheck, UserRound } from 'lucide-react'
import { api, type PageProps } from '../App'
import { ago, errorMessage } from '../format'
import { t } from '@/i18n'
import { cn } from '@/lib/utils'
import { PageHeader } from '@/components/common'
import { channelHandle, openTelegram2 } from '@/components/TelegramInvite'
import { Badge } from '@/components/ui/badge'
import { Button } from '@/components/ui/button'
import { Card, CardContent, CardDescription, CardHeader, CardTitle } from '@/components/ui/card'
import { Input } from '@/components/ui/input'
import { Label } from '@/components/ui/label'

export function AccountPage({ account, state, run, go }: PageProps) {
  const [mode, setMode] = useState<'login' | 'register'>('login')
  const [username, setUsername] = useState(account.username ?? '')
  const [password, setPassword] = useState('')
  const [showPassword, setShowPassword] = useState(false)
  const [busy, setBusy] = useState('')
  const [formError, setFormError] = useState('')

  const group = state.subscriptions.find((x) => x.account)
  const announcement = account.announcement

  const submit = async () => {
    setBusy(mode)
    setFormError('')
    try {
      if (mode === 'register') await api.accountRegister(username, password)
      else await api.accountLogin(username, password)
      setPassword('')
    } catch (e) {
      setFormError(errorMessage(e))
    } finally {
      setBusy('')
    }
  }

  const act = async (name: string, fn: () => Promise<unknown>, success?: string) => {
    setBusy(name)
    try {
      await run(fn, () => success)
    } finally {
      setBusy('')
    }
  }

  return (
    <div>
      <PageHeader
        title={t('Account')}
        description={t('Sign in with your account and your own subscription is added by itself, in the “My subscription” group. No config is built into this app.')}
      />

      <div className="flex flex-col gap-4">
        {announcement && (
          <Card className="border-brand/30 bg-primary/5">
            <CardHeader>
              <CardTitle className="flex items-center gap-2">
                <Megaphone className="text-brand size-5" />
                {announcement.title || t('Announcement')}
              </CardTitle>
              {announcement.body && <CardDescription className="whitespace-pre-wrap">{announcement.body}</CardDescription>}
            </CardHeader>
            <CardContent>
              <Button variant="outline" size="sm" onClick={() => void act('dismiss', () => api.accountDismissAnnouncement(announcement.id))}>
                {t('Got it')}
              </Button>
            </CardContent>
          </Card>
        )}

        {account.error && (
          <div className="border-destructive/40 bg-destructive/10 flex items-start gap-2.5 rounded-xl border px-4 py-3 text-sm">
            <CircleAlert className="text-destructive mt-0.5 size-4 shrink-0" />
            <div>
              <div className="font-medium">{t('Account sync problem')}</div>
              <p className="text-muted-foreground mt-0.5 leading-relaxed">{t(account.error)}</p>
            </div>
          </div>
        )}

        {account.loggedIn ? (
          <Card>
            <CardHeader>
              <div className="flex flex-wrap items-center gap-4">
                <div className="bg-primary/10 text-brand flex size-14 shrink-0 items-center justify-center rounded-2xl">
                  <UserRound className="size-7" />
                </div>
                <div className="min-w-0 flex-1">
                  <CardTitle className="truncate text-lg" dir="auto">
                    {account.username}
                  </CardTitle>
                  <CardDescription>{t('Signed in on this computer')}</CardDescription>
                </div>
                <div className="flex flex-wrap gap-2">
                  <Badge variant={account.enabled ? 'default' : 'destructive'}>{account.enabled ? t('Account active') : t('Account disabled')}</Badge>
                  <Badge variant={account.hasSubscription ? 'secondary' : 'outline'}>
                    {account.hasSubscription ? t('Subscription active') : t('No subscription yet')}
                  </Badge>
                </div>
              </div>
            </CardHeader>
            <CardContent className="flex flex-col gap-4">
              <div className="grid gap-3 sm:grid-cols-3">
                <Fact icon={<Server className="size-4" />} title={t('My subscription')} value={group ? `${group.name} · ${account.subscriptionServers} ${t('servers')}` : t('Not added yet')} />
                <Fact
                  icon={<RefreshCw className="size-4" />}
                  title={t('Last sync')}
                  value={account.syncing ? t('Syncing…') : account.lastSyncAt ? ago(account.lastSyncAt) : t('Not synced yet')}
                />
                <Fact icon={<Send className="size-4" />} title={t('Telegram channel')} value={channelHandle(account.channelUrl)} ltr />
              </div>

              {!account.enabled && (
                <p className="text-muted-foreground text-sm leading-relaxed">
                  {t('Your account is disabled. Ask Vahid on Telegram to enable it, then press Refresh.')}
                </p>
              )}
              {account.enabled && !account.hasSubscription && (
                <p className="text-muted-foreground text-sm leading-relaxed">
                  {t('No subscription is attached to your account yet. When Vahid adds one, press Refresh and it appears here by itself.')}
                </p>
              )}

              <div className="flex flex-wrap gap-2">
                <Button disabled={!!busy || account.syncing} onClick={() => void act('refresh', () => api.accountRefresh(), t('Account and subscription refreshed'))}>
                  {busy === 'refresh' || account.syncing ? <LoaderCircle className="animate-spin" /> : <RefreshCw />}
                  {t('Refresh account and subscription')}
                </Button>
                <Button variant="outline" onClick={() => go('servers')}>
                  <Server />
                  {t('Go to servers')}
                </Button>
                <Button variant="outline" onClick={openTelegram2}>
                  <Send />
                  {channelHandle(account.channelUrl)}
                </Button>
                <Button variant="ghost" className="text-destructive hover:text-destructive" disabled={!!busy} onClick={() => void act('logout', () => api.accountLogout(), t('Signed out'))}>
                  {busy === 'logout' ? <LoaderCircle className="animate-spin" /> : <LogOut />}
                  {t('Sign out')}
                </Button>
              </div>
              <p className="text-muted-foreground text-xs leading-relaxed">
                {t('Signing out removes the “My subscription” group from this computer. Your other servers and settings stay.')}
              </p>
            </CardContent>
          </Card>
        ) : (
          <Card>
            <CardHeader>
              <CardTitle className="flex items-center gap-2">
                <KeyRound className="text-brand size-5" />
                {mode === 'register' ? t('Create your account') : t('Sign in to your account')}
              </CardTitle>
              <CardDescription>
                {mode === 'register'
                  ? t('Pick a username and password. Your subscription is attached to this account by Vahid.')
                  : t('Use the username and password you registered with.')}
              </CardDescription>
            </CardHeader>
            <CardContent className="flex flex-col gap-4">
              <div className="bg-muted grid grid-cols-2 gap-1 rounded-lg p-1" role="tablist">
                {(['login', 'register'] as const).map((m) => (
                  <button
                    key={m}
                    role="tab"
                    aria-selected={mode === m}
                    onClick={() => {
                      setMode(m)
                      setFormError('')
                    }}
                    className={cn(
                      'h-9 cursor-pointer rounded-md text-sm font-medium transition-colors',
                      mode === m ? 'bg-background text-foreground shadow-sm' : 'text-muted-foreground hover:text-foreground'
                    )}
                  >
                    {m === 'login' ? t('Sign in') : t('Register')}
                  </button>
                ))}
              </div>

              <form
                className="flex flex-col gap-4"
                onSubmit={(e) => {
                  e.preventDefault()
                  if (!busy) void submit()
                }}
              >
                <div className="flex flex-col gap-1.5">
                  <Label htmlFor="account-username">{t('Username')}</Label>
                  <Input
                    id="account-username"
                    dir="ltr"
                    autoComplete="username"
                    autoCapitalize="none"
                    autoCorrect="off"
                    spellCheck={false}
                    placeholder="username"
                    value={username}
                    onChange={(e) => setUsername(e.target.value)}
                  />
                  <p className="text-muted-foreground text-xs">{t('3 to 32 characters, no spaces. English letters and numbers are safest.')}</p>
                </div>
                <div className="flex flex-col gap-1.5">
                  <Label htmlFor="account-password">{t('Password')}</Label>
                  <div className="relative">
                    <Input
                      id="account-password"
                      dir="ltr"
                      type={showPassword ? 'text' : 'password'}
                      autoComplete={mode === 'register' ? 'new-password' : 'current-password'}
                      placeholder="••••••••"
                      value={password}
                      onChange={(e) => setPassword(e.target.value)}
                      className="pe-10"
                    />
                    <button
                      type="button"
                      aria-label={showPassword ? t('Hide password') : t('Show password')}
                      onClick={() => setShowPassword((v) => !v)}
                      className="text-muted-foreground hover:text-foreground absolute end-2 top-1/2 flex size-7 -translate-y-1/2 cursor-pointer items-center justify-center rounded-md"
                    >
                      {showPassword ? <EyeOff className="size-4" /> : <Eye className="size-4" />}
                    </button>
                  </div>
                  {mode === 'register' && <p className="text-muted-foreground text-xs">{t('At least 8 characters. Keep it somewhere safe; there is no password recovery in the app.')}</p>}
                </div>

                {formError && (
                  <div className="border-destructive/40 bg-destructive/10 flex items-start gap-2.5 rounded-lg border px-3 py-2.5 text-sm">
                    <CircleAlert className="text-destructive mt-0.5 size-4 shrink-0" />
                    <span>{formError}</span>
                  </div>
                )}

                <Button type="submit" disabled={!!busy || !username.trim() || !password} className="w-full sm:w-auto sm:self-start">
                  {busy ? <LoaderCircle className="animate-spin" /> : <ShieldCheck />}
                  {mode === 'register' ? t('Create account and sign in') : t('Sign in')}
                </Button>
              </form>
            </CardContent>
          </Card>
        )}

        <Card>
          <CardHeader>
            <CardTitle>{t('How it works')}</CardTitle>
          </CardHeader>
          <CardContent>
            <ol className="text-muted-foreground flex list-decimal flex-col gap-2 ps-5 text-sm leading-relaxed">
              <li>{t('Register here once, or sign in if you already have an account.')}</li>
              <li>{t('Vahid attaches your subscription to your account; press Refresh and your servers appear in the “My subscription” group.')}</li>
              <li>{t('Pick a server on the Servers page and connect. If your subscription changes, Refresh brings the new one.')}</li>
              <li>{t('Forgot your password, or your account is disabled? Message Vahid on Telegram.')}</li>
            </ol>
            <div className="mt-4 flex flex-wrap gap-2">
              <Button variant="outline" size="sm" onClick={openTelegram2}>
                <Send />
                {channelHandle(account.channelUrl)}
              </Button>
              {account.loggedIn && (
                <Button variant="outline" size="sm" disabled={!!busy || account.syncing} onClick={() => void act('refresh', () => api.accountRefresh(), t('Account and subscription refreshed'))}>
                  <RefreshCw className={cn((busy === 'refresh' || account.syncing) && 'animate-spin')} />
                  {t('Refresh now')}
                </Button>
              )}
            </div>
          </CardContent>
        </Card>
      </div>
    </div>
  )
}

function Fact({ icon, title, value, ltr }: { icon: React.ReactNode; title: string; value: string; ltr?: boolean }) {
  return (
    <div className="bg-muted/40 rounded-lg border px-3.5 py-3">
      <div className="text-muted-foreground flex items-center gap-1.5 text-xs font-medium">
        {icon}
        {title}
      </div>
      <div className="mt-1 truncate text-sm font-medium" dir={ltr ? 'ltr' : 'auto'} title={value}>
        {value}
      </div>
    </div>
  )
}
