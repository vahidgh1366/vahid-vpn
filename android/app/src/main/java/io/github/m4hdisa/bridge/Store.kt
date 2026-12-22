package io.github.m4hdisa.bridge

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import java.util.UUID

/**
 * A server the user added, by hand or from a subscription. Only the link is kept; it is parsed
 * when needed. `exit` is the country traffic left from when Bridge was connected through it.
 */
data class Server(
    val id: String,
    val name: String,
    val link: String,
    val subscription: String? = null,
    val delay: Int? = null,
    val exit: String? = null,
) {
    /** Where it is: the country seen when connected, or a guess from its name. */
    val country: String? get() = exit ?: Regions.guess(name)

    fun toJson(): JSONObject = JSONObject().put("id", id).put("name", name).put("link", link).also { o ->
        subscription?.let { o.put("subscription", it) }
        delay?.let { o.put("delay", it) }
        exit?.let { o.put("exit", it) }
    }

    companion object {
        fun fromJson(o: JSONObject) = Server(
            o.getString("id"),
            o.optString("name"),
            o.getString("link"),
            o.optString("subscription").ifEmpty { null },
            if (o.has("delay")) o.getInt("delay") else null,
            o.optString("exit").ifEmpty { null },
        )

        fun fromLink(link: String, subscription: String? = null, name: String? = null) =
            Server(UUID.randomUUID().toString(), name ?: ShareLink.nameOf(link), link.trim(), subscription)
    }
}

/**
 * A subscription URL. `public` marks the free public configs, which Auto uses only when there is
 * nothing else. `usage` is the traffic and end date the panel reported, if it did.
 */
data class Subscription(val id: String, val url: String, val name: String, val public: Boolean = false, val updatedAt: Long = 0, val usage: Usage? = null, val autoUpdate: Boolean = true, val updateIntervalHours: Int = 24) {
    fun toJson(): JSONObject = JSONObject().put("id", id).put("url", url).put("name", name).put("public", public).put("updatedAt", updatedAt).put("autoUpdate", autoUpdate).put("updateIntervalHours", updateIntervalHours).also { o ->
        usage?.let { o.put("used", it.used).put("total", it.total).put("expire", it.expire).put("remaining", it.remaining) }
    }

    companion object {
        fun fromJson(o: JSONObject) = Subscription(
            o.getString("id"),
            o.getString("url"),
            o.optString("name"),
            o.optBoolean("public"),
            o.optLong("updatedAt"),
            if (o.has("used") || o.has("total") || o.has("expire")) Usage(o.optLong("used"), o.optLong("total"), o.optLong("expire"), o.optLong("remaining")) else null,
            o.optBoolean("autoUpdate", true),
            o.optInt("updateIntervalHours", 24).coerceIn(1, 168),
        )
    }
}

/** A measured delay that failed. */
const val DELAY_FAILED = -1

/** The choice that lets sing-box pick the fastest working server. */
const val AUTO = "auto"

/** PattNG/v2rayNG-style core settings, applied to the sing-box/Xray config that is built. */
data class CoreSettings(
    val proxyOnly: Boolean = false,
    val localProxyPort: Int = 0,
    val allowLan: Boolean = false,
    val localProxyUser: String = "",
    val localProxyPassword: String = "",
    val sniffing: Boolean = true,
    val bypassLan: Boolean = true,
    val ipv6: Boolean = false,
    val allowInsecure: Boolean = false,
    val fingerprint: String = "",
    val mux: Boolean = false,
    val muxConcurrency: Int = 8,
    val xudpConcurrency: Int = 16,
    val fragment: Boolean = false,
    val fragmentPackets: String = "tlshello",
    val fragmentLength: String = "10-20",
    val fragmentDelay: String = "10-20",
    val finalMask: String = "",
    /** Anti-DPI TLS fragmentation default for configs without their own: off/record/tcp/xray. */
    val antiDpiMode: String = "off",
    val mtu: Int = 1280,
    val logLevel: String = "info",
    val testUrl: String = "https://www.gstatic.com/generate_204",
    val directDns: String = "",
    val dnsStrategy: String = "ipv4_only",
    val customRules: List<String> = emptyList(),
    val ruleSets: List<String> = emptyList(),
    val webDavUrl: String = "",
    val webDavUser: String = "",
    val webDavPassword: String = "",
    val pattng: Map<String, String> = emptyMap(),
)

/** Everything the user set. Stays on the phone; apps may not back it up (allowBackup is off). */
class Store(context: Context) {
    private val prefs = context.getSharedPreferences("bridge", Context.MODE_PRIVATE)

    init {
        migrate()
    }

    @get:Synchronized @set:Synchronized
    var servers: List<Server>
        get() = readArray("servers").map { Server.fromJson(it) }
        set(value) = prefs.edit().putString("servers", JSONArray(value.map { it.toJson() }).toString()).apply()

    @get:Synchronized @set:Synchronized
    var subscriptions: List<Subscription>
        get() = readArray("subscriptions").map { Subscription.fromJson(it) }
        set(value) = prefs.edit().putString("subscriptions", JSONArray(value.map { it.toJson() }).toString()).apply()

    /** A server id, or AUTO. */
    var selected: String
        get() = prefs.getString("selected", AUTO) ?: AUTO
        set(value) = prefs.edit().putString("selected", value).apply()

    /** On: only the chosen apps use the VPN. Off: every app does. */
    var perApp: Boolean
        get() = prefs.getBoolean("perApp", false)
        set(value) = prefs.edit().putBoolean("perApp", value).apply()

    var apps: Set<String>
        get() = prefs.getStringSet("apps", emptySet()) ?: emptySet()
        set(value) = prefs.edit().putStringSet("apps", value).apply()

    /** Iranian sites and addresses skip the VPN, as on Windows. */
    var bypassIran: Boolean
        get() = prefs.getBoolean("bypassIran", true)
        set(value) = prefs.edit().putBoolean("bypassIran", value).apply()

    /**
     * Instant made-up DNS answers (see BoxConfig); off: real answers over DNS-over-HTTPS. Off by
     * default: Android and apps such as Instagram keep made-up answers after a reconnect, and
     * those only work while sing-box still knows what they stand for.
     */
    var fakeIp: Boolean
        get() = prefs.getBoolean("fakeIp2", false)
        set(value) = prefs.edit().putBoolean("fakeIp2", value).apply()

    /** PattNG-style custom routing: domain suffixes that always skip / always use the VPN. */
    var directDomains: List<String>
        get() = prefs.getString("directDomains", "")!!.lines().map { it.trim().lowercase().removePrefix(".") }.filter { it.isNotEmpty() }.distinct()
        set(value) = prefs.edit().putString("directDomains", value.joinToString("\n")).apply()

    var proxyDomains: List<String>
        get() = prefs.getString("proxyDomains", "")!!.lines().map { it.trim().lowercase().removePrefix(".") }.filter { it.isNotEmpty() }.distinct()
        set(value) = prefs.edit().putString("proxyDomains", value.joinToString("\n")).apply()

    /** Remote DNS-over-HTTPS server IP used through the selected outbound. */
    var remoteDns: String
        get() = prefs.getString("remoteDns", "1.1.1.1") ?: "1.1.1.1"
        set(value) = prefs.edit().putString("remoteDns", value.trim().ifEmpty { "1.1.1.1" }).apply()

    var core: CoreSettings
        get() = CoreSettings(
            proxyOnly = prefs.getBoolean("core.proxyOnly", false),
            localProxyPort = prefs.getInt("core.localProxyPort", 0),
            allowLan = prefs.getBoolean("core.allowLan", false),
            localProxyUser = prefs.getString("core.localProxyUser", "") ?: "",
            localProxyPassword = prefs.getString("core.localProxyPassword", "") ?: "",
            sniffing = prefs.getBoolean("core.sniffing", true),
            bypassLan = prefs.getBoolean("core.bypassLan", true),
            ipv6 = prefs.getBoolean("core.ipv6", false),
            allowInsecure = prefs.getBoolean("core.allowInsecure", false),
            fingerprint = prefs.getString("core.fingerprint", "") ?: "",
            mux = prefs.getBoolean("core.mux", false),
            muxConcurrency = prefs.getInt("core.muxConcurrency", 8),
            xudpConcurrency = prefs.getInt("core.xudpConcurrency", 16),
            fragment = prefs.getBoolean("core.fragment", false),
            fragmentPackets = prefs.getString("core.fragmentPackets", "tlshello") ?: "tlshello",
            // 100-200 was the old default and left the SNI intact; migrate it.
            fragmentLength = (prefs.getString("core.fragmentLength", "10-20") ?: "10-20")
                .let { if (it == "100-200") "10-20" else it },
            fragmentDelay = prefs.getString("core.fragmentDelay", "10-20") ?: "10-20",
            finalMask = prefs.getString("core.finalMask", "") ?: "",
            antiDpiMode = AntiDpi.canonical(prefs.getString("core.antiDpiMode", "off")),
            mtu = prefs.getInt("core.mtu", 1280).let { if (it == 9000) 1280 else it },
            logLevel = prefs.getString("core.logLevel", "info") ?: "info",
            testUrl = prefs.getString("core.testUrl", "https://www.gstatic.com/generate_204") ?: "https://www.gstatic.com/generate_204",
            directDns = prefs.getString("core.directDns", "") ?: "",
            dnsStrategy = prefs.getString("core.dnsStrategy", "ipv4_only") ?: "ipv4_only",
            customRules = (prefs.getString("core.customRules", "") ?: "").lines().map { it.trim() }.filter { it.isNotEmpty() },
            ruleSets = (prefs.getString("core.ruleSets", "") ?: "").lines().map { it.trim() }.filter { it.isNotEmpty() }.distinct(),
            webDavUrl = prefs.getString("core.webDavUrl", "") ?: "",
            webDavUser = prefs.getString("core.webDavUser", "") ?: "",
            webDavPassword = prefs.getString("core.webDavPassword", "") ?: "",
            pattng = runCatching {
                val obj = JSONObject(prefs.getString("core.pattng", "{}") ?: "{}")
                obj.keys().asSequence().associateWith { obj.optString(it) }
            }.getOrDefault(emptyMap()),
        )
        set(value) {
            prefs.edit()
                .putBoolean("core.proxyOnly", value.proxyOnly)
                .putInt("core.localProxyPort", value.localProxyPort.coerceIn(0, 65535))
                .putBoolean("core.allowLan", value.allowLan)
                .putString("core.localProxyUser", value.localProxyUser)
                .putString("core.localProxyPassword", value.localProxyPassword)
                .putBoolean("core.sniffing", value.sniffing)
                .putBoolean("core.bypassLan", value.bypassLan)
                .putBoolean("core.ipv6", value.ipv6)
                .putBoolean("core.allowInsecure", value.allowInsecure)
                .putString("core.fingerprint", value.fingerprint)
                .putBoolean("core.mux", value.mux)
                .putInt("core.muxConcurrency", value.muxConcurrency.coerceIn(-1, 1024))
                .putInt("core.xudpConcurrency", value.xudpConcurrency.coerceIn(-1, 1024))
                .putBoolean("core.fragment", value.fragment)
                .putString("core.fragmentPackets", value.fragmentPackets)
                .putString("core.fragmentLength", value.fragmentLength)
                .putString("core.fragmentDelay", value.fragmentDelay)
                .putString("core.finalMask", value.finalMask)
                .putString("core.antiDpiMode", AntiDpi.canonical(value.antiDpiMode))
                .putInt("core.mtu", value.mtu.coerceIn(576, 9000))
                .putString("core.logLevel", value.logLevel)
                .putString("core.testUrl", value.testUrl)
                .putString("core.directDns", value.directDns)
                .putString("core.dnsStrategy", value.dnsStrategy)
                .putString("core.customRules", value.customRules.joinToString("\n"))
                .putString("core.ruleSets", value.ruleSets.distinct().joinToString("\n"))
                .putString("core.webDavUrl", value.webDavUrl)
                .putString("core.webDavUser", value.webDavUser)
                .putString("core.webDavPassword", value.webDavPassword)
                .putString("core.pattng", JSONObject(value.pattng).toString())
                .apply()
        }

    /** Round-robin Policy groups advance once per connection build. */
    @Synchronized
    fun nextPolicyIndex(policyId: String, size: Int): Int {
        if (size <= 0) return 0
        val key = "policy.roundRobin.$policyId"
        val next = prefs.getInt(key, 0)
        prefs.edit().putInt(key, next + 1).apply()
        return Math.floorMod(next, size)
    }

    /** Firefox VPN's country code, or empty for the one Mozilla recommends. */
    var foxLocation: String
        get() = prefs.getString("foxLocation", "") ?: ""
        set(value) = prefs.edit().putString("foxLocation", value).apply()

    /**
     * Proxy chain: a personal config is dialed through Firefox VPN (Arman) first, so the exit
     * address stays the personal server's. Firefox VPN alone remains its own choice on Servers.
     */
    var foxChain: Boolean
        get() = prefs.getBoolean("foxChain", false)
        set(value) = prefs.edit().putBoolean("foxChain", value).apply()

    /** The personal config the proxy chain uses by default (a server id, from any subscription group or manual). */
    var chainDefault: String
        get() = prefs.getString("chainDefault", "") ?: ""
        set(value) = prefs.edit().putString("chainDefault", value).apply()

    /** Free WARP's location (Warp.FASTEST, Warp.IRAN, Warp.ANY or a country Psiphon leaves from). */
    var warpLocation: String
        get() = Warp.location(prefs.getString("warpLocation", null))
        set(value) = prefs.edit().putString("warpLocation", value).apply()

    /** Where each free way leaves from (a Hop's location); Free WARP's and Firefox VPN's are their own settings. */
    fun placeOf(kind: WayKind): String = when (kind) {
        WayKind.Warp -> ""
        WayKind.Firefox -> foxLocation
        else -> prefs.getString("place.${kind.id}", "") ?: ""
    }

    fun setPlace(kind: WayKind, location: String) = when (kind) {
        WayKind.Warp -> warpLocation = location
        WayKind.Firefox -> foxLocation = location
        else -> prefs.edit().putString("place.${kind.id}", location).apply()
    }

    /** What carries each way to its network. */
    fun relayOf(kind: WayKind): Relay = Relay.of(prefs.getString("relay.${kind.id}", null))

    fun setRelay(kind: WayKind, relay: Relay) = prefs.edit().putString("relay.${kind.id}", relay.text()).apply()

    /** The advanced connection's tunnels, outer first. */
    var chain: List<Hop>
        get() = Hop.list(prefs.getString("chain", null)).takeIf { it.size == 2 } ?: listOf(Hop(WayKind.Warp), Hop(WayKind.Opera))
        set(value) = prefs.edit().putString("chain", Hop.text(value)).apply()

    /** The Dashboard's path shows the relay too and lets it be chosen. */
    var pro: Boolean
        get() = prefs.getBoolean("pro", false)
        set(value) = prefs.edit().putBoolean("pro", value).apply()

    /** The Telegram channel was offered once (see TelegramInvite); it is not offered again. */
    /** The background question shown once after Bridge is installed (or updated to 0.6.1). */
    var backgroundAsked: Boolean
        get() = prefs.getBoolean("backgroundAsked", false)
        set(value) = prefs.edit().putBoolean("backgroundAsked", value).apply()

    var telegramAsked: Boolean
        get() = prefs.getBoolean("telegramAsked", false)
        set(value) = prefs.edit().putBoolean("telegramAsked", value).apply()

    /** Last good public startup config from the panel, so the popup works offline too. */
    var remoteConfigCache: String
        get() = prefs.getString("remoteConfigCache", "") ?: ""
        set(value) = prefs.edit().putString("remoteConfigCache", value).apply()

    /** A remote config was fetched at least once; the bundled first-open invite then stays away. */
    var remoteConfigSeen: Boolean
        get() = prefs.getBoolean("remoteConfigSeen", false)
        set(value) = prefs.edit().putBoolean("remoteConfigSeen", value).apply()

    /** Which announcement (id@version) was last dismissed/shown, and on which local day. */
    var popupSeenKey: String
        get() = prefs.getString("popupSeenKey", "") ?: ""
        set(value) = prefs.edit().putString("popupSeenKey", value).apply()

    var popupLastShownDay: String
        get() = prefs.getString("popupLastShownDay", "") ?: ""
        set(value) = prefs.edit().putString("popupLastShownDay", value).apply()

    /** When GitHub last answered about updates, in milliseconds. */
    var lastUpdateCheck: Long
        get() = prefs.getLong("lastUpdateCheck", 0)
        set(value) = prefs.edit().putLong("lastUpdateCheck", value).apply()

    /** The version the user chose to leave for later, and when. */
    var postponedUpdate: String?
        get() = prefs.getString("postponedUpdate", null)
        set(value) = prefs.edit().putString("postponedUpdate", value).apply()

    var postponedAt: Long
        get() = prefs.getLong("postponedAt", 0)
        set(value) = prefs.edit().putLong("postponedAt", value).apply()

    /** Every connection in the log, to find out why something doesn't load. */
    /**
     * Anti-DPI auto-rollback: set for this connection only when fragmentation is the
     * prime suspect for a connection that never carried traffic. Cleared when the
     * user connects by hand or changes the anti-DPI setting.
     */
    var antiDpiSessionOff: Boolean
        get() = prefs.getBoolean("antiDpiSessionOff", false)
        set(value) = prefs.edit().putBoolean("antiDpiSessionOff", value).apply()

    var detailedLog: Boolean
        get() = prefs.getBoolean("detailedLog", false)
        set(value) = prefs.edit().putBoolean("detailedLog", value).apply()

    /**
     * Set while a connection that has proven itself is up, and taken away when it ends in any way
     * Bridge takes part in (see KeepUp). Still there in a new process: Android ended Bridge.
     * Written at once, since the process may not last.
     */
    var upMark: String?
        get() = prefs.getString("upMark", null)
        set(value) {
            if (value != upMark) prefs.edit().putString("upMark", value).commit()
        }

    /** Android ended Bridge while it was connected, and the user hasn't been told yet. */
    var cutByPhone: Boolean
        get() = prefs.getBoolean("cutByPhone", false)
        set(value) = prefs.edit().putBoolean("cutByPhone", value).apply()

    /** For the emulator test only: Bridge's own traffic normally skips the VPN, so it can reach servers directly. */
    var includeSelf: Boolean
        get() = prefs.getBoolean("includeSelf", false)
        set(value) = prefs.edit().putBoolean("includeSelf", value).apply()

    /** Panel account (build-time VAHID_PANEL_BASE). The token is Keystore-encrypted. */
    var accountUsername: String
        get() = prefs.getString("accountUsername", "") ?: ""
        set(value) = prefs.edit().putString("accountUsername", value).apply()

    var accountToken: String
        get() = prefs.getString("accountToken", "") ?: ""
        set(value) = prefs.edit().putString("accountToken", value).apply()

    var accountChannel: String
        get() = prefs.getString("accountChannel", "") ?: ""
        set(value) = prefs.edit().putString("accountChannel", value).apply()

    var announcementTitle: String
        get() = prefs.getString("announcementTitle", "") ?: ""
        set(value) = prefs.edit().putString("announcementTitle", value).apply()

    var announcementBody: String
        get() = prefs.getString("announcementBody", "") ?: ""
        set(value) = prefs.edit().putString("announcementBody", value).apply()

    var announcementUpdated: String
        get() = prefs.getString("announcementUpdated", "") ?: ""
        set(value) = prefs.edit().putString("announcementUpdated", value).apply()

    var accountHasSubscription: Boolean
        get() = prefs.getBoolean("accountHasSubscription", false)
        set(value) = prefs.edit().putBoolean("accountHasSubscription", value).apply()

    var accountLastSync: Long
        get() = prefs.getLong("accountLastSync", 0)
        set(value) = prefs.edit().putLong("accountLastSync", value).apply()

    @Synchronized
    fun addLinks(links: List<String>, subscription: String? = null): Int {
        val known = servers.map { it.link }.toSet()
        val added = links.map { it.trim() }.filter { it !in known }.distinct().map { Server.fromLink(it, subscription) }
        servers = servers + added
        return added.size
    }

    @Synchronized
    fun replaceSubscription(subscription: Subscription, links: List<String>, names: (Int, String) -> String? = { _, _ -> null }) {
        servers = Servers.replace(servers, subscription.id, links, names)
        subscriptions = subscriptions.filter { it.id != subscription.id } + subscription
    }

    @Synchronized
    fun addServer(server: Server) {
        servers = servers + server
    }

    @Synchronized
    fun updateSubscriptionSettings(id: String, autoUpdate: Boolean, updateIntervalHours: Int) {
        subscriptions = subscriptions.map {
            if (it.id == id) it.copy(autoUpdate = autoUpdate, updateIntervalHours = updateIntervalHours.coerceIn(1, 168)) else it
        }
    }

    @Synchronized
    fun removeSubscription(id: String) {
        servers = servers.filter { it.subscription != id }
        subscriptions = subscriptions.filter { it.id != id }
        if (!Ways.isWay(selected) && servers.none { it.id == selected }) selected = AUTO
        if (servers.none { it.id == chainDefault }) chainDefault = ""
    }

    @Synchronized
    fun removeServer(id: String) {
        servers = servers.filter { it.id != id }
        if (selected == id) selected = AUTO
        if (chainDefault == id) chainDefault = ""
    }

    @Synchronized
    fun update(id: String, change: (Server) -> Server) {
        servers = servers.map { if (it.id == id) change(it) else it }
    }

    @Synchronized
    fun setDelays(delays: Map<String, Int>) {
        servers = servers.map { s -> delays[s.id]?.let { s.copy(delay = it) } ?: s }
    }

    /** Subscriptions saved before 0.4.2 still list their traffic-and-days configs as servers. */
    private fun dropInfoConfigs() {
        val all = servers
        val info = all.filter { it.subscription != null && SubInfo.isInfo(it.name) }
        if (info.isEmpty()) return
        val bySub = info.groupBy { it.subscription }
        // A subscription that is nothing but such names keeps them: they may be real servers.
        val drop = bySub.filter { (sub, list) -> all.count { it.subscription == sub } > list.size }.values.flatten().map { it.id }.toSet()
        if (drop.isEmpty()) return
        servers = all.filter { it.id !in drop }
        subscriptions = subscriptions.map { s ->
            val names = SubInfo.usage(info.filter { it.subscription == s.id && it.id in drop }.map { it.name })
            if (names == null) s else s.copy(usage = Usage.merge(s.usage, names))
        }
        if (selected in drop) selected = AUTO
    }

    private fun readArray(key: String): List<JSONObject> {
        val text = prefs.getString(key, null) ?: return emptyList()
        val array = runCatching { JSONArray(text) }.getOrNull() ?: return emptyList()
        return (0 until array.length()).mapNotNull { array.optJSONObject(it) }
    }

    /** Saved WARP configs are gone: whoever had one picked is on Free WARP. */
    private fun dropWarpConfigs() {
        if (selected.startsWith("${Warp.ID}:")) selected = Warp.ID
        prefs.edit().remove("warpConfigs").apply()
    }

    /** 0.1.0 kept one link. */
    /**
     * 0.4.5 and older had a connection method and a separate Psiphon country. Psiphon with a
     * country becomes that country, Psiphon with none "Any country", and the rest Fastest, since
     * the foreign-exit method is gone.
     */
    private fun moveWarpChoice() {
        if (!prefs.contains("warpChoice") && !prefs.contains("psiphonRegion")) return
        if (!prefs.contains("warpLocation")) {
            val location = if (prefs.getString("warpChoice", null) == "Psiphon") prefs.getString("psiphonRegion", null) ?: Warp.ANY else Warp.FASTEST
            prefs.edit().putString("warpLocation", Warp.location(location)).apply()
        }
        prefs.edit().remove("warpChoice").remove("psiphonRegion").apply()
    }

    /** The bundled default AETHER configs (see DefaultAether), seeded/migrated once. */
    private fun seedDefaultAether() {
        // V6: exactly three defaults. The flag is set on the first V6 run whether
        // anything was added/removed or not, so deleting a default never brings it back.
        if (prefs.getBoolean(DefaultAether.SEEDED_V6_KEY, false)) return
        val prior = when {
            prefs.getBoolean(DefaultAether.SEEDED_V5_KEY, false) ||
                prefs.getBoolean(DefaultAether.SEEDED_V4_KEY, false) -> 5
            prefs.getBoolean(DefaultAether.SEEDED_V3_KEY, false) ||
                prefs.getBoolean(DefaultAether.SEEDED_V2_KEY, false) -> 3
            prefs.getBoolean(DefaultAether.SEEDED_KEY, false) -> 1
            else -> 0
        }
        val before = servers
        val migrated = DefaultAether.migrateV6(before, prior)
        if (migrated != before) {
            servers = migrated
            if (selected in before.map { it.id } && migrated.none { it.id == selected }) selected = AUTO
        }
        prefs.edit()
            .putBoolean(DefaultAether.SEEDED_V6_KEY, true)
            .putBoolean(DefaultAether.SEEDED_V5_KEY, true)
            .putBoolean(DefaultAether.SEEDED_V4_KEY, true)
            .putBoolean(DefaultAether.SEEDED_V3_KEY, true)
            .putBoolean(DefaultAether.SEEDED_V2_KEY, true)
            .putBoolean(DefaultAether.SEEDED_KEY, true)
            .apply()
    }

    private fun migrate() {
        seedDefaultAether()
        dropInfoConfigs()
        dropWarpConfigs()
        moveWarpChoice()
        val old = prefs.getString("link", null) ?: return
        if (old.isNotBlank() && !prefs.contains("servers")) {
            val server = Server.fromLink(old)
            prefs.edit().putString("servers", JSONArray(listOf(server.toJson())).toString()).putString("selected", server.id).apply()
        }
        prefs.edit().remove("link").apply()
    }
}

/** Server list rules that don't need Android, so unit tests can check them. */
object Servers {
    /** The subscription's new links, keeping the id (and so the selection) of links it already had. */
    fun replace(servers: List<Server>, subscription: String, links: List<String>, names: (Int, String) -> String? = { _, _ -> null }): List<Server> {
        val old = servers.filter { it.subscription == subscription }.associateBy { it.link }
        val fresh = links.map { it.trim() }.distinct().mapIndexed { i, link ->
            val name = names(i, link)
            old[link]?.let { if (name != null) it.copy(name = name) else it } ?: Server.fromLink(link, subscription, name)
        }
        val firstAt = servers.indexOfFirst { it.subscription == subscription }.takeIf { it >= 0 } ?: servers.size
        val others = servers.filter { it.subscription != subscription }
        val before = others.take(servers.take(firstAt).count { it.subscription != subscription })
        return before + fresh + others.drop(before.size)
    }

    /**
     * The servers Auto picks from: the user's own, or the public ones when there are none. The best
     * measured first, so the group stays small enough to test often.
     */
    fun autoGroup(servers: List<Server>, publicSubscriptions: Set<String>, max: Int): List<Server> {
        val own = servers.filter { it.subscription !in publicSubscriptions }
        val pool = own.ifEmpty { servers }
        return pool.sortedBy { s -> s.delay?.takeIf { it > 0 } ?: Int.MAX_VALUE }.take(max)
    }
}

/**
 * The bundled default AETHER configs: public endpoints (no account, subscription or
 * credential), added once as ordinary editable/deletable servers. Pure logic, so unit
 * tests can check seeding/migration without Android.
 *
 * Migration (V6): exactly these three defaults. Untouched copies of previous
 * defaults (All/Hamrah, the two Irancell profiles, older King forms) are
 * replaced by / removed in favour of this set with no duplicates. A copy the
 * user genuinely edited (same name, different endpoint/settings) is their own
 * config and is preserved untouched, as are manual and subscription configs.
 * A default the user already deleted stays deleted. Once seeded, deleting
 * any of them is final: the flag stays set and they never reappear.
 */
object DefaultAether {
    data class Default(val name: String, val link: String)

    // Exact public profiles supplied by Vahid 2026-12-21 (latest set), except the
    // mobile profile's identity value, which is a credential-shaped value and is
    // NOT published. It is injected only at build time via VAHID_MOBILE_IDENTITY
    // (see app/build.gradle.kts); the open-source default is empty, the identity
    // parameter is then omitted, and AetherRunner falls back to the profile name
    // for its local identity folder, so the profile still seeds and connects with
    // a locally-created identity. Never log or commit a real value.
    val MOBILE_IDENTITY: String get() = BuildConfig.MOBILE_IDENTITY

    val DEFAULTS = listOf(
        Default(
            "Aether (wifi)",
            "aether://162.159.198.2:443?protocol=masque&scan=ironclad&ip=both&transport=h3&opener=stun#Aether%20(wifi)",
        ),
        Default(
            "Ather/Mobile",
            "aether://[2606:4700:103::1]:443?protocol=masque&transport=h3&masqueSni=www.chess.com&scan=balanced&obfuscation=automatic&exitNode=freedom&exitDialMode=default&psiphon=off&tor=off&ipVersion=both&mtu=1280&quickReconnect=1" +
                (if (MOBILE_IDENTITY.isEmpty()) "" else "&identity=" + MOBILE_IDENTITY) +
                "#Ather%2FMobile",
        ),
        Default(
            "Masque -> Psiphon king",
            "aether://162.159.199.2:4443?protocol=masque&scan=balanced&ip=v4&transport=h3&masqueSni=www.chess.com&obfuscation=automatic&fingerprint=go&dialMode=oob.0#Masque%20-%3E%20Psiphon%20king",
        ),
    )

    /** Previous default set, recognised only to replace untouched copies. */
    val OLD_DEFAULTS = listOf(
        Default("Masque -» Psiphon king", "aether://162.159.199.2:4443?protocol=masque&scan=balanced&ip=v4&transport=h3&fingerprint=go&dialMode=oob.0#Masque%20-%C2%BB%20Psiphon%20king"),
        Default("Aether (wifi)", DEFAULTS[0].link),
        Default("All/Hamrah", "aether://[2606:4700:103::1]:443?protocol=masque&scan=balanced&ip=both&transport=h3&sni=www.chess.com#All%2FHamrah"),
    )

    /** Previous defaults removed by V6, recognised only to delete untouched copies. */
    val REMOVED_DEFAULTS = listOf(
        OLD_DEFAULTS[2],
        Default(
            "Aether (irancell)",
            "aether://[2606:4700:103::a29f:c459]:443?protocol=masque&scan=ironclad&ip=v6&transport=h2&sni=www.chess.com#Aether%20(irancell)",
        ),
        Default(
            "Aether (irancell 2)",
            "aether://[2606:4700:d0::a29f:c301]:878?protocol=wg&scan=ironclad&ip=both#Aether%20(irancell%202)",
        ),
    )

    /** Older King forms, recognised only to update an untouched copy in place. */
    val OLD_KING_DEFAULTS = listOf(
        OLD_DEFAULTS[0],
        Default("Masque -> Psiphon king", "aether://162.159.199.2:4443?protocol=masque&scan=balanced&ip=v4&transport=h3&fingerprint=go&opener=stun&dialMode=oob.0#Masque%20-%3E%20Psiphon%20king"),
        Default("Masque -> Psiphon king", "aether://162.159.199.2:4443?protocol=masque&scan=balanced&ip=v4&transport=h3&masqueSni=www.chess.com&obfuscation=automatic&fingerprint=go&opener=stun&dialMode=oob.0#Masque%20-%3E%20Psiphon%20king"),
    )

    /** The old All/Hamrah link, kept for the code/tests that used it. */
    val LINK: String get() = OLD_DEFAULTS[2].link
    const val NAME = "Ather/Mobile"

    /** The old one-default seeding flag; read only so upgrades are recognised. */
    const val SEEDED_KEY = "seededDefaultAetherAllHamrah"

    /** The three-default seeding flag. Set on the first run that seeds/migrates. */
    const val SEEDED_V2_KEY = "seededDefaultAetherV2"
    const val SEEDED_V3_KEY = "seededDefaultAetherV3"
    const val SEEDED_V4_KEY = "seededDefaultAetherV4"
    const val SEEDED_V5_KEY = "seededDefaultAetherV5"
    const val SEEDED_V6_KEY = "seededDefaultAetherV6"

    /**
     * The server list after seeding/migrating: unchanged once seeded; otherwise every
     * default that is not already present (in either link form, whatever its name or
     * identity) is appended after the user's own configs, which are never touched.
     */
    fun seed(servers: List<Server>, alreadySeeded: Boolean): List<Server> {
        if (alreadySeeded) return servers
        var result = servers
        for (default in DEFAULTS) {
            if (result.none { equivalent(it.link, default) }) {
                result = result + Server.fromLink(default.link)
            }
        }
        return result
    }

    /**
     * V6: exactly the three supplied defaults, no other default profile.
     * [priorVersion] is the default set the install already had: 0 = fresh (or
     * pre-default), 1 = single All/Hamrah, 3 = old three, 5 = five-profile set.
     * Fresh installs get all three. On upgrade, untouched old defaults are
     * replaced in place (same id) or removed (Irancell pair, stray All/Hamrah);
     * a final default is only added if that install never had it, so a deleted
     * default never returns. A same-name config edited away from every known
     * default is the user's own data: preserved, and no duplicate is added
     * beside it. Manual and subscription configs are never deleted.
     */
    fun migrateV6(servers: List<Server>, priorVersion: Int): List<Server> {
        if (priorVersion == 0) return seed(servers, alreadySeeded = false)
        var result = servers
        fun hasEquivalent(default: Default) = result.any { equivalent(it.link, default) }
        fun editedSameName(default: Default) = result.any {
            it.subscription == null && it.name.equals(default.name, ignoreCase = true) &&
                PattngProfiles.typeOf(it.link) == "aether" &&
                DEFAULTS.none { d -> equivalent(it.link, d) } &&
                OLD_DEFAULTS.none { d -> equivalent(it.link, d) } &&
                REMOVED_DEFAULTS.none { d -> equivalent(it.link, d) } &&
                OLD_KING_DEFAULTS.none { d -> equivalent(it.link, d) }
        }
        // Replace untouched predecessors in place (same id/selection).
        val replacements = buildList {
            if (priorVersion <= 3) add(OLD_DEFAULTS[2] to DEFAULTS[1]) // All/Hamrah -> Ather/Mobile
            OLD_KING_DEFAULTS.forEach { add(it to DEFAULTS[2]) }
        }
        for ((old, new) in replacements) {
            val idx = result.indexOfFirst { it.subscription == null && equivalent(it.link, old) }
            if (idx >= 0 && !hasEquivalent(new) && !editedSameName(new)) {
                result = result.toMutableList().also { it[idx] = it[idx].copy(name = new.name, link = new.link) }
            }
        }
        // Remove untouched removed defaults and duplicate copies of a final
        // default (keep the first non-subscription copy, normalised exact).
        val keptFinal = mutableSetOf<Int>()
        result = result.filter { server ->
            if (server.subscription != null) return@filter true
            val finalIdx = DEFAULTS.indexOfFirst { equivalent(server.link, it) }
            if (finalIdx >= 0) {
                if (finalIdx in keptFinal) return@filter false
                keptFinal += finalIdx
                return@filter true
            }
            REMOVED_DEFAULTS.none { equivalent(server.link, it) } &&
                OLD_KING_DEFAULTS.none { equivalent(server.link, it) }
        }.map { server ->
            if (server.subscription != null) server
            else DEFAULTS.firstOrNull { equivalent(server.link, it) }
                ?.let { server.copy(name = it.name, link = it.link) } ?: server
        }
        // Add only defaults this install never had (single-default era gains
        // wifi + King; its All/Hamrah was mapped above, or stays deleted).
        if (priorVersion == 1) {
            for (default in listOf(DEFAULTS[0], DEFAULTS[2])) {
                if (!hasEquivalent(default) && !editedSameName(default)) {
                    result = result + Server.fromLink(default.link)
                }
            }
        }
        return result
    }

    /** Same endpoint and settings as [default] (the mobile one by default), any name/identity. */
    fun equivalent(link: String, default: Default = DEFAULTS[1]): Boolean {
        if (PattngProfiles.typeOf(link) != "aether") return false
        val f = runCatching { PattngProfiles.decode(link).second }.getOrNull() ?: return false
        val d = runCatching { PattngProfiles.decode(default.link).second }.getOrNull() ?: return false
        fun norm(value: String?) = value.orEmpty().trim().lowercase().removeSurrounding("[", "]")
        fun protocol(fields: Map<String, String>): String {
            val (proto, _) = AetherProfile.canonicalProtocol(fields["protocol"], fields["transport"])
            return proto
        }
        fun transport(fields: Map<String, String>): String {
            val (_, t) = AetherProfile.canonicalProtocol(fields["protocol"], fields["transport"])
            return t.ifEmpty { "h3" }
        }
        fun ip(fields: Map<String, String>) =
            AetherProfile.canonicalIp(fields["ipVersion"]?.takeIf { it.isNotEmpty() } ?: fields["ip"])
        fun scan(fields: Map<String, String>) =
            norm(fields["scan"]?.takeIf { it.isNotEmpty() } ?: fields["scanMode"]).ifEmpty { "balanced" }
        fun sni(fields: Map<String, String>) =
            AetherProfile.normalizeSni(fields["sni"]?.takeIf { it.isNotEmpty() } ?: fields["masqueSni"])
        return norm(f["address"]) == norm(d["address"]) &&
            (f["port"]?.toIntOrNull() ?: 443) == (d["port"]?.toIntOrNull() ?: 443) &&
            protocol(f) == protocol(d) && transport(f) == transport(d) && ip(f) == ip(d) &&
            scan(f) == scan(d) && sni(f) == sni(d) &&
            norm(f["fingerprint"]).ifEmpty { "chrome" } == norm(d["fingerprint"]).ifEmpty { "chrome" } &&
            AetherProfile.canonicalOpener(f["opener"]) == AetherProfile.canonicalOpener(d["opener"]) &&
            norm(f["dialMode"]) == norm(d["dialMode"]) &&
            norm(f["obfuscation"]) == norm(d["obfuscation"]) &&
            norm(f["exitNode"]) == norm(d["exitNode"]) &&
            norm(f["exitDialMode"]) == norm(d["exitDialMode"]) &&
            norm(f["psiphon"]).ifEmpty { "off" } == norm(d["psiphon"]).ifEmpty { "off" } &&
            norm(f["tor"]).ifEmpty { "off" } == norm(d["tor"]).ifEmpty { "off" } &&
            norm(f["mtu"]) == norm(d["mtu"]) &&
            norm(f["quickReconnect"]) == norm(d["quickReconnect"])
    }
}
