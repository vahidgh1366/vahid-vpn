package io.github.m4hdisa.bridge

import org.json.JSONArray
import org.json.JSONObject

/**
 * PattNG-style local backup: configs, subscriptions and settings as one JSON text.
 * Account password/token and Firefox credentials are deliberately never included.
 * The text still contains config links and subscription URLs, so it is sensitive.
 */
object Backup {
    private const val FORMAT = "vahid-vpn-backup"
    private const val VERSION = 1

    fun export(store: Store): String {
        val settings = JSONObject()
            .put("selected", store.selected)
            .put("chainDefault", store.chainDefault)
            .put("perApp", store.perApp)
            .put("apps", JSONArray(store.apps.toList()))
            .put("bypassIran", store.bypassIran)
            .put("fakeIp", store.fakeIp)
            .put("directDomains", JSONArray(store.directDomains))
            .put("proxyDomains", JSONArray(store.proxyDomains))
            .put("remoteDns", store.remoteDns)
            .put("foxChain", store.foxChain)
            .put("detailedLog", store.detailedLog)
            .put("core", coreToJson(store.core))
        return JSONObject()
            .put("format", FORMAT)
            .put("version", VERSION)
            .put("servers", JSONArray(store.servers.map { it.toJson() }))
            .put("subscriptions", JSONArray(store.subscriptions.map { it.toJson() }))
            .put("settings", settings)
            .toString(2)
    }

    /** Replaces configs/settings from [text]. Returns false without changing anything if invalid. */
    fun restore(store: Store, text: String): Boolean {
        val root = runCatching { JSONObject(text.trim()) }.getOrNull() ?: return false
        if (root.optString("format") != FORMAT || root.optInt("version") != VERSION) return false
        val serverArray = root.optJSONArray("servers") ?: return false
        val subscriptionArray = root.optJSONArray("subscriptions") ?: JSONArray()
        val settings = root.optJSONObject("settings") ?: JSONObject()
        val servers = (0 until serverArray.length()).mapNotNull { i ->
            serverArray.optJSONObject(i)?.let { runCatching { Server.fromJson(it) }.getOrNull() }
                ?.takeIf { it.id.isNotEmpty() && it.link.isNotEmpty() }
        }
        if (servers.size != serverArray.length()) return false
        val subscriptions = (0 until subscriptionArray.length()).mapNotNull { i ->
            subscriptionArray.optJSONObject(i)?.let { runCatching { Subscription.fromJson(it) }.getOrNull() }
                ?.takeIf { it.id.isNotEmpty() && it.url.isNotEmpty() }
        }
        if (subscriptions.size != subscriptionArray.length()) return false

        store.servers = servers
        store.subscriptions = subscriptions
        val ids = servers.map { it.id }.toSet()
        store.selected = settings.optString("selected").takeIf { it == AUTO || it in ids || Ways.isWay(it) } ?: AUTO
        store.chainDefault = settings.optString("chainDefault").takeIf { it in ids } ?: ""
        store.perApp = settings.optBoolean("perApp", false)
        store.apps = settings.optJSONArray("apps")?.let { array ->
            (0 until array.length()).mapNotNull { array.optString(it).takeIf { value -> value.isNotEmpty() } }.toSet()
        } ?: emptySet()
        store.bypassIran = settings.optBoolean("bypassIran", true)
        store.fakeIp = settings.optBoolean("fakeIp", false)
        store.directDomains = stringList(settings.optJSONArray("directDomains"))
        store.proxyDomains = stringList(settings.optJSONArray("proxyDomains"))
        store.remoteDns = settings.optString("remoteDns", "1.1.1.1")
        store.foxChain = settings.optBoolean("foxChain", false)
        store.detailedLog = settings.optBoolean("detailedLog", false)
        settings.optJSONObject("core")?.let { store.core = coreFromJson(it) }
        return true
    }

    private fun coreToJson(c: CoreSettings): JSONObject = JSONObject()
        .put("proxyOnly", c.proxyOnly).put("localProxyPort", c.localProxyPort).put("allowLan", c.allowLan)
        .put("localProxyUser", c.localProxyUser).put("localProxyPassword", c.localProxyPassword)
        .put("sniffing", c.sniffing).put("bypassLan", c.bypassLan).put("ipv6", c.ipv6)
        .put("allowInsecure", c.allowInsecure).put("fingerprint", c.fingerprint)
        .put("mux", c.mux).put("muxConcurrency", c.muxConcurrency).put("xudpConcurrency", c.xudpConcurrency)
        .put("fragment", c.fragment).put("fragmentPackets", c.fragmentPackets)
        .put("fragmentLength", c.fragmentLength).put("fragmentDelay", c.fragmentDelay)
        .put("finalMask", c.finalMask).put("antiDpiMode", c.antiDpiMode).put("mtu", c.mtu).put("logLevel", c.logLevel)
        .put("testUrl", c.testUrl).put("directDns", c.directDns).put("dnsStrategy", c.dnsStrategy)
        .put("customRules", JSONArray(c.customRules)).put("ruleSets", JSONArray(c.ruleSets))
        .put("webDavUrl", c.webDavUrl).put("webDavUser", c.webDavUser)
        // WebDAV password is a credential and is deliberately not exported.

    private fun coreFromJson(o: JSONObject): CoreSettings = CoreSettings(
        proxyOnly = o.optBoolean("proxyOnly"), localProxyPort = o.optInt("localProxyPort"),
        allowLan = o.optBoolean("allowLan"), localProxyUser = o.optString("localProxyUser"),
        localProxyPassword = o.optString("localProxyPassword"), sniffing = o.optBoolean("sniffing", true),
        bypassLan = o.optBoolean("bypassLan", true), ipv6 = o.optBoolean("ipv6"),
        allowInsecure = o.optBoolean("allowInsecure"), fingerprint = o.optString("fingerprint"),
        mux = o.optBoolean("mux"), muxConcurrency = o.optInt("muxConcurrency", 8),
        xudpConcurrency = o.optInt("xudpConcurrency", 16), fragment = o.optBoolean("fragment"),
        fragmentPackets = o.optString("fragmentPackets", "tlshello"),
        fragmentLength = o.optString("fragmentLength", "100-200"),
        fragmentDelay = o.optString("fragmentDelay", "10-20"), finalMask = o.optString("finalMask"),
        antiDpiMode = AntiDpi.canonical(o.optString("antiDpiMode", "off")),
        mtu = o.optInt("mtu", 1280).let { if (it == 9000) 1280 else it }, logLevel = o.optString("logLevel", "info"),
        testUrl = o.optString("testUrl", "https://www.gstatic.com/generate_204"),
        directDns = o.optString("directDns"), dnsStrategy = o.optString("dnsStrategy", "ipv4_only"),
        customRules = stringList(o.optJSONArray("customRules")), ruleSets = stringList(o.optJSONArray("ruleSets")),
        webDavUrl = o.optString("webDavUrl"), webDavUser = o.optString("webDavUser"),
    )

    private fun stringList(array: JSONArray?): List<String> {
        if (array == null) return emptyList()
        return (0 until array.length()).mapNotNull { array.optString(it).trim().takeIf { value -> value.isNotEmpty() } }
    }
}
