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
    val fragmentLength: String = "100-200",
    val fragmentDelay: String = "10-20",
    val finalMask: String = "",
    val mtu: Int = 9000,
    val logLevel: String = "info",
    val testUrl: String = "https://www.gstatic.com/generate_204",
    val directDns: String = "",
    val dnsStrategy: String = "ipv4_only",
    val customRules: List<String> = emptyList(),
    val ruleSets: List<String> = emptyList(),
    val webDavUrl: String = "",
    val webDavUser: String = "",
    val webDavPassword: String = "",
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
            fragmentLength = prefs.getString("core.fragmentLength", "100-200") ?: "100-200",
            fragmentDelay = prefs.getString("core.fragmentDelay", "10-20") ?: "10-20",
            finalMask = prefs.getString("core.finalMask", "") ?: "",
            mtu = prefs.getInt("core.mtu", 9000),
            logLevel = prefs.getString("core.logLevel", "info") ?: "info",
            testUrl = prefs.getString("core.testUrl", "https://www.gstatic.com/generate_204") ?: "https://www.gstatic.com/generate_204",
            directDns = prefs.getString("core.directDns", "") ?: "",
            dnsStrategy = prefs.getString("core.dnsStrategy", "ipv4_only") ?: "ipv4_only",
            customRules = (prefs.getString("core.customRules", "") ?: "").lines().map { it.trim() }.filter { it.isNotEmpty() },
            ruleSets = (prefs.getString("core.ruleSets", "") ?: "").lines().map { it.trim() }.filter { it.isNotEmpty() }.distinct(),
            webDavUrl = prefs.getString("core.webDavUrl", "") ?: "",
            webDavUser = prefs.getString("core.webDavUser", "") ?: "",
            webDavPassword = prefs.getString("core.webDavPassword", "") ?: "",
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

    /** Private edition: the panel account (panel.example.com). The token is Keystore-encrypted. */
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

    /**
     * The bundled default AETHER config (All/Hamrah) is added once, on fresh install and on
     * upgrade, as an ordinary editable/deletable server. The flag is set on that first run
     * whether it was added or an equivalent config already existed, so deleting it (or having
     * added it by hand) never brings a duplicate back.
     */
    private fun seedDefaultAether() {
        if (prefs.getBoolean(DefaultAether.SEEDED_KEY, false)) return
        val seeded = DefaultAether.seed(servers, alreadySeeded = false)
        if (seeded.size != servers.size) servers = seeded
        prefs.edit().putBoolean(DefaultAether.SEEDED_KEY, true).apply()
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
 * The one bundled default config: a public AETHER endpoint (no account, subscription or
 * credential). Pure logic, so unit tests can check seeding without Android.
 */
object DefaultAether {
    const val LINK = "aether://[2606:4700:103::1]:443?protocol=masque&scan=balanced&ip=both&transport=h3&sni=www.chess.com#All%2FHamrah"
    const val NAME = "All/Hamrah"
    const val SEEDED_KEY = "seededDefaultAetherAllHamrah"

    /** The server list after seeding: unchanged when already seeded or an equivalent config exists. */
    fun seed(servers: List<Server>, alreadySeeded: Boolean): List<Server> {
        if (alreadySeeded) return servers
        if (servers.any { equivalent(it.link) }) return servers
        return servers + Server.fromLink(LINK)
    }

    /**
     * Same AETHER endpoint and settings, in either the external authority form or our own
     * aether://profile form, whatever the name or identity. Editing the endpoint away from
     * these values makes it a different config.
     */
    fun equivalent(link: String): Boolean {
        if (PattngProfiles.typeOf(link) != "aether") return false
        val f = runCatching { PattngProfiles.decode(link).second }.getOrNull() ?: return false
        fun norm(value: String?) = value.orEmpty().trim().lowercase().removeSurrounding("[", "]")
        val protocol = when (norm(f["protocol"])) {
            "wireguard-over-masque" -> "wg-over-masque"
            "" -> "masque"
            else -> norm(f["protocol"])
        }
        val transport = when (norm(f["transport"])) {
            "http3", "" -> "h3"
            "http2" -> "h2"
            "fragment" -> "h2-fragment"
            else -> norm(f["transport"])
        }
        val ip = when (norm(f["ipVersion"].takeIf { !it.isNullOrEmpty() } ?: f["ip"])) {
            "both", "dual", "auto", "" -> "both"
            else -> norm(f["ipVersion"].takeIf { !it.isNullOrEmpty() } ?: f["ip"])
        }
        val scan = norm(f["scan"].takeIf { !it.isNullOrEmpty() } ?: f["scanMode"]).ifEmpty { "balanced" }
        val sni = norm(f["sni"].takeIf { !it.isNullOrEmpty() } ?: f["masqueSni"])
        return norm(f["address"]) == "2606:4700:103::1" &&
            (f["port"]?.toIntOrNull() ?: 443) == 443 &&
            protocol == "masque" && transport == "h3" && ip == "both" &&
            scan == "balanced" && sni == "www.chess.com"
    }
}
