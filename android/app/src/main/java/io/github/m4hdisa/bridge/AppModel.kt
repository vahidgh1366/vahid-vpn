package io.github.m4hdisa.bridge

import android.content.Context
import android.content.Intent
import android.graphics.drawable.Drawable
import android.net.Uri
import android.net.VpnService
import android.os.Handler
import android.os.Looper
import android.text.format.DateUtils
import androidx.annotation.StringRes
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.content.ContextCompat
import java.io.File
import java.io.RandomAccessFile
import java.util.UUID
import java.util.concurrent.Callable
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicBoolean

/** A short message for the bar at the bottom; `res` is formatted with `args` where it is shown. */
data class Message(@param:StringRes val res: Int, val args: List<Any> = emptyList(), val action: Action? = null, val id: Long = System.nanoTime()) {
    enum class Action { Reconnect, AllowBackground }
}

/** An app that can be put on the VPN. */
data class InstalledApp(val label: String, val packageName: String, val icon: Drawable?)

/** Where traffic leaves the VPN. */
data class Exit(val ip: String, val country: String, val city: String?, val at: Pair<Double, Double>?)

/** Traffic through the VPN: bytes a second now, and in all since connecting. */
data class Traffic(val down: Long = 0, val up: Long = 0, val totalDown: Long = 0, val totalUp: Long = 0)

/** The last real request through the VPN, repeated while connected (the dashboard's connection check). */
data class Health(
    val state: State = State.Idle,
    val delay: Int = 0,
    val ip: String? = null,
    val country: String? = null,
    val city: String? = null,
    /** Where the exit is on the map, when the lookup said; otherwise the country's middle is used. */
    val at: Pair<Double, Double>? = null,
    /** When this answer came, for the "Live" mark. */
    val checkedAt: Long = 0,
) {
    enum class State { Idle, Checking, Ok, Failed }

    /**
     * What to show when Bridge is opened again on the same connection: where it leaves from stays,
     * since it is asked again behind it. A delay measured too long ago isn't "Live" any more, so it
     * waits for the next answer; a server that didn't answer stays so until it does.
     */
    fun reopened(now: Long): Health = when {
        state == State.Failed || state == State.Ok && now - checkedAt <= HEALTH_HIDDEN_EVERY_MS + 5_000 -> this
        else -> copy(state = State.Checking, delay = 0, checkedAt = 0)
    }

    /** An answer, with where the connection leaves from as far as it is known. */
    fun answered(delay: Int, exit: Exit?, now: Long) = Health(State.Ok, delay, exit?.ip, exit?.country, exit?.city, exit?.at, now)

    /** Too many checks without an answer: the place is kept, for when it answers again. */
    fun failed() = copy(state = State.Failed, delay = 0, checkedAt = 0)

    val exit: Exit? get() = if (ip != null && country != null) Exit(ip, country, city, at) else null
}

/** How often Bridge looks for an update by itself, and how long "Later" lasts. */
private const val UPDATE_CHECK_EVERY = 6 * 60 * 60 * 1000L

/** The connection check: every second on screen, every 30 seconds off it, and how many misses in a row mean no answer. */
const val HEALTH_EVERY_MS = 1_000L
private const val HEALTH_HIDDEN_EVERY_MS = 30_000L
private const val HEALTH_MISSES = 3

private val WAY_TAGS = setOf(BoxConfig.FOX_TAG, BoxConfig.WAY_TAG)

/** How many tries a config's ping gets: the lower counts, and only this many misses fail it. */
private const val PING_TRIES = 2

/** How long after connecting through Firefox VPN its locations are measured, so connecting gets the line first. */
private const val FOX_PING_AFTER_MS = 5_000L

/** Opening Firefox VPN's box measures its locations by itself at most this often. */
private const val FOX_PING_EVERY_MS = 10 * 60 * 1000L

/** How long after Bridge opens it says that the phone had closed it. */
private const val TELL_CUT_AFTER_MS = 4_000L

/** How long after Bridge opens the Telegram channel is offered, as on Windows. */
private const val TELEGRAM_AFTER_MS = 8_000L

/**
 * Everything the screens show and do. Kept by the activity; the VPN itself runs in
 * BridgeVpnService and reports through VpnState.
 */
class AppModel(context: Context) {
    private val app = context.applicationContext
    val store = Store(app)
    private val work = Executors.newCachedThreadPool()
    private val main = Handler(Looper.getMainLooper())
    private val parsed = ConcurrentHashMap<String, Result<ParsedLink>>()

    /** Stopped until onVpnState has looked: a connection made before the screens were opened (the tile, or Android bringing it back) then counts as a new one. */
    var status by mutableStateOf(VpnState.Status.Stopped)
        private set
    var vpnError by mutableStateOf(VpnState.error)
        private set
    var localError by mutableStateOf<Int?>(null)
        private set
    var servers by mutableStateOf(store.servers)
        private set
    var subscriptions by mutableStateOf(store.subscriptions)
        private set
    var selected by mutableStateOf(store.selected)
        private set
    var perApp by mutableStateOf(store.perApp)
        private set
    var chosenApps by mutableStateOf(store.apps)
        private set
    var bypassIran by mutableStateOf(store.bypassIran)
        private set
    var fakeIp by mutableStateOf(store.fakeIp)
        private set
    var detailedLog by mutableStateOf(store.detailedLog)
        private set
    var directDomains by mutableStateOf(store.directDomains)
        private set
    var proxyDomains by mutableStateOf(store.proxyDomains)
        private set
    var remoteDns by mutableStateOf(store.remoteDns)
        private set
    var core by mutableStateOf(store.core)
        private set
    var aetherBusy by mutableStateOf(false)
        private set
    var chainHealth by mutableStateOf<ChainHealth.Report?>(null)
        private set
    var chainHealthRunning by mutableStateOf(false)
        private set
    var antiDpiTestRunning by mutableStateOf(false)
        private set
    var antiDpiTestResult by mutableStateOf<String?>(null)
        private set
    @Volatile private var antiDpiCancel = AtomicBoolean(false)
    @Volatile private var antiDpiProbe: Net.ProbeControl? = null

    fun cancelAntiDpiTest() {
        antiDpiCancel.set(true)
        antiDpiProbe?.cancel()
    }
    var reportBusy by mutableStateOf(false)
        private set
    /** A crash note from last time is waiting; the prompt asks, nothing sends itself. */
    var crashPrompt by mutableStateOf(CrashNote.read(app.filesDir) != null)
        private set
    private var antiDpiRolledBack = false
    var warpLocation by mutableStateOf(store.warpLocation)
        private set

    /** What Bridge can open on this phone, in the order the pages show it. */
    val ways: List<WayKind> = WayKind.entries.filter { FreeWays.isInstalled(app, it) }
    private val freeWays by lazy { FreeWays(app) { } }

    /** Where each free way leaves from, what carries it there, and the advanced connection's tunnels. */
    var wayPlaces by mutableStateOf(Ways.FREE.associateWith { store.placeOf(it) })
        private set
    var relays by mutableStateOf(WayKind.entries.associateWith { store.relayOf(it) })
        private set
    var chain by mutableStateOf(store.chain)
        private set
    var pro by mutableStateOf(store.pro)
        private set

    /** The locations VeePN and VPN Gate offer, once they were asked. */
    var offered by mutableStateOf<Map<WayKind, List<FreePlace>>>(emptyMap())
        private set
    var findingPlaces by mutableStateOf<Set<WayKind>>(emptySet())
        private set

    /** The user's own Tor bridges, one a line. */
    var torBridges by mutableStateOf<List<String>>(emptyList())
        private set

    /** The path being tried while connecting, and the words that fill in `progress`. */
    var trying by mutableStateOf<List<Hop>?>(null)
        private set
    var progressArgs by mutableStateOf<List<String>>(emptyList())
        private set

    /** The full test: the one running, or the last. */
    var wayTest by mutableStateOf<WayTest?>(null)
        private set
    private var tester: WayTester? = null

    /** Firefox VPN can run here: this build has Arman VPN's core. */
    val foxAvailable = FoxCore.isAvailable(app)

    /** Firefox VPN's country, or empty for the one Mozilla recommends. */
    var foxLocation by mutableStateOf(store.foxLocation)
        private set

    /**
     * Proxy chain (combined mode): personal configs are dialed through Arman/Firefox VPN first.
     * Off is personal-direct; the Firefox tile by itself is Arman-direct. All three modes live here.
     */
    var foxChain by mutableStateOf(store.foxChain)
        private set

    /** The personal config the chain uses by default, chosen from any subscription group or manual. */
    var chainDefault by mutableStateOf(store.chainDefault)
        private set

    fun setChainDefault(server: Server) {
        store.chainDefault = server.id
        chainDefault = server.id
        say(R.string.chain_default_set, server.name)
        if (foxChain && status != VpnState.Status.Stopped) reconnect()
    }

    fun changeFoxChain(on: Boolean) {
        if (on == foxChain) return
        store.foxChain = on
        foxChain = on
        if (on) {
            // Chain needs a chosen personal config: the picked one, else the first usable.
            val chosen = servers.firstOrNull { it.id == chainDefault }
                ?: servers.firstOrNull { it.id == selected }
                ?: servers.firstOrNull { parse(it).isSuccess }
            if (chosen != null && chosen.id != chainDefault) {
                store.chainDefault = chosen.id
                chainDefault = chosen.id
            }
            // The picked way stays picked: it is the chain's first hop. Only the chain's
            // personal config is chosen here.
        }
        if (status != VpnState.Status.Stopped) reconnect()
    }

    /** The Mozilla accounts signed in, or null until the core has answered. */
    var foxAccounts by mutableStateOf<List<Fox.Account>?>(null)
        private set
    var foxLocations by mutableStateOf<List<Fox.Location>>(emptyList())
        private set

    /** Why the core couldn't be asked, in the user's words. */
    var foxError by mutableStateOf<String?>(null)
        private set
    var foxPinging by mutableStateOf(false)
        private set

    /** The speed test of the running connection: ping, download and upload in Mbps. */
    var speedTesting by mutableStateOf(false)
        private set
    var speedResult by mutableStateOf<Net.SpeedResult?>(null)
        private set

    fun runSpeedTest() {
        val proxy = VpnState.session?.proxy ?: return
        if (speedTesting || !running) return
        speedTesting = true
        speedResult = null
        work.execute {
            val result = runCatching { Net.speedTest(proxy) }.getOrNull()
            ui {
                speedResult = result
                speedTesting = false
            }
        }
    }

    /** Free WARP can run on this phone (Android 10 and up, and a build that has Aether). */
    val warpAvailable = WarpRunner.isAvailable(app)

    /** While connecting: what Bridge is doing now. */
    var progress by mutableStateOf(VpnState.progress)
        private set
    var traffic by mutableStateOf(Traffic())
        private set

    /** The phone's own country, outside the VPN (Cloudflare's answer), for the map. */
    var homeCountry by mutableStateOf<String?>(null)
        private set

    /** When the VPN came up, for "Connected for …". */
    var connectedAt by mutableStateOf<Long?>(null)
        private set

    /** What Auto is using now, from the Clash API. */
    var currentTag by mutableStateOf<String?>(null)
        private set

    /** What's being done in the background, shown as a bar with this text. */
    var busy by mutableStateOf<Int?>(null)
        private set

    /** Servers being measured now, by id; their delays show a moving placeholder. */
    var measuring by mutableStateOf<Set<String>>(emptySet())
        private set

    /** Subscriptions being updated now, by id; their lists show moving placeholders. */
    var updating by mutableStateOf<Set<String>>(emptySet())
        private set
    private var busyCount = 0

    var message by mutableStateOf<Message?>(null)
        private set
    var health by mutableStateOf(Health())
        private set
    var installedApps by mutableStateOf<List<InstalledApp>?>(null)
        private set

    /** Set by "Reconnect": start again as soon as the VPN has stopped. */
    private var pendingStart = false
    private var healthRound = 0

    // Its own count: checking again at once must not stop the speed readings.
    private var trafficRound = 0

    var update by mutableStateOf<UpdateState>(UpdateState.None)
        private set
    var updateSheet by mutableStateOf(false)
        private set
    var checkingUpdate by mutableStateOf(false)
        private set
    var updateNeedsPermission by mutableStateOf(false)
        private set
    private val updater = Updater(app)
    private var updateRun: Any? = null

    /** Whether Bridge is on screen: the connection is checked every second only then, to spare the battery. */
    var visible = true
        set(value) {
            val shown = value && !field
            field = value
            if (!running) return
            if (value) startHealthChecks(fresh = false)
            // What was used while nobody looked is added up by sing-box, so the reading starts fresh with it.
            if (shown) startTraffic()
        }

    private val stateListener: () -> Unit = { onVpnState() }

    init {
        VpnState.addListener(stateListener)
        WarpRunner.onNames = { loadNames() }
        loadNames()
        onVpnState()
        findHome()
        tellIfCut()
        work.execute {
            val last = WayTester(app, waysLog) {}.last()
            val bridges = runCatching { freeWays.ownBridges }.getOrDefault(emptyList())
            val known = listOf(WayKind.VeePN, WayKind.VpnGate).associateWith { freeWays.knownPlaces(it) }.filterValues { it.isNotEmpty() }
            ui {
                if (wayTest == null) wayTest = last
                torBridges = bridges
                offered = known + offered
            }
        }
    }

    private val waysLog get() = File(app.filesDir, BridgeVpnService.WARP_LOG_FILE)

    // ---------- staying connected with Bridge closed ----------

    /** The phone lets Bridge run in the background without its battery saver ending it. */
    var backgroundAllowed by mutableStateOf(KeepUp.isAllowed(app))
        private set

    fun readBackground() {
        backgroundAllowed = KeepUp.isAllowed(app)
        if (backgroundAllowed && backgroundPrompt) closeBackgroundPrompt()
    }

    /** The question about running in the background, shown once on the first opening after install. */
    var backgroundPrompt by mutableStateOf(false)
        private set

    fun offerBackground() {
        if (store.backgroundAsked) return
        if (KeepUp.isAllowed(app)) { store.backgroundAsked = true; return }
        backgroundPrompt = true
    }

    /** Asked only once, whatever the answer. */
    fun closeBackgroundPrompt() {
        store.backgroundAsked = true
        backgroundPrompt = false
    }

    /**
     * Says it once when the phone ended Bridge while it was connected, with the way to stop that.
     * A moment after opening: Android may be starting the connection again just then.
     */
    private fun tellIfCut() {
        val cut = KeepUp.wasCut(app)
        main.postDelayed({
            // Still off: Android didn't bring it back, so this is the only place that notices.
            if (cut && VpnState.status == VpnState.Status.Stopped && KeepUp.wasCut(app)) {
                val reason = KeepUp.reason(app)
                work.execute { runCatching { waysLog.appendText("The phone closed Bridge while it was connected ($reason)\n") } }
                KeepUp.ended(app)
                store.cutByPhone = true
            }
            if (!store.cutByPhone) return@postDelayed
            store.cutByPhone = false
            readBackground()
            if (!backgroundAllowed) say(R.string.background_cut, action = Message.Action.AllowBackground)
        }, TELL_CUT_AFTER_MS)
    }

    fun close() {
        VpnState.removeListener(stateListener)
        WarpRunner.onNames = null
        tester?.stop()
        work.shutdownNow()
    }

    private fun ui(block: () -> Unit) = main.post(block)

    private fun reload() {
        parsed.clear()
        servers = store.servers
        subscriptions = store.subscriptions
        selected = store.selected
        chainDefault = store.chainDefault
    }

    fun say(@StringRes res: Int, vararg args: Any, action: Message.Action? = null) {
        message = Message(res, args.toList(), action)
    }

    fun messageShown(m: Message) {
        if (message?.id == m.id) message = null
    }


    // ---------- panel account (build-time VAHID_PANEL_BASE) ----------

    var accountUsername by mutableStateOf(store.accountUsername)
        private set
    var accountLoggedIn by mutableStateOf(TokenVault.decrypt(store.accountToken) != null)
        private set
    var accountBusy by mutableStateOf(false)
        private set
    var accountError by mutableStateOf<String?>(null)
        private set
    var accountChannel by mutableStateOf(PanelAccount.validChannelUrl(store.accountChannel.ifEmpty { null }))
        private set
    var announcementTitle by mutableStateOf(store.announcementTitle)
        private set
    var announcementBody by mutableStateOf(store.announcementBody)
        private set
    var accountHasSubscription by mutableStateOf(store.accountHasSubscription)
        private set
    val accountServers: Int get() = servers.count { it.subscription == PanelAccount.SUBSCRIPTION_ID }

    fun accountRegister(username: String, password: String) = accountSignIn(true, username, password)
    fun accountLogin(username: String, password: String) = accountSignIn(false, username, password)

    private fun accountSignIn(registering: Boolean, username: String, password: String) {
        if (accountBusy) return
        val creds = try {
            PanelAccount.checkCredentials(username, password, registering)
        } catch (e: IllegalArgumentException) {
            accountError = e.message; return
        }
        accountBusy = true; accountError = null
        work.execute {
            val result = runCatching {
                if (registering) PanelAccount.register(creds.first, creds.second)
                else PanelAccount.login(creds.first, creds.second)
            }
            result.onSuccess { session ->
                store.accountToken = TokenVault.encrypt(session.token)
                store.accountUsername = session.username
            }
            ui {
                result.onSuccess {
                    accountUsername = it.username; accountLoggedIn = true
                    accountBusy = false
                    say(R.string.account_signed_in, it.username)
                    refreshAccount(manual = false)
                }.onFailure {
                    accountBusy = false
                    accountError = it.message ?: it.toString()
                }
            }
        }
    }

    /** On opening: quietly re-sync subscription, channel and announcement when signed in. */
    fun refreshAccountOnStart() {
        if (accountLoggedIn) refreshAccount(manual = false)
    }

    fun refreshAccount(manual: Boolean) {
        if (accountBusy) return
        val token = TokenVault.decrypt(store.accountToken) ?: run { accountLoggedIn = false; return }
        accountBusy = true
        if (manual) accountError = null
        work.execute {
            val result = runCatching { PanelAccount.me(token) }
            var syncError: String? = null
            result.onSuccess { me ->
                store.accountUsername = me.username
                store.accountChannel = me.channelUrl
                store.announcementTitle = me.announcementTitle
                store.announcementBody = me.announcementBody
                store.announcementUpdated = me.announcementUpdated
                store.accountHasSubscription = me.subscriptionUrl != null
                store.accountLastSync = System.currentTimeMillis()
                // Bring the "اشتراک من" group in step with the panel, through the
                // ordinary subscription machinery. No URL from the panel removes it.
                try {
                    val url = me.subscriptionUrl
                    if (url == null) {
                        store.removeSubscription(PanelAccount.SUBSCRIPTION_ID)
                    } else {
                        // A group the user added by hand with the same URL is adopted, not duplicated.
                        store.subscriptions.filter { it.id != PanelAccount.SUBSCRIPTION_ID && it.url == url }
                            .forEach { store.removeSubscription(it.id) }
                        val fetched = Subscriptions.fetch(url)
                        store.replaceSubscription(
                            Subscription(PanelAccount.SUBSCRIPTION_ID, url, PanelAccount.SUBSCRIPTION_NAME, false, System.currentTimeMillis(), fetched.usage),
                            fetched.links,
                        )
                    }
                } catch (e: Exception) {
                    syncError = e.message ?: e.toString()
                }
            }
            ui {
                accountBusy = false
                reload()
                result.onSuccess { me ->
                    accountUsername = me.username
                    accountChannel = me.channelUrl
                    announcementTitle = me.announcementTitle
                    announcementBody = me.announcementBody
                    accountHasSubscription = me.subscriptionUrl != null
                    accountError = syncError
                    if (manual && syncError == null) say(R.string.account_refreshed)
                }.onFailure { e ->
                    if (e is PanelAccount.Answer && (e.status == 401 || e.status == 403)) {
                        // Session over / account disabled: forget the token, keep username and servers.
                        store.accountToken = ""
                        accountLoggedIn = false
                        accountError = e.message
                    } else if (manual) {
                        accountError = e.message ?: e.toString()
                    }
                }
            }
        }
    }

    fun accountLogout() {
        if (accountBusy) return
        val token = TokenVault.decrypt(store.accountToken)
        accountBusy = true
        work.execute {
            if (token != null) runCatching { PanelAccount.logout(token) }
            store.accountToken = ""
            store.accountHasSubscription = false
            store.removeSubscription(PanelAccount.SUBSCRIPTION_ID)
            ui {
                accountBusy = false
                accountLoggedIn = false
                accountHasSubscription = false
                accountError = null
                reload()
                say(R.string.account_signed_out)
            }
        }
    }

    // ---------- updates ----------

    /** Looks on GitHub for a newer version. On its own it does so at most every few hours and only offers it; `asked` is the Settings button. */
    fun checkForUpdate(asked: Boolean = false) {
        if (checkingUpdate || update is UpdateState.Downloading) return
        val now = System.currentTimeMillis()
        if (!asked && now - store.lastUpdateCheck < UPDATE_CHECK_EVERY) return
        val session = VpnState.session?.takeIf { running }
        checkingUpdate = true
        work.execute {
            val found = runCatching { updater.latest(session?.proxy) }
            ui {
                checkingUpdate = false
                found.onSuccess { info ->
                    store.lastUpdateCheck = now
                    if (info == null) {
                        update = UpdateState.None
                        if (asked) say(R.string.update_latest)
                    } else if ((update as? UpdateState.Ready)?.info?.version != info.version) {
                        update = UpdateState.Available(info)
                        val postponed = Updates.snoozed(store.postponedUpdate, store.postponedAt, info.version, now)
                        if (asked || !postponed) updateSheet = true
                    } else if (asked) {
                        updateSheet = true
                    }
                }.onFailure { if (asked) say(R.string.update_check_failed) }
            }
        }
    }

    /** The Settings/About row: shows what's waiting, or checks GitHub now (a manual check ignores "Later"). */
    fun openUpdate() {
        if (update.info != null && update !is UpdateState.None) updateSheet = true else checkForUpdate(asked = true)
    }

    fun closeUpdateSheet() {
        // Swiping it away while there's only an offer means the same as "Later".
        if (update is UpdateState.Available) postponeUpdate() else updateSheet = false
    }

    fun postponeUpdate() {
        update.info?.let {
            store.postponedUpdate = it.version
            store.postponedAt = System.currentTimeMillis()
        }
        updateSheet = false
    }

    fun downloadUpdate() {
        val info = update.info ?: return
        if (update is UpdateState.Downloading) return
        val run = Any()
        updateRun = run
        updateNeedsPermission = false
        update = UpdateState.Downloading(info, 0f)
        val proxy = VpnState.session?.takeIf { running }?.proxy
        work.execute {
            var shown = -1
            val result = runCatching {
                updater.download(info, proxy, { updateRun === run }) { done, total ->
                    val percent = if (total > 0) (done * 100 / total).toInt() else 0
                    if (percent != shown) {
                        shown = percent
                        ui { if (updateRun === run) update = UpdateState.Downloading(info, percent / 100f) }
                    }
                }
            }
            ui {
                if (updateRun === run) {
                    result.onSuccess { file ->
                        update = UpdateState.Ready(info, file)
                        updateSheet = true
                        installUpdate()
                    }.onFailure { update = UpdateState.Failed(info, it is UpdateRejected) }
                }
            }
        }
    }

    fun cancelUpdate() {
        val info = update.info ?: return
        updateRun = null
        update = UpdateState.Available(info)
    }

    fun installUpdate() {
        val ready = update as? UpdateState.Ready ?: return
        updateNeedsPermission = !runCatching { updater.install(ready.file) }.getOrDefault(false)
    }

    /** Takes the failed connection's message off the dashboard. */
    fun clearError() {
        vpnError = null
        localError = null
    }

    private fun markBusy(@StringRes text: Int?) {
        if (text != null) {
            busyCount++
            busy = text
        } else {
            busyCount = (busyCount - 1).coerceAtLeast(0)
            if (busyCount == 0) busy = null
        }
    }

    // ---------- connecting ----------

    val running get() = status == VpnState.Status.Running

    private fun onVpnState() {
        val wasRunning = status == VpnState.Status.Running
        status = VpnState.status
        vpnError = VpnState.error
        progress = VpnState.progress
        progressArgs = VpnState.progressArgs
        trying = VpnState.trying
        if (wasRunning && status == VpnState.Status.Running) return
        // The full test opens ways on this line too: it makes room for the connection.
        if (status != VpnState.Status.Stopped) stopWayTest()
        // Connecting again: the SNI finder that was looking makes way for it.
        if (status != VpnState.Status.Stopped) stopFindingNames()
        if (status == VpnState.Status.Stopped && vpnError == app.getString(R.string.warp_no_way)) findWarpNamesAfterFailure()
        if (status == VpnState.Status.Stopped && pendingStart) {
            pendingStart = false
            connect(pendingPermission ?: noPrompt)
        }
        if (status == VpnState.Status.Running) {
            connectedAt = VpnState.session?.since ?: System.currentTimeMillis()
            VpnState.session?.note?.let { say(it) }
            findHome()
            // GitHub may only be reachable now, through the VPN.
            checkForUpdate()
            startHealthChecks()
            startTraffic()
            // Firefox VPN's locations can only be measured through its tunnel: a few seconds after
            // connecting through it, all of them are measured again. As on Windows (pingFirefoxSoon).
            val connection = connectedAt
            if (foxSelected) main.postDelayed({ if (running && connectedAt == connection) pingFox() }, FOX_PING_AFTER_MS)
        } else {
            connectedAt = null
            currentTag = null
            healthRound++
            trafficRound++
            health = Health()
            traffic = Traffic()
        }
    }

    private var pendingPermission: ((Intent) -> Unit)? = null

    /** Connecting again a connection the quick settings tile started: Android's VPN prompt was answered before. */
    private val noPrompt: (Intent) -> Unit = { localError = R.string.vpn_permission_denied }

    /** The SNI finder runs in the background after Free WARP found no way through (see findWarpNamesAfterFailure). */
    var findingNames by mutableStateOf(false)
        private set
    private var finder: WarpRunner? = null
    private var finderAt = 0L

    /**
     * Free WARP found no way through: Bridge looks for server names that get through on this
     * network (not again within a few minutes), and once it has one connects again, unless the
     * user has done something else meanwhile. As on Windows (warpFailed in src/main/index.ts).
     */
    private fun findWarpNamesAfterFailure() {
        if (finder != null || testingName || !warpAvailable) return
        val started = System.currentTimeMillis()
        if (started - finderAt < Warp.FINDER_AFTER_FAILURE_MS) return
        finderAt = started
        val tried = store.selected
        val location = store.warpLocation
        val log = File(app.filesDir, BridgeVpnService.WARP_LOG_FILE)
        val runner = WarpRunner(app, log)
        finder = runner
        findingNames = true
        scan = Scan()
        scanEnd = null
        work.execute {
            runCatching { log.appendText("Free WARP could not connect, so Bridge looks for server names that get through on your network\n") }
            val found = runCatching { runner.findNames { showScan(runner, it) } }.getOrNull()
            ui {
                if (finder !== runner) return@ui
                endScan(found)
                if (found == null || found.names == 0 || status != VpnState.Status.Stopped || store.selected != tried || store.warpLocation != location || !Warp.isWarp(tried)) return@ui
                runCatching { log.appendText("Free WARP: the SNI finder found server names that get through, so Bridge connects again\n") }
                // Allowed before, or it couldn't have tried; without that, it waits for the user.
                // Android may refuse to start it while Bridge is in the background; then the user connects.
                if (VpnService.prepare(app) == null) runCatching { start(keepLogs = true) }
            }
        }
    }

    /** Ends the finder that looks for names after a failed connect; a scan the user started goes on. */
    private fun stopFindingNames() {
        // The finder first: the model asks this while it is still being made, before findingNames is there.
        val runner = finder ?: return
        if (!findingNames) return
        finder = null
        findingNames = false
        scan = null
        work.execute { runner.stop() }
    }

    // ---------- Free WARP's server name (SNI) ----------

    /** A run of the SNI finder; `total` is 0 while it gets ready. */
    data class Scan(val done: Int = 0, val total: Int = 0, val works: Int = 0, val stopping: Boolean = false)

    /** OnlyHttp3: no name got through over HTTP/2, but HTTP/3 works here. */
    enum class ScanEnd { Done, OnlyHttp3, Stopped, Failed }

    /** Free WARP's server names, and the one its tunnel shows now (null without a tunnel). */
    var names by mutableStateOf(Warp.Names())
        private set
    var liveName by mutableStateOf<String?>(null)
        private set

    /** The finder while it runs, whether the user started it or a failed connect did. */
    var scan by mutableStateOf<Scan?>(null)
        private set

    /** How the last scan ended and how many clean names it found, until the next one. */
    var scanEnd by mutableStateOf<Pair<ScanEnd, Int>?>(null)
        private set

    /** The user's own name is being tested, and how the last test came out. */
    var testingName by mutableStateOf(false)
        private set
    var tried by mutableStateOf<WarpRunner.Tried?>(null)
        private set

    private var namesPretend = false

    private fun nameRunner() = WarpRunner(app, File(app.filesDir, BridgeVpnService.WARP_LOG_FILE))

    private fun loadNames() {
        if (!warpAvailable) return
        runCatching {
            work.execute {
                val now = nameRunner().names()
                ui {
                    if (namesPretend) return@ui
                    names = now
                    liveName = WarpRunner.liveName
                }
            }
        }
    }

    /** Uses `name` for Free WARP, or leaves it to Bridge (null). A connection through Free WARP connects again when that changes its name. */
    fun pickName(name: String?) {
        work.execute {
            val before = nameRunner().names().current
            val after = nameRunner().pickName(name)
            ui { useName(before, after) }
        }
    }

    private fun useName(before: String, after: Warp.Names) {
        names = after
        if (warpSelected && status != VpnState.Status.Stopped && (WarpRunner.liveName ?: before) != after.current) reconnect()
    }

    /** Looks for clean names the user doesn't have yet, connected or not. */
    fun scanNames() {
        if (scan != null || testingName || !warpAvailable) return
        val runner = nameRunner()
        finder = runner
        scan = Scan()
        scanEnd = null
        tried = null
        work.execute {
            val found = runCatching { runner.findNames(more = true) { showScan(runner, it) } }.getOrNull()
            ui { if (finder === runner) endScan(found) }
        }
    }

    private fun showScan(runner: WarpRunner, p: WarpRunner.Progress) {
        ui { if (finder === runner) scan = scan?.copy(done = p.done, total = p.total, works = p.works) }
    }

    /** `found` is null when the finder couldn't run. */
    private fun endScan(found: WarpRunner.Found?) {
        val last = scan
        finder = null
        findingNames = false
        scan = null
        val end = when {
            last?.stopping == true -> ScanEnd.Stopped
            found == null -> ScanEnd.Failed
            found.names == 0 && found.http3 == true -> ScanEnd.OnlyHttp3
            else -> ScanEnd.Done
        }
        scanEnd = end to (last?.works ?: 0)
    }

    /** Stops the scan; the clean names it found so far are kept. */
    fun stopScan() {
        val runner = finder ?: return
        scan = scan?.copy(stopping = true)
        work.execute { runner.stop() }
    }

    /** Tests a name of the user's own in a real tunnel; one that works is picked. */
    fun tryName(name: String) {
        if (scan != null || testingName || !warpAvailable) return
        testingName = true
        tried = null
        work.execute {
            val before = nameRunner().names().current
            val result = runCatching { nameRunner().tryName(name) }.getOrDefault(WarpRunner.Tried.Stopped)
            val after = nameRunner().names()
            ui {
                testingName = false
                tried = result
                if (result == WarpRunner.Tried.Works) useName(before, after)
            }
        }
    }

    fun clearTried() {
        tried = null
    }

    /** For PageShots only: server names and a scan, without Aether. */
    internal fun pretendNames(names: Warp.Names, scan: Scan?, end: Pair<ScanEnd, Int>? = null) {
        namesPretend = true
        this.names = names
        this.scan = scan
        scanEnd = end
    }

    /** Connects, or disconnects when connected. `askPermission` shows Android's VPN prompt. */
    fun toggle(askPermission: (Intent) -> Unit) {
        if (status != VpnState.Status.Stopped) {
            stop()
            return
        }
        connect(askPermission)
    }

    private fun connect(askPermission: (Intent) -> Unit) {
        pendingPermission = askPermission
        if (store.servers.isEmpty() && !Ways.isWay(store.selected)) {
            localError = R.string.no_servers
            return
        }
        if (!store.core.proxyOnly && store.perApp && store.apps.isEmpty()) {
            localError = R.string.choose_apps
            return
        }
        if (store.core.proxyOnly) {
            start()
            return
        }
        val request = VpnService.prepare(app)
        if (request != null) askPermission(request) else start()
    }

    /** After Android's VPN prompt. */
    fun permissionResult(granted: Boolean) {
        if (granted) start() else localError = R.string.vpn_permission_denied
    }

    private fun start(keepLogs: Boolean = false) {
        // A hand-started connection tries anti-DPI again; only the rollback's own
        // reconnect (pendingStart) keeps it off.
        if (!pendingStart) {
            store.antiDpiSessionOff = false
            antiDpiRolledBack = false
        }
        localError = null
        currentTag = null
        ContextCompat.startForegroundService(app, Intent(app, BridgeVpnService::class.java).putExtra(BridgeVpnService.EXTRA_KEEP_LOGS, keepLogs))
    }

    private fun stop() {
        app.startService(Intent(app, BridgeVpnService::class.java).setAction(BridgeVpnService.ACTION_STOP))
    }

    fun reconnect() {
        if (status == VpnState.Status.Stopped) {
            connect(pendingPermission ?: noPrompt)
            return
        }
        pendingStart = true
        stop()
    }

    private fun noteReconnect() {
        if (running) say(R.string.applies_next, action = Message.Action.Reconnect)
    }

    // ---------- the connection check ----------

    // ---------- the Telegram channel ----------

    /** The invite to the Telegram channel is on screen (see TelegramInvite). */
    var telegramInvite by mutableStateOf(false)
        private set

    /** Offers the channel once, a little after Bridge opens, so it doesn't get in the way of what the user opened it for. */
    fun offerTelegramSoon() {
        if (store.telegramAsked) return
        main.postDelayed(object : Runnable {
            override fun run() {
                if (store.telegramAsked) return
                // Never over the background question: it waits until that is answered.
                if (backgroundPrompt) main.postDelayed(this, 5_000) else telegramInvite = true
            }
        }, TELEGRAM_AFTER_MS)
    }

    /** It is asked only once, whatever the answer. */
    fun closeTelegramInvite() {
        store.telegramAsked = true
        telegramInvite = false
    }

    /** For PageShots only. */
    internal fun pretendTelegramInvite() {
        telegramInvite = true
    }

    /** The remote startup announcement on screen, when the panel has one for this phone. */
    var remotePopup by mutableStateOf<Announcement?>(null)
        private set

    /**
     * On startup: fetch the panel's public config, cache the last good answer, and show its
     * announcement when targeting and frequency say so. Offline or invalid answers fall back
     * to the cache; with no cache at all, the bundled channel invite shows once instead.
     * A remote announcement always replaces the bundled invite.
     */
    fun fetchRemoteConfigOnStart() {
        work.execute {
            val fresh = runCatching {
                Net.direct(PanelAccount.BASE + "/api/config", 8_000).takeIf { it.ok }?.body
            }.getOrNull()?.takeIf { RemotePopup.parse(it) != null }
            val cached = store.remoteConfigCache.takeIf { it.isNotEmpty() }
            val config = (fresh ?: cached)?.let { RemotePopup.parse(it) }
            ui {
                if (fresh != null) {
                    store.remoteConfigCache = fresh
                    store.remoteConfigSeen = true
                }
                config?.channelUrl?.let {
                    store.accountChannel = it
                    accountChannel = it
                }
                val ann = config?.announcement
                val now = System.currentTimeMillis()
                if (ann != null && RemotePopup.targeted(ann, BuildConfig.VERSION_NAME, now) &&
                    RemotePopup.shouldShow(ann, store.popupSeenKey, store.popupLastShownDay, now)
                ) {
                    showRemotePopupSoon(ann)
                } else if (!store.remoteConfigSeen && fresh == null && cached == null) {
                    // Never reached the panel: the bundled Bridge + own channel invite, once.
                    offerTelegramSoon()
                }
            }
        }
    }

    private fun showRemotePopupSoon(ann: Announcement) {
        main.postDelayed(object : Runnable {
            override fun run() {
                // Never over the background question or an update offer.
                if (backgroundPrompt || updateSheet) main.postDelayed(this, 5_000) else remotePopup = ann
            }
        }, 1_500)
    }

    /** Dismissing (or tapping a button) records the show, per the announcement's frequency. */
    fun closeRemotePopup() {
        remotePopup?.let {
            store.popupSeenKey = it.seenKey
            store.popupLastShownDay = RemotePopup.dayKey(System.currentTimeMillis())
        }
        remotePopup = null
    }

    /**
     * A real request through the VPN every second while connected and on screen (every 30 seconds
     * when not); a check still running is never started again. The exit address once per server.
     * Only HEALTH_MISSES failed checks in a row say the server isn't answering, since one lost
     * answer is not yet a dead server. As on Windows (checkHealth in src/main/core.ts).
     * Not `fresh`: Bridge was only opened again, so what is known stays on screen meanwhile.
     */
    private fun startHealthChecks(fresh: Boolean = true) {
        val round = ++healthRound
        health = if (fresh) Health(Health.State.Checking) else health.reopened(System.currentTimeMillis())
        // Where the connection leaves from, and the server that is true for.
        var exit = health.exit
        var exitFor = currentTag.takeIf { exit != null }
        work.execute {
            // Asked again each time Bridge is opened: the address may have changed.
            var ask = true
            var misses = 0
            var everSucceeded = false
            while (round == healthRound) {
                val session = VpnState.session ?: break
                val started = System.currentTimeMillis()
                val delay = Clash.delay(session.clash, "proxy", 8_000)
                val now = Clash.current(session.clash)
                misses = if (delay > 0) 0 else misses + 1
                if (delay > 0) everSucceeded = true
                // Anti-DPI auto-rollback: fragmentation on, nothing ever carried, five
                // misses in a row -> retry this connection without it, once.
                val antiDpiMode = if (store.antiDpiSessionOff) "off" else AntiDpi.effective(
                    servers.firstOrNull { it.id == store.selected }?.let { AntiDpi.perConfigOf(it.link) },
                    store.core.antiDpiMode,
                )
                if (AntiDpi.rollbackDecision(antiDpiMode, misses, everSucceeded, antiDpiRolledBack) == AntiDpi.Rollback.RollBack) {
                    antiDpiRolledBack = true
                    store.antiDpiSessionOff = true
                    ui {
                        say(R.string.antidpi_rolled_back)
                        reconnect()
                    }
                    break
                }
                var moved = false
                if (delay > 0 && (exitFor != now || ask || exit == null) && (visible || exitFor != now)) {
                    // The answer is shown at once; asking for the place can take seconds.
                    val known = exit
                    if (known != null && exitFor == now) ui { if (round == healthRound) health = health.answered(delay, known, System.currentTimeMillis()) }
                    val found = exitLocation(session.proxy)
                    // No word about the same way out: what was known still holds.
                    if (found != null || exitFor != now) exit = found
                    exitFor = now
                    ask = false
                    // Remembered for the config's flag; Free WARP isn't in the list.
                    val country = found?.country
                    val id = now?.let { session.idOf(it) }
                    if (country != null && id != null && id != AUTO && !Ways.isWay(id)) {
                        store.update(id) { it.copy(exit = country) }
                        moved = true
                    }
                }
                val failed = misses >= HEALTH_MISSES
                val place = exit
                ui {
                    if (round == healthRound) {
                        currentTag = now
                        health = when {
                            delay > 0 -> health.answered(delay, place, System.currentTimeMillis())
                            failed -> health.failed()
                            else -> health
                        }
                        if (moved) servers = store.servers
                    }
                }
                val every = if (visible) HEALTH_EVERY_MS else HEALTH_HIDDEN_EVERY_MS
                while (round == healthRound && System.currentTimeMillis() - started < every) Thread.sleep(200)
            }
        }
    }

    /** Reads the speed every second while connected, from the Clash API. */
    private fun startTraffic() {
        val round = ++trafficRound
        work.execute {
            // Only while Bridge is on screen: every reading also draws the page again.
            while (round == trafficRound && visible) {
                val session = VpnState.session ?: break
                var (totalUp, totalDown) = Clash.totals(session.clash) ?: (traffic.totalUp to traffic.totalDown)
                runCatching {
                    Clash.traffic(session.clash, { round == trafficRound && visible }) { up, down ->
                        totalDown += down
                        totalUp += up
                        val t = Traffic(down, up, totalDown, totalUp)
                        ui { if (round == trafficRound) traffic = t }
                    }
                }
                if (round == trafficRound && visible) Thread.sleep(1_000)
            }
        }
    }

    /** For PageShots only: the sheet for a new version. */
    internal fun pretendUpdate(info: UpdateInfo) {
        update = UpdateState.Available(info)
        updateSheet = true
    }

    /** For PageShots only: how a working connection looks, without a VPN. `through` is the outbound in use. */
    internal fun pretend(health: Health, home: String, traffic: Traffic, through: String? = null) {
        this.health = health
        currentTag = through
        homeCountry = home
        this.traffic = traffic
    }

    /**
     * Where traffic leaves the VPN: IP, country code and city, from ipwho.is through the VPN, or
     * Cloudflare's own answer (no city) when that is blocked or slow.
     */
    private fun exitLocation(proxy: LocalAccess): Exit? {
        runCatching {
            val o = org.json.JSONObject(Net.through(proxy, "https://ipwho.is/", 8_000).body)
            val code = o.optString("country_code")
            if (o.optBoolean("success") && code.length == 2) {
                val at = if (o.has("latitude") && o.has("longitude")) o.getDouble("latitude") to o.getDouble("longitude") else null
                return Exit(o.optString("ip"), code.uppercase(), o.optString("city").ifEmpty { null }, at)
            }
        }
        return trace { Net.through(proxy, TRACE_URL, 10_000) }
    }

    private fun trace(get: () -> Page): Exit? {
        val body = runCatching { get().body }.getOrNull() ?: return null
        val fields = body.lines().associate { it.substringBefore('=') to it.substringAfter('=', "") }
        val ip = fields["ip"] ?: return null
        val code = fields["loc"]?.takeIf { it.length == 2 && it != "XX" } ?: return null
        return Exit(ip, code.uppercase(), null, null)
    }

    /**
     * The phone's own country, for the map. Bridge stays outside the VPN, so this asks Cloudflare
     * directly, as Bridge's other requests do; only the country is kept, never the address.
     */
    private fun findHome() {
        if (homeCountry != null) return
        work.execute {
            val country = trace { Net.direct(TRACE_URL, 8_000) }?.country
            if (country != null) ui { homeCountry = country }
        }
    }

    /** Runs the check again at once. */
    fun checkNow() {
        if (running) startHealthChecks()
    }

    // ---------- servers ----------

    fun parse(server: Server): Result<ParsedLink> {
        val members = Profile.groupMembers(server.link)
        if (members != null) {
            val names = members.map { id -> servers.firstOrNull { it.id == id }?.name ?: id }
            fun valid(id: String, seen: Set<String>): Boolean {
                if (id in seen) return false
                val member = servers.firstOrNull { it.id == id } ?: return false
                val nested = Profile.groupMembers(member.link) ?: return parse(member).isSuccess
                return nested.size >= 2 && nested.all { valid(it, seen + id) }
            }
            val ok = members.size >= 2 && members.all { valid(it, setOf(server.id)) }
            val kind = if (Profile.policyMembers(server.link) != null) "policy group" else "proxy chain"
            return if (ok) {
                Result.success(ParsedLink(server.name, names.joinToString(" › "), 0, kind, org.json.JSONObject()))
            } else {
                Result.failure(LinkException("$kind members are missing"))
            }
        }
        return parsed.getOrPut(server.link) { runCatching { ShareLink.parse(server.link) } }
    }

    fun select(id: String) {
        val before = store.selected
        store.selected = id
        selected = id
        // Chain mode exits through chainDefault, not selected: picking a server
        // must move the chain exit too, else reconnect silently exits elsewhere
        // (the Germany-exit report) and anti-DPI fragmentation stays invisible.
        if (foxChain && servers.any { it.id == id }) {
            store.chainDefault = id
            chainDefault = id
        }
        // The WARP account is made now, so connecting needn't wait for it.
        if (Warp.isWarp(id) && warpAvailable) work.execute { WarpRunner(app, File(app.filesDir, BridgeVpnService.WARP_LOG_FILE)).prepareAccount() }
        // Picked while still connecting: start again with the new one instead of finishing the old.
        if (status == VpnState.Status.Starting) {
            if (id != before) reconnect()
            return
        }
        val session = VpnState.session
        if (session != null && running) {
            val tag = if (id == AUTO) AUTO.takeIf { session.tags.size > 1 } else session.tags[id]
            if (tag == null) {
                say(R.string.reconnect_needed, action = Message.Action.Reconnect)
            } else {
                work.execute {
                    Clash.select(session.clash, tag)
                    // A server kept ready may not work right now (its address changed, or it went
                    // down): then connecting to it from the start is the honest answer, instead of a
                    // VPN that silently carries nothing. As on Windows (switchServer in core.ts).
                    val works = (1..2).any { Clash.delay(session.clash, tag, 6_000) > 0 }
                    ui {
                        if (VpnState.session !== session || store.selected != id) return@ui
                        if (works) {
                            checkNow()
                        } else {
                            say(R.string.switch_reconnecting)
                            reconnect()
                        }
                    }
                }
            }
        }
    }

    /** The server traffic goes through now: the chosen one, or the one Auto is on. */
    fun activeServer(): Server? {
        val list = servers
        list.firstOrNull { it.id == selected }?.let { return it }
        if (list.size == 1) return list.first()
        val id = currentTag?.let { VpnState.session?.idOf(it) } ?: return null
        return list.firstOrNull { it.id == id }
    }

    val autoSelected get() = servers.size > 1 && !Ways.isWay(selected) && servers.none { it.id == selected }

    val warpSelected get() = Warp.isWarp(selected)
    val foxSelected get() = Fox.isFox(selected)

    /** One of the free ways, or the advanced connection, is picked. */
    val waySelected get() = Ways.isWay(selected)

    /** The tunnels the running connection goes through, outer first; empty through a server of the user's own. */
    val liveHops: List<Hop> get() = if (running && (foxChain || currentTag == null || currentTag in WAY_TAGS || BoxConfig.isWarpTag(currentTag))) VpnState.session?.hops.orEmpty() else emptyList()

    /** The tunnels the choice means, with a relay the user chose; what Bridge adds by itself shows once it is used. */
    val chosenHops: List<Hop> get() {
        // In chain mode with a personal config or Auto picked, the first hop is Firefox VPN.
        val kind = Ways.kindOf(selected) ?: return when {
            selected == Ways.CHAIN -> chain
            foxChain -> listOf(Hop(WayKind.Firefox, foxLocation))
            else -> emptyList()
        }
        val relay = relays[kind]
        val own = Hop(kind, if (kind == WayKind.Warp && relay?.kind != null) "" else placeOf(kind))
        return if (relay?.kind != null) listOf(Hop(relay.kind, relay.location), own) else listOf(own)
    }

    fun placeOf(kind: WayKind): String = when (kind) {
        WayKind.Warp -> warpLocation
        WayKind.Firefox -> foxLocation
        else -> wayPlaces[kind].orEmpty()
    }

    private fun wayChanged(kind: WayKind?) {
        // Changing the path in use, also while it is still connecting, connects again with the new one.
        val inUse = if (kind == null) selected == Ways.CHAIN else selected == Ways.idOf(kind)
        if (inUse && status != VpnState.Status.Stopped) reconnect()
    }

    /** Puts a free way in use; a connection that is up, or on its way, starts again with it. */
    fun pickWay(id: String) {
        if (id == selected) return
        if (status == VpnState.Status.Stopped) return select(id)
        store.selected = id
        selected = id
        reconnect()
    }

    /** Where a way leaves from. Free WARP's and Firefox VPN's have their own functions, which also put them in use. */
    fun changePlace(kind: WayKind, location: String) {
        if (kind == WayKind.Warp) return changeWarpLocation(location)
        if (kind == WayKind.Firefox) return changeFoxLocation(location)
        if (location == placeOf(kind)) return
        store.setPlace(kind, location)
        wayPlaces = wayPlaces + (kind to location)
        wayChanged(kind)
    }

    fun changeRelay(kind: WayKind, relay: Relay) {
        if (relay == relays[kind]) return
        store.setRelay(kind, relay)
        relays = relays + (kind to relay)
        wayChanged(kind)
    }

    fun changeChain(hops: List<Hop>) {
        if (hops == chain) return
        store.chain = hops
        chain = hops
        wayChanged(null)
    }

    fun changePro(on: Boolean) {
        store.pro = on
        pro = on
    }

    /** Asks VeePN or VPN Gate for its locations, when they aren't known yet. */
    fun findPlaces(kind: WayKind) {
        if (kind != WayKind.VeePN && kind != WayKind.VpnGate || offered[kind]?.isNotEmpty() == true || kind in findingPlaces) return
        findingPlaces = findingPlaces + kind
        work.execute {
            val found = runCatching { freeWays.findPlaces(kind) }.getOrDefault(emptyList())
            ui {
                findingPlaces = findingPlaces - kind
                if (found.isNotEmpty()) offered = offered + (kind to found)
            }
        }
    }

    fun changeTorBridges(text: String) {
        work.execute {
            val kept = runCatching { freeWays.setOwnBridges(text) }.getOrDefault(emptyList())
            ui {
                torBridges = kept
                say(if (kept.isEmpty() && text.isNotBlank()) R.string.tor_bridges_bad else R.string.tor_bridges_saved, kept.size)
                wayChanged(WayKind.Tor)
            }
        }
    }

    // ---------- the full test ----------

    fun startWayTest() {
        // Beside a connection it would measure what that left of the line.
        if (tester != null || status != VpnState.Status.Stopped) return
        val kinds = ways.filter { it != WayKind.Firefox || foxAccounts?.any { a -> a.ready } == true }
        val one = WayTester(app, waysLog) { t -> ui { if (tester != null) wayTest = t } }
        tester = one
        wayTest = WayTest(true, System.currentTimeMillis(), Ways.toTest(kinds).map { WayTry(it) })
        work.execute {
            val done = runCatching { one.run(kinds) }.getOrNull() ?: one.last()
            ui {
                tester = null
                wayTest = done
            }
        }
    }

    fun stopWayTest() {
        tester?.stop()
    }

    /** Uses a way the test found: a network by itself, or one inside another. */
    fun useWay(hops: List<Hop>) {
        if (hops.size == 1) return pickWay(Ways.idOf(hops[0].kind))
        store.chain = hops
        chain = hops
        if (selected == Ways.CHAIN && status != VpnState.Status.Stopped) reconnect() else pickWay(Ways.CHAIN)
    }

    /** For PageShots only. */
    internal fun pretendTest(test: WayTest?) {
        wayTest = test
    }

    /** Whether the running connection goes through Firefox VPN (see throughWarp). */
    val throughFox get() = running && (currentTag?.let { it == BoxConfig.FOX_TAG } ?: (foxSelected && VpnState.session?.tags?.containsKey(Fox.ID) == true))

    /**
     * Whether the running connection goes through Free WARP: what sing-box uses now (its current
     * outbound), not what is picked, so the dashboard says WARP only while traffic goes there.
     * Before the first check knows, Free WARP picked and in the running config counts.
     */
    val throughWarp get() = running && (currentTag?.let { BoxConfig.isWarpTag(it) } ?: (warpSelected && VpnState.session?.tags?.containsKey(Warp.ID) == true))

    /** A subscription address, or text with share links in it (or a JSON config). */
    fun addText(text: String) {
        val trimmed = text.trim()
        val authority = trimmed.substringAfter("://", "").substringBefore('/').substringBefore('?').substringBefore('#')
        if (Regex("^https?://\\S+$", RegexOption.IGNORE_CASE).matches(trimmed) && '@' !in authority) {
            addSubscription(trimmed)
            return
        }
        addSingleLinks(trimmed)
    }

    /** Single config link(s) only (vless://, vmess://, …), into Manual. */
    fun addSingleLinks(text: String) {
        val trimmed = text.trim()
        if (WireGuardConf.isConf(trimmed)) {
            val result = runCatching { WireGuardConf.parse(trimmed) }
            result.onFailure { say(R.string.wg_corp_bad, it.message ?: it.toString()); return }
        }
        val links = ShareLink.extract(trimmed)
        val added = store.addLinks(links)
        reload()
        when {
            added > 0 && links.any {
                PattngProfiles.typeOf(it) == "aether" &&
                    runCatching { AetherProfile.fromLink(it).fingerprintOriginal == "go" }.getOrDefault(false)
            } -> say(R.string.aether_fingerprint_go_warning)
            added > 0 -> say(R.string.added_servers, added)
            else -> say(R.string.added_none)
        }
    }

    /**
     * Corporate WireGuard import: the .conf becomes an ordinary config, and the
     * chosen template optionally chains it with a personal config (dial order is
     * member order, exit is the last member).
     */
    fun importWireGuardConf(text: String, name: String, template: WireGuardConf.Template, personalId: String?) {
        val parsed = try {
            WireGuardConf.parse(text, name.trim())
        } catch (e: Exception) {
            say(R.string.wg_corp_bad, e.message ?: e.toString())
            return
        }
        val personal = personalId?.let { id -> servers.firstOrNull { it.id == id } }
        if (template != WireGuardConf.Template.CorporateOnly && personal == null) {
            say(R.string.wg_corp_bad, "کانفیگ شخصی انتخاب نشده است")
            return
        }
        var chainName: String? = null
        for (item in parsed) {
            val server = Server(UUID.randomUUID().toString(), item.name, item.link)
            store.addServer(server)
            if (personal != null) {
                val members = WireGuardConf.chainMembers(template, server.id, personal.id)
                chainName = members.mapNotNull { id ->
                    if (id == server.id) server.name else personal.name
                }.joinToString(" › ")
                val encoded = java.net.URLEncoder.encode(chainName, "UTF-8").replace("+", "%20")
                store.addServer(Server(UUID.randomUUID().toString(), chainName, "proxychain://${members.joinToString(",")}#$encoded"))
            }
        }
        reload()
        if (chainName != null) say(R.string.wg_corp_chain_done, chainName)
        else say(R.string.wg_corp_done, parsed.first().name)
    }

    /** Auto anti-DPI matrix: reconnects the selected config under each preset,
     * probes exit IP first in the fresh session, then staged real upload.
     * Every mode has a hard 25s deadline; cancel/failure restores the exact
     * previous mode, chain switch, selected/default servers and connection. */
    fun testAntiDpi() {
        if (antiDpiTestRunning) return
        if (!running || VpnState.session == null) {
            antiDpiTestResult = app.getString(R.string.antidpi_test_offline)
            say(R.string.antidpi_test_offline)
            return
        }
        antiDpiTestRunning = true
        val cancel = AtomicBoolean(false)
        antiDpiCancel = cancel
        val originalMode = store.core.antiDpiMode
        val originalChain = store.foxChain
        val originalSessionOff = store.antiDpiSessionOff
        val originalSelected = store.selected
        val originalChainDefault = store.chainDefault
        // Fragmentation inside a chain tunnel is invisible to DPI.
        if (foxChain) { store.foxChain = false; foxChain = false }
        val lines = mutableListOf(app.getString(R.string.antidpi_auto_start))
        antiDpiTestResult = lines.joinToString("\n")
        work.execute {
            var bestMode = originalMode
            var bestKbps = 0
            var completed = false
            try {
                for (mode in AntiDpi.AUTO_MATRIX) {
                    if (cancel.get()) break
                    val modeDeadline = System.currentTimeMillis() + 25_000
                    val oldGeneration = VpnState.session?.generation ?: 0L
                    ui {
                        store.core = store.core.copy(antiDpiMode = mode)
                        core = store.core
                        store.antiDpiSessionOff = false
                        lines += app.getString(R.string.antidpi_auto_trying, mode)
                        antiDpiTestResult = lines.joinToString("\n")
                        reconnect()
                    }
                    var session: VpnState.Session? = null
                    val reconnectDeadline = minOf(modeDeadline, System.currentTimeMillis() + 10_000)
                    while (!cancel.get() && System.currentTimeMillis() < reconnectDeadline) {
                        val candidate = VpnState.session
                        if (candidate != null && candidate.generation > oldGeneration && VpnState.status == VpnState.Status.Running) {
                            session = candidate; break
                        }
                        Thread.sleep(250)
                    }
                    var kbps = 0; var exit = ""; var country = ""; var detail = ""
                    if (session != null && !cancel.get()) {
                        // Exit first: proves the fresh session actually carries traffic
                        // and identifies its route before any upload can stall.
                        val control = Net.ProbeControl(); antiDpiProbe = control
                        runCatching {
                            val body = Net.through(
                                session.proxy, TRACE_URL, 6_000, control,
                                minOf(modeDeadline, System.currentTimeMillis() + 6_000),
                            ).body
                            country = body.lines().firstOrNull { it.startsWith("loc=") }?.substringAfter('=')?.trim().orEmpty()
                            val traceIp = body.lines().firstOrNull { it.startsWith("ip=") }?.substringAfter('=')?.trim().orEmpty()
                            exit = if (traceIp.count { it == '.' } == 3) traceIp else runCatching {
                                Net.through(session.proxy, IPV4_TRACE_URL, 4_000, control,
                                    minOf(modeDeadline, System.currentTimeMillis() + 4_000)).body.trim()
                                    .takeIf { it.count { c -> c == '.' } == 3 }.orEmpty()
                            }.getOrDefault("")
                        }
                        if (exit.isNotEmpty() && !cancel.get()) {
                            // Staged: 64KB proves the uplink, 256KB measures it. Each
                            // stage is socket-closed at its deadline by Net's watchdog.
                            for ((bytes, budget) in listOf(64 * 1024 to 6_000L, 256 * 1024 to 8_000L)) {
                                if (cancel.get() || System.currentTimeMillis() >= modeDeadline) break
                                val uploadControl = Net.ProbeControl(); antiDpiProbe = uploadControl
                                val result = Net.uploadThrough(
                                    session.proxy, bytes, budget.toInt(), uploadControl,
                                    minOf(modeDeadline, System.currentTimeMillis() + budget),
                                )
                                detail = "${result.bytesSent}B/${result.ms}ms ${result.endpoint}" +
                                    if (result.error.isNotEmpty()) " خطا: ${result.error}" else ""
                                if (result.ms <= 0) break
                                kbps = maxOf(kbps, (bytes * 8L * 1000L / result.ms).toInt())
                            }
                        }
                    }
                    if (kbps > bestKbps) { bestKbps = kbps; bestMode = mode }
                    ui {
                        lines += app.getString(R.string.antidpi_auto_row, mode, kbps, exit.ifEmpty { "?" }, country.ifEmpty { "?" }) +
                            if (detail.isNotEmpty()) " [$detail]" else ""
                        antiDpiTestResult = lines.joinToString("\n")
                    }
                }
                completed = !cancel.get()
            } finally {
                antiDpiProbe = null
                ui {
                    if (completed && bestKbps > 0) {
                        store.core = store.core.copy(antiDpiMode = bestMode)
                        store.antiDpiSessionOff = false
                        lines += app.getString(R.string.antidpi_auto_best, bestMode, bestKbps)
                    } else {
                        store.core = store.core.copy(antiDpiMode = originalMode)
                        store.foxChain = originalChain
                        foxChain = originalChain
                        store.antiDpiSessionOff = originalSessionOff
                        store.selected = originalSelected
                        selected = originalSelected
                        store.chainDefault = originalChainDefault
                        chainDefault = originalChainDefault
                        lines += app.getString(if (cancel.get()) R.string.antidpi_cancelled else R.string.antidpi_restore)
                    }
                    core = store.core
                    antiDpiTestResult = lines.joinToString("\n")
                    antiDpiTestRunning = false
                    reconnect()
                }
            }
        }
    }

    fun runChainHealth() {
        if (chainHealthRunning) return
        chainHealthRunning = true
        val setup = ChainHealth.Setup(
            connected = running,
            perApp = store.perApp,
            bypassIran = store.bypassIran,
            directDomains = store.directDomains.size,
            ipv6Enabled = store.core.ipv6,
            proxyOnly = store.core.proxyOnly,
        )
        val proxy = VpnState.session?.proxy
        work.execute {
            val report = ChainHealth.run(proxy, setup)
            ui {
                chainHealth = report
                chainHealthRunning = false
            }
        }
    }

    /** The cleaned log exactly as a report would carry it, for the preview. */
    @Volatile private var reportPreviewSnapshot: String? = null

    fun reportPreview(crash: Boolean = false): String {
        val crashText = if (crash) CrashNote.read(app.filesDir).orEmpty() else ""
        val text = LogSanitizer.sanitize(listOf(crashText, readLog()).filter { it.isNotBlank() }.joinToString("\n"))
        reportPreviewSnapshot = text // send exactly what was previewed
        return text
    }

    fun deviceLabel(): String =
        listOf(android.os.Build.MANUFACTURER, android.os.Build.MODEL).filter { it.isNotBlank() }.joinToString(" ")

    fun osLabel(): String = "Android ${android.os.Build.VERSION.RELEASE} (SDK ${android.os.Build.VERSION.SDK_INT})"

    /** Explicit send only: the Settings button and the crash prompt's send choice call this. */
    fun sendReport(description: String, crash: Boolean) {
        if (reportBusy) return
        if (description.isBlank()) {
            say(R.string.report_need_description)
            return
        }
        reportBusy = true
        work.execute {
            val report = BugReport.of(
                description = description,
                appVersion = BuildConfig.VERSION_NAME,
                device = deviceLabel(),
                osVersion = osLabel(),
                rawLog = reportPreviewSnapshot ?: listOf(
                    if (crash) CrashNote.read(app.filesDir).orEmpty() else "",
                    readLog(),
                ).filter { it.isNotBlank() }.joinToString("\n"),
                crash = crash,
            )
            reportPreviewSnapshot = null
            val result = runCatching { ReportSender.send(report, TokenVault.decrypt(store.accountToken)) }
            ui {
                reportBusy = false
                result.onSuccess {
                    if (crash) {
                        CrashNote.clear(app.filesDir)
                        crashPrompt = false
                    }
                    say(R.string.report_sent)
                }.onFailure { say(R.string.report_failed, it.message ?: it.toString()) }
            }
        }
    }

    fun dismissCrashPrompt(discard: Boolean) {
        if (discard) CrashNote.clear(app.filesDir)
        crashPrompt = false
    }

    /** A named subscription group: its configs stay under this group name in the tabs. */
    fun addSubscriptionGroup(name: String, url: String) {
        addSubscription(url.trim(), name.trim().ifEmpty { null })
    }

    fun addSubscription(url: String, groupName: String? = null) {
        val existing = store.subscriptions.firstOrNull { it.url == url }
        val subscription = (existing ?: Subscription(UUID.randomUUID().toString(), url, groupName ?: Uri.parse(url).host ?: url))
            .let { if (groupName != null) it.copy(name = groupName) else it }
        if (subscription.id in updating) return
        updating = updating + subscription.id
        markBusy(R.string.updating)
        work.execute {
            val result = runCatching { Subscriptions.fetch(url) }
            result.onSuccess { fetched ->
                store.replaceSubscription(subscription.copy(name = if (groupName != null) subscription.name else fetched.title ?: subscription.name, updatedAt = System.currentTimeMillis(), usage = fetched.usage ?: subscription.usage), fetched.links)
            }
            ui {
                markBusy(null)
                updating = updating - subscription.id
                reload()
                result.onSuccess { say(R.string.sub_added, it.links.size) }
                    .onFailure { say(R.string.sub_failed, subscription.name, it.message ?: it.toString()) }
            }
        }
    }

    /** Every subscription, or (when the app opens) those older than a day. The public list is found again too. */
    fun updateSubscriptions(onlyStale: Boolean, then: (() -> Unit)? = null) {
        val now = System.currentTimeMillis()
        val due = store.subscriptions.filter { !onlyStale || (it.autoUpdate && now - it.updatedAt > it.updateIntervalHours * 60L * 60L * 1000L) }
        if (due.isEmpty()) {
            if (!onlyStale && then == null) say(R.string.subs_updated)
            then?.invoke()
            return
        }
        if (due.any { it.public }) findPublic()
        val own = due.filter { !it.public && it.id !in updating }
        if (own.isEmpty()) return run { then?.invoke() }
        markBusy(R.string.updating)
        updating = updating + own.map { it.id }
        // All at once, each on its own thread: one slow panel doesn't hold up the rest.
        val left = java.util.concurrent.atomic.AtomicInteger(own.size)
        val failures = java.util.Collections.synchronizedList(mutableListOf<Pair<String, String>>())
        for (subscription in own) {
            work.execute {
                runCatching { Subscriptions.fetch(subscription.url) }
                    .onSuccess { store.replaceSubscription(subscription.copy(name = it.title ?: subscription.name, updatedAt = System.currentTimeMillis(), usage = it.usage ?: subscription.usage), it.links) }
                    .onFailure { failures += subscription.name to (it.message ?: it.toString()) }
                val last = left.decrementAndGet() == 0
                ui {
                    updating = updating - subscription.id
                    reload()
                    if (last) {
                        markBusy(null)
                        val first = failures.firstOrNull()
                        if (first != null) say(R.string.sub_failed, first.first, first.second) else if (!onlyStale) say(R.string.subs_updated)
                        then?.invoke()
                    }
                }
            }
        }
    }

    fun updateSubscription(subscription: Subscription) {
        if (subscription.public) findPublic() else addSubscription(subscription.url)
    }

    fun findPublic() {
        if (PublicConfigs.SUBSCRIPTION_ID in updating) return
        updating = updating + PublicConfigs.SUBSCRIPTION_ID
        markBusy(R.string.public_downloading)
        work.execute {
            val result = runCatching {
                PublicConfigs.find { step -> ui { busy = if (step == "test") R.string.public_testing else R.string.public_downloading } }
            }
            result.onSuccess { found ->
                if (found.isNotEmpty()) {
                    val subscription = Subscription(PublicConfigs.SUBSCRIPTION_ID, "", app.getString(R.string.public_sub_name), true, System.currentTimeMillis())
                    store.replaceSubscription(subscription, found.map { it.first }) { i, _ -> "Public ${i + 1}" }
                    val delays = found.toMap()
                    store.setDelays(store.servers.filter { it.subscription == subscription.id }.mapNotNull { s -> delays[s.link]?.let { s.id to it } }.toMap())
                }
            }
            ui {
                markBusy(null)
                updating = updating - PublicConfigs.SUBSCRIPTION_ID
                reload()
                result.onSuccess { found -> if (found.isEmpty()) say(R.string.public_none) else say(R.string.public_done, found.size) }
                    .onFailure { say(R.string.public_failed, it.message ?: it.toString()) }
            }
        }
    }

    /** Through the server when connected (a real request), otherwise how fast each address answers. `only` limits it to some servers. */
    fun measure(only: List<Server>? = null) {
        val list = only ?: store.servers
        if (list.isEmpty()) return
        val session = VpnState.session?.takeIf { running }
        val ids = list.map { it.id }.toSet()
        measuring = measuring + ids
        work.execute {
            val results = ConcurrentHashMap<String, Int>()
            val pool = Executors.newFixedThreadPool(if (session != null) 8 else 32)
            try {
                pool.invokeAll(
                    list.map { s ->
                        Callable {
                            val tag = session?.tags?.get(s.id)
                            val p = parse(s).getOrNull()
                            val delay = when {
                                session != null && tag != null -> bestOf { Clash.delay(session.clash, tag) }
                                p == null -> DELAY_FAILED
                                // Hysteria2 and TUIC run over UDP, so a TCP connection says nothing about them.
                                p.outbound.optString("type") in setOf("hysteria2", "tuic") || p.aether != null || p.port <= 0 -> null
                                else -> bestOf { Net.tcpDelay(p.host, p.port) }
                            }
                            if (delay != null) results[s.id] = delay
                            Unit
                        }
                    },
                )
            } finally {
                pool.shutdownNow()
            }
            store.setDelays(results)
            ui {
                measuring = measuring - ids
                reload()
            }
        }
    }

    /**
     * A config's delay from PING_TRIES tries, as on Windows (testLatency in core.ts): the first also
     * pays for the handshake and DNS, so it reads high, and one lost packet made a working server
     * look dead. The lowest counts; only misses on every try fail it. The search for public
     * configs keeps one try.
     */
    private fun bestOf(once: () -> Int): Int = Pings.best(List(PING_TRIES) { once() })

    fun removeServer(server: Server) {
        store.removeServer(server.id)
        reload()
    }

    fun removeSubscription(subscription: Subscription) {
        store.removeSubscription(subscription.id)
        reload()
    }

    /** PattNG-style proxy chain profile: members in order, exit is the last member. */
    fun createChain(name: String, memberIds: List<String>) {
        val members = memberIds.filter { id -> servers.any { it.id == id } }
        if (members.size < 2 || members.distinct().size != members.size) {
            say(R.string.chain_need_two)
            return
        }
        val chainName = name.trim().ifEmpty {
            members.mapNotNull { id -> servers.firstOrNull { it.id == id }?.name }.joinToString(" › ")
        }
        val encodedName = java.net.URLEncoder.encode(chainName, "UTF-8").replace("+", "%20")
        store.addServer(Server(UUID.randomUUID().toString(), chainName, "proxychain://${members.joinToString(",")}#$encodedName"))
        reload()
        say(R.string.chain_created)
    }

    fun createPolicy(name: String, memberIds: List<String>, mode: String, testUrl: String, interval: String, tolerance: String) {
        val members = memberIds.filter { id -> servers.any { it.id == id } }.distinct()
        if (members.size < 2) {
            say(R.string.chain_need_two)
            return
        }
        val policyName = name.trim().ifEmpty { "Policy group" }
        val link = PattngProfiles.encode("policy", mapOf(
            "remarks" to policyName, "members" to members.joinToString(","), "mode" to mode,
            "testUrl" to testUrl, "interval" to interval, "tolerance" to tolerance,
        ))
        store.addServer(Server(UUID.randomUUID().toString(), policyName, link))
        reload()
        say(R.string.policy_created)
    }

    /** Manual PattNG editor save. Returns false and shows the reason when invalid. */
    fun saveManualProfile(type: String, fields: Map<String, String>, existing: Server? = null): Boolean {
        val clean = fields.toMutableMap()
        if (type == "aether" && clean["identity"].isNullOrEmpty()) {
            clean["identity"] = UUID.randomUUID().toString()
        }
        val link = try {
            PattngProfiles.encode(type, clean)
        } catch (e: Exception) {
            say(R.string.manual_bad, e.message ?: type)
            return false
        }
        val name = clean["remarks"]?.trim()?.takeIf { it.isNotEmpty() } ?: ShareLink.nameOf(link)
        val valid = if (Profile.groupMembers(link) != null) {
            Profile.groupMembers(link).orEmpty().size >= 2
        } else {
            runCatching { ShareLink.parse(link) }.isSuccess
        }
        if (!valid) {
            say(R.string.manual_bad, type)
            return false
        }
        if (existing == null) {
            store.addServer(Server(UUID.randomUUID().toString(), name, link))
            say(R.string.manual_created, name)
        } else {
            store.servers = store.servers.map {
                if (it.id == existing.id) it.copy(name = name, link = link, subscription = null, delay = null, exit = null) else it
            }
            say(R.string.server_saved)
        }
        parsed.clear()
        reload()
        noteReconnect()
        return true
    }

    fun registerAetherKeys(fields: Map<String, String>, mode: String) {
        if (aetherBusy) return
        aetherBusy = true
        val clean = fields.toMutableMap()
        if (clean["identity"].isNullOrEmpty()) clean["identity"] = UUID.randomUUID().toString()
        work.execute {
            val result = runCatching {
                val profile = AetherProfile(clean).also { it.validate() }
                AetherRunner(app, File(app.filesDir, BridgeVpnService.WARP_LOG_FILE)).register(profile, mode)
            }
            ui {
                aetherBusy = false
                result.onSuccess { say(R.string.aether_keys_done) }
                    .onFailure { say(R.string.aether_keys_failed, it.message ?: it.toString()) }
            }
        }
    }

    fun scanAether(fields: Map<String, String>) {
        if (aetherBusy) return
        aetherBusy = true
        val clean = fields.toMutableMap()
        if (clean["identity"].isNullOrEmpty()) clean["identity"] = UUID.randomUUID().toString()
        work.execute {
            val result = runCatching {
                val profile = AetherProfile(clean).also { it.validate() }
                AetherRunner(app, File(app.filesDir, BridgeVpnService.WARP_LOG_FILE)).scan(profile)
            }
            ui {
                aetherBusy = false
                result.onSuccess { say(R.string.aether_scan_done) }
                    .onFailure { say(R.string.aether_scan_failed, it.message ?: it.toString()) }
            }
        }
    }

    fun clearPsiphonData(fields: Map<String, String>) {
        work.execute {
            val raw = fields["identity"].orEmpty().ifEmpty { fields["remarks"].orEmpty() }
            val safe = raw.replace(Regex("[^A-Za-z0-9._-]"), "_").take(80).ifEmpty { "profile" }
            val dirs = listOf(File(app.filesDir, "aether-profiles/$safe"), app.filesDir)
            var removed = 0
            dirs.forEach { dir ->
                dir.listFiles()?.filter { it.name.contains("psiphon", ignoreCase = true) }?.forEach {
                    if (it.deleteRecursively()) removed++
                }
            }
            ui { say(R.string.server_saved, "Psiphon data cleared ($removed)") }
        }
    }

    fun duplicateServer(server: Server) {
        val link = if (PattngProfiles.typeOf(server.link) == "aether") {
            val fields = PattngProfiles.decode(server.link).second.toMutableMap()
            fields["identity"] = UUID.randomUUID().toString()
            fields["remarks"] = server.name + " (copy)"
            PattngProfiles.encode("aether", fields)
        } else server.link
        store.addServer(server.copy(id = UUID.randomUUID().toString(), name = server.name + " (copy)", link = link, subscription = null, delay = null, exit = null))
        reload()
    }

    /** Editing a subscription config detaches it to Manual so updates cannot overwrite the edit. */
    fun updateServer(server: Server, name: String, link: String): Boolean {
        val cleanName = name.trim().ifEmpty { server.name }
        val cleanLink = link.trim()
        val valid = if (Profile.groupMembers(cleanLink) != null) {
            val members = Profile.groupMembers(cleanLink).orEmpty()
            members.size >= 2 && members.all { id -> servers.any { it.id == id } }
        } else {
            runCatching { ShareLink.parse(cleanLink) }.isSuccess
        }
        if (!valid) {
            say(R.string.server_bad_link, cleanLink.substringBefore("://"))
            return false
        }
        store.servers = store.servers.map {
            if (it.id == server.id) it.copy(name = cleanName, link = cleanLink, subscription = null, delay = null, exit = null) else it
        }
        reload()
        say(R.string.server_saved)
        noteReconnect()
        return true
    }

    fun setSubscriptionAuto(subscription: Subscription, autoUpdate: Boolean, intervalHours: Int) {
        store.updateSubscriptionSettings(subscription.id, autoUpdate, intervalHours)
        reload()
    }

    fun updateSubscriptionDetails(subscription: Subscription, name: String, url: String, autoUpdate: Boolean, intervalHours: Int) {
        val cleanUrl = url.trim()
        if (cleanUrl.isEmpty()) return
        store.subscriptions = store.subscriptions.map {
            if (it.id == subscription.id) it.copy(
                name = name.trim().ifEmpty { it.name }, url = cleanUrl,
                autoUpdate = autoUpdate, updateIntervalHours = intervalHours.coerceIn(1, 168),
            ) else it
        }
        reload()
        say(R.string.server_saved)
    }

    fun saveCore(value: CoreSettings) {
        if (value.finalMask.isNotBlank() && runCatching { org.json.JSONObject(value.finalMask) }.isFailure) {
            say(R.string.manual_bad, "finalmask JSON")
            return
        }
        store.core = value.copy(
            localProxyPort = value.localProxyPort.coerceIn(0, 65535),
            muxConcurrency = value.muxConcurrency.coerceIn(1, 1024),
            xudpConcurrency = value.xudpConcurrency.coerceIn(1, 1024),
            mtu = value.mtu.coerceIn(576, 9000),
            logLevel = value.logLevel.takeIf { it in setOf("trace", "debug", "info", "warn", "error", "fatal", "panic") } ?: "info",
            dnsStrategy = value.dnsStrategy.takeIf { it in setOf("prefer_ipv4", "prefer_ipv6", "ipv4_only", "ipv6_only") } ?: "ipv4_only",
            antiDpiMode = "off",
        )
        store.antiDpiSessionOff = false
        antiDpiRolledBack = false
        core = store.core
        say(R.string.core_saved)
        noteReconnect()
    }

    fun exportAllLinks(): String = store.servers.joinToString("\n") { it.link }

    fun webDavBackup(upload: Boolean) {
        val settings = store.core
        if (settings.webDavUrl.isBlank()) {
            say(R.string.webdav_need_url)
            return
        }
        work.execute {
            val result = runCatching {
                if (upload) WebDav.put(settings.webDavUrl, settings.webDavUser, settings.webDavPassword, backupText())
                else WebDav.get(settings.webDavUrl, settings.webDavUser, settings.webDavPassword)
            }
            ui {
                result.onSuccess { text ->
                    if (upload) say(R.string.webdav_uploaded)
                    else if (restoreBackup(text)) say(R.string.webdav_restored) else say(R.string.backup_bad)
                }.onFailure { say(R.string.webdav_failed, it.message ?: it.toString()) }
            }
        }
    }

    fun updateGeoAssets() {
        work.execute {
            val result = runCatching { GeoAssets.update(app) }
            ui {
                result.onSuccess { say(R.string.geo_updated) }
                    .onFailure { say(R.string.geo_failed, it.message ?: it.toString()) }
                noteReconnect()
            }
        }
    }

    fun importRuleSet(name: String, bytes: ByteArray) {
        work.execute {
            val result = runCatching { GeoAssets.importRuleSet(app, name, bytes) }
            ui {
                result.onSuccess { saved ->
                    val next = store.core.copy(ruleSets = (store.core.ruleSets + saved).distinct())
                    store.core = next
                    core = next
                    say(R.string.ruleset_imported, saved)
                    noteReconnect()
                }.onFailure { say(R.string.geo_failed, it.message ?: it.toString()) }
            }
        }
    }

    fun saveRouting(direct: String, proxy: String, dns: String) {
        fun domains(text: String) = text.lines().map { it.trim().lowercase().removePrefix(".") }
            .filter { it.matches(Regex("[a-z0-9.-]+\\.[a-z]{2,}")) }.distinct()
        store.directDomains = domains(direct)
        store.proxyDomains = domains(proxy)
        store.remoteDns = dns.trim().takeIf { it.matches(Regex("[0-9.]+")) } ?: "1.1.1.1"
        directDomains = store.directDomains
        proxyDomains = store.proxyDomains
        remoteDns = store.remoteDns
        say(R.string.routing_saved)
        noteReconnect()
    }

    fun backupText(): String = Backup.export(store)

    fun restoreBackup(text: String): Boolean {
        if (!Backup.restore(store, text)) {
            say(R.string.backup_bad)
            return false
        }
        reload()
        perApp = store.perApp
        chosenApps = store.apps
        bypassIran = store.bypassIran
        fakeIp = store.fakeIp
        detailedLog = store.detailedLog
        directDomains = store.directDomains
        proxyDomains = store.proxyDomains
        remoteDns = store.remoteDns
        foxChain = store.foxChain
        chainDefault = store.chainDefault
        core = store.core
        parsed.clear()
        say(R.string.backup_restored)
        noteReconnect()
        return true
    }

    // ---------- apps ----------

    fun changePerApp(on: Boolean) {
        store.perApp = on
        perApp = on
        if (on || store.apps.isNotEmpty()) localError = null
        noteReconnect()
    }

    fun toggleApp(packageName: String) {
        val chosen = store.apps
        store.apps = if (packageName in chosen) chosen - packageName else chosen + packageName
        chosenApps = store.apps
        localError = null
        noteReconnect()
    }

    fun loadApps() {
        if (installedApps != null) return
        work.execute {
            val pm = app.packageManager
            val launcher = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
            val found = pm.queryIntentActivities(launcher, 0)
                .distinctBy { it.activityInfo.packageName }
                .filter { it.activityInfo.packageName != app.packageName }
                .map { InstalledApp(it.loadLabel(pm).toString(), it.activityInfo.packageName, runCatching { it.loadIcon(pm) }.getOrNull()) }
                .sortedBy { it.label.lowercase() }
            ui { installedApps = found }
        }
    }

    // ---------- settings ----------

    /** Updates every subscription and then tests every server: the dashboard's refresh. */
    fun refreshAll() {
        updateSubscriptions(onlyStale = false) { measure() }
    }

    fun changeDetailedLog(on: Boolean) {
        store.detailedLog = on
        detailedLog = on
        noteReconnect()
    }

    fun changeFakeIp(on: Boolean) {
        store.fakeIp = on
        fakeIp = on
        noteReconnect()
    }

    /**
     * Picks Free WARP's location. That also puts Free WARP in use, and a connection already up
     * connects again with it, as on Windows.
     */
    fun changeWarpLocation(location: String) {
        val changed = location != warpLocation || !warpSelected
        store.warpLocation = location
        warpLocation = location
        if (!warpSelected) {
            store.selected = Warp.ID
            selected = Warp.ID
            if (warpAvailable) work.execute { WarpRunner(app, File(app.filesDir, BridgeVpnService.WARP_LOG_FILE)).prepareAccount() }
        }
        if (changed && status != VpnState.Status.Stopped) reconnect()
    }

    // ---------- Firefox VPN ----------

    fun foxCore() = FoxCore.get(app)

    private var foxPretend = false

    private fun foxProblem(e: Throwable): String = (e as? FoxException)?.let { app.getString(it.res) } ?: e.message ?: e.toString()

    @Volatile private var foxLoading = false
    @Volatile private var foxFailedAt = 0L

    /** Asks the core for the accounts and locations; starts it the first time. */
    fun loadFox(force: Boolean = false) {
        if (!foxAvailable || foxPretend || foxLoading) return
        // Several screens ask at once when the box opens. One attempt at a time, and a
        // short pause after a failure, prevents a dashboard-port retry storm in Logs.
        if (!force && foxError != null && System.currentTimeMillis() - foxFailedAt < 10_000) return
        foxLoading = true
        work.execute {
            runCatching { foxCore().accounts() to foxCore().locations() }
                .onSuccess { (accounts, locations) ->
                    ui {
                        foxAccounts = accounts
                        // Opening the box measures the locations by itself, connected or not, at most every 10 minutes, as on Windows.
                        if (accounts.any { it.ready } && System.currentTimeMillis() - foxMeasuredAt >= FOX_PING_EVERY_MS) pingFox(fresh = false)
                        if (locations.isNotEmpty()) foxLocations = locations
                        foxError = null
                    }
                }
                .onFailure { e ->
                    foxFailedAt = System.currentTimeMillis()
                    ui { foxError = foxProblem(e) }
                }
            foxLoading = false
        }
    }

    /** Puts Firefox VPN in use, connecting again if a connection is up. */
    fun selectFox() {
        if (foxSelected) return
        store.selected = Fox.ID
        selected = Fox.ID
        if (status != VpnState.Status.Stopped) reconnect()
    }

    /** Picks Firefox VPN's location; it also puts Firefox VPN in use, and a connection up connects again. */
    fun changeFoxLocation(code: String) {
        val changed = code != foxLocation || !foxSelected
        store.foxLocation = code
        foxLocation = code
        if (!foxSelected) {
            store.selected = Fox.ID
            selected = Fox.ID
        }
        if (changed && status != VpnState.Status.Stopped) reconnect()
    }

    /** Puts this Mozilla account in use; a connection through Firefox VPN moves to it. */
    fun activateFoxAccount(id: String) {
        work.execute {
            runCatching { foxCore().activateAccount(id) }.onFailure { e -> ui { foxError = foxProblem(e) } }
            loadFox(force = true)
        }
    }

    fun removeFoxAccount(id: String) {
        work.execute {
            runCatching { foxCore().removeAccount(id) }.onFailure { e -> ui { foxError = foxProblem(e) } }
            loadFox(force = true)
        }
    }

    /** Measures every location, connected or not (signed in), up to two minutes. */
    private var foxMeasuredAt = 0L

    fun pingFox(fresh: Boolean = true) {
        if (foxPinging || foxPretend || foxAccounts?.any { it.ready } != true) return
        foxMeasuredAt = System.currentTimeMillis()
        foxPinging = true
        work.execute {
            runCatching { foxCore().pingLocations(fresh) }
                .onSuccess { ui { foxLocations = it } }
                // A measurement Bridge started by itself fails quietly; the saved pings stay.
                .onFailure { e -> if (fresh) ui { foxError = foxProblem(e) } }
            ui { foxPinging = false }
        }
    }

    /** For PageShots only: Firefox VPN with accounts and locations, without its core. */
    internal fun pretendFox(accounts: List<Fox.Account>, locations: List<Fox.Location>) {
        foxPretend = true
        foxAccounts = accounts
        foxLocations = locations
        foxError = null
    }

    fun changeBypassIran(on: Boolean) {
        store.bypassIran = on
        bypassIran = on
        noteReconnect()
    }

    // ---------- the log ----------

    /** What sing-box and Xray wrote during the last connection. */
    fun readLog(): String {
        val box = readTail(File(app.filesDir, BridgeVpnService.LOG_FILE))
        val xray = readTail(File(app.filesDir, BridgeVpnService.XRAY_LOG_FILE), 32 * 1024)
        val warp = readTail(File(app.filesDir, BridgeVpnService.WARP_LOG_FILE), 32 * 1024)
        val fox = readTail(File(app.filesDir, FoxCore.LOG_FILE), 32 * 1024)
        return listOf(warp, fox, box, xray).filter { it.isNotBlank() }.joinToString("\n")
    }

    private fun readTail(file: File, max: Long = 64 * 1024): String {
        if (!file.exists()) return ""
        return runCatching {
            RandomAccessFile(file, "r").use { f ->
                val start = (f.length() - max).coerceAtLeast(0)
                f.seek(start)
                val bytes = ByteArray((f.length() - start).toInt())
                f.readFully(bytes)
                String(bytes, Charsets.UTF_8).let { if (start > 0) it.substringAfter('\n') else it }
            }
        }.getOrDefault("")
    }

    companion object {
        const val TRACE_URL = "https://www.cloudflare.com/cdn-cgi/trace"
        const val IPV4_TRACE_URL = "https://ipv4.icanhazip.com"
    }
}
