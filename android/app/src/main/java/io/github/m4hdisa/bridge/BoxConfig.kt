package io.github.m4hdisa.bridge

import org.json.JSONArray
import org.json.JSONObject

/** A local port only Bridge may use: the password keeps other apps on the phone out. */
data class LocalAccess(val port: Int, val user: String, val secret: String)

/**
 * What a config is built from. `servers` are already parsed; `auto` are the ids Auto picks from.
 * Servers only Xray can run are reached on `xrayPorts` (by server id) with `xrayAuth`; one without
 * a port is left out. `directIps` are those servers' addresses, kept off the VPN when Bridge's
 * own traffic is in it (the emulator test), so Xray's connections don't loop back into sing-box.
 */
data class BoxInput(
    val servers: List<Pair<String, ParsedLink>>,
    val selected: String,
    val auto: List<String>,
    val bypassIran: Boolean,
    val rulesDir: String?,
    val logPath: String?,
    val clash: LocalAccess?,
    val proxy: LocalAccess?,
    val xrayPorts: Map<String, Int> = emptyMap(),
    val xrayAuth: LocalAccess? = null,
    val directIps: List<String> = emptyList(),
    /** The local SOCKS port of the free way in use (see Tunnels), when one is chosen instead of a server. */
    val wayPort: Int? = null,
    /** Ports for Free WARP to move to when its tunnel goes silent; nothing listens there until then (see WarpRunner.move). */
    val warpSpares: List<Int> = emptyList(),
    /** The way carries TCP only: browsers are told not to try QUIC (HTTP/3), so they needn't wait for it to fail. */
    val tcpOnly: Boolean = false,
    /**
     * Proxy chain: the local SOCKS port of Firefox VPN (Arman). Personal sing-box servers detour
     * through it, Xray servers dial through it (see Xray.config), and it is also a selector choice
     * by itself, so Arman alone stays reachable when a personal server is cut.
     */
    val chainPort: Int? = null,
    /** The personal config the chain uses by default (server id); in chain mode it, not Auto, is the selector default. */
    val chainDefault: String = "",
    /** Instant made-up answers for names (see build); off: real answers over DNS-over-HTTPS. */
    val fakeIp: Boolean = true,
    /** sing-box's cache file, which keeps the made-up answers across reconnects. */
    val cachePath: String? = null,
    /** "info", or "debug" for the detailed log. */
    val logLevel: String = "info",
    /** WireGuard endpoints by server/step id; their tags join the same selector namespace. */
    val endpoints: List<Pair<String, JSONObject>> = emptyList(),
    /** Cloned outbounds for proxy-chain steps/final members, detouring through the previous id. */
    val extraOutbounds: List<Pair<String, JSONObject>> = emptyList(),
    /** Ids shown in the selector; null means every server. Chain steps are present but not selectable. */
    val selectableIds: Set<String>? = null,
    /** Xray chain step/final id -> previous outbound id it must dial through. */
    val xrayChainPrevious: Map<String, String> = emptyMap(),
    /** Local sing-box SOCKS ports Xray dials through for xrayChainPrevious. */
    val chainDialerPorts: Map<String, Int> = emptyMap(),
    val chainDialerAuth: LocalAccess? = null,
    /** PattNG-style custom routing domain suffixes. */
    val directDomains: List<String> = emptyList(),
    val proxyDomains: List<String> = emptyList(),
    /** Remote DNS-over-HTTPS server IP. */
    val remoteDns: String = "1.1.1.1",
    /** Independent AETHER profiles by step/server id; ports are filled by the service. */
    val aetherProfiles: Map<String, AetherProfile> = emptyMap(),
    val aetherPorts: Map<String, Int> = emptyMap(),
    /** PattNG core settings. */
    val core: CoreSettings = CoreSettings(),
    /** Local proxy listen address override for allow-LAN. */
    val proxyListen: String = "127.0.0.1",
    /** Persian warnings for isolated invalid servers dropped from this connection. */
    val warnings: List<String> = emptyList(),
)

/** The config, and each server's outbound tag in it. */
data class BuiltConfig(val json: String, val tags: Map<String, String>)

/**
 * Builds the sing-box config. Android itself decides which apps enter the VPN (see
 * BridgeVpnService), so everything that reaches sing-box goes through the server, except
 * Iranian sites when bypassIran is on.
 *
 * DNS, with fakeIp (the default, as in Full VPN on Windows): every A/AAAA question gets an
 * instant made-up address from 198.18.0.0/15, and sing-box swaps it back for the name when the
 * app connects, so the server looks the site up itself. A new site then opens without waiting
 * for a lookup through the server first. Other questions, and every one without fakeIp, go over
 * DNS-over-HTTPS through the server, so Iran's fake answers (10.10.34.x) don't reach the apps.
 * Anything still sent to 10.10.34.x (an app that cached Iran's answer) is refused at once
 * instead of hanging.
 *
 * Every server is in the config behind one selector, so switching servers while connected
 * needs no reconnect, and each can be tested through the Clash API.
 */
object BoxConfig {
    const val TEST_URL = "https://www.gstatic.com/generate_204"
    const val WARP_TAG = "warp"
    const val FOX_TAG = "firefox"
    const val WAY_TAG = "way"
    /** Firefox VPN (Arman) as the first hop of a proxy chain, and as a choice by itself. */
    const val CHAIN_TAG = "vahid-chain"

    /** The outbound a free way has in the config. */
    fun tagOf(selected: String): String = when (Ways.kindOf(selected)) {
        WayKind.Warp -> WARP_TAG
        WayKind.Firefox -> FOX_TAG
        else -> WAY_TAG
    }

    /** Free WARP has several outbounds: its own and the ones it moves to. */
    fun isWarpTag(tag: String?) = tag != null && tag.startsWith(WARP_TAG)
    private fun isWayTag(tag: String) = isWarpTag(tag) || tag == FOX_TAG || tag == WAY_TAG
    fun warpSpareTag(i: Int) = "$WARP_TAG-${i + 2}"
    const val FAKE_RANGE = "198.18.0.0/15"

    /** Where Iran's DNS points blocked sites. */
    const val IRAN_FAKE_RANGE = "10.10.34.0/24"

    fun build(input: BoxInput): BuiltConfig {
        val tags = LinkedHashMap<String, String>()
        val outbounds = JSONArray()
        val endpoints = JSONArray()
        var tagIndex = 0
        fun nextTag(id: String): String {
            val tag = "s${tagIndex++}"
            tags[id] = tag
            return tag
        }
        input.servers.forEach { (id, parsed) ->
            val outbound = if (parsed.aether != null) {
                val port = input.aetherPorts[id] ?: return@forEach
                JSONObject().put("type", "socks").put("server", "127.0.0.1").put("server_port", port).put("version", "5")
            } else if (parsed.usesXray) {
                val port = input.xrayPorts[id] ?: return@forEach
                JSONObject().put("type", "socks").put("server", "127.0.0.1").put("server_port", port).put("version", "5").also { o ->
                    input.xrayAuth?.let { o.put("username", it.user).put("password", it.secret) }
                }
            } else {
                // Proxy chain: sing-box dials the personal server through Arman. Xray servers are
                // chained inside Xray itself; detouring their local SOCKS port would loop wrongly.
                JSONObject(parsed.outbound.toString()).also { o ->
                    if (input.chainPort != null) o.put("detour", CHAIN_TAG)
                }
            }
            outbounds.put(outbound.put("tag", nextTag(id)))
        }
        // Extra chain outbounds/endpoints detour by id; translate to tags in dependency order,
        // so a step can detour through the previous step whatever type it is.
        val pending = (input.extraOutbounds.map { Triple(it.first, it.second, false) } +
            input.endpoints.map { Triple(it.first, it.second, true) }).toMutableList()
        while (pending.isNotEmpty()) {
            val ready = pending.filter { (_, raw, _) ->
                val detourId = raw.optString("detour")
                val members = raw.optJSONArray("outbounds")
                val membersReady = members == null || (0 until members.length()).all { members.optString(it) in tags }
                (detourId.isEmpty() || detourId in tags) && membersReady
            }
            if (ready.isEmpty()) break
            ready.forEach { item ->
                pending.remove(item)
                val (id, raw, isEndpoint) = item
                val node = JSONObject(raw.toString())
                val detourId = node.optString("detour")
                when {
                    detourId.isNotEmpty() -> node.put("detour", tags.getValue(detourId))
                    isEndpoint && input.chainPort != null -> node.put("detour", CHAIN_TAG)
                }
                node.optJSONArray("outbounds")?.let { members ->
                    val translated = JSONArray()
                    for (i in 0 until members.length()) translated.put(tags.getValue(members.optString(i)))
                    node.put("outbounds", translated)
                }
                if (isEndpoint) endpoints.put(node.put("tag", nextTag(id))) else outbounds.put(node.put("tag", nextTag(id)))
            }
        }
        // The free ways are never in Auto: one is only in the config when it was chosen.
        val selectableTags = tags.filterKeys { input.selectableIds == null || it in input.selectableIds }.values.toList()
        val autoCandidates = selectableTags
        fun local(tag: String, port: Int) = outbounds.put(JSONObject().put("type", "socks").put("tag", tag).put("server", "127.0.0.1").put("server_port", port).put("version", "5"))
        input.wayPort?.let { port ->
            val tag = tagOf(input.selected)
            tags[input.selected] = tag
            local(tag, port)
            if (tag == WARP_TAG) input.warpSpares.forEachIndexed { i, p -> local(warpSpareTag(i), p) }
        }
        // The chain's first hop. It is NOT a selector choice: in chain mode traffic must leave
        // through the personal config, never silently through Arman/WARP alone (that showed a
        // WARP exit address instead of the user's server). Arman alone is its own tile/mode.
        input.chainPort?.let { port -> local(CHAIN_TAG, port) }
        require(tags.isNotEmpty()) { "no servers" }
        val autoTags = input.auto.mapNotNull { id -> tags[id]?.takeIf { !isWayTag(it) } }.ifEmpty { autoCandidates }
        // In chain mode there is no Auto: the chosen chain config is the default, so the exit
        // address is that config's server and nothing else can be picked behind the user's back.
        val useAuto = autoCandidates.size > 1 && input.chainPort == null
        val choices = JSONArray()
        if (useAuto) {
            outbounds.put(
                JSONObject()
                    .put("type", "urltest")
                    .put("tag", AUTO)
                    .put("outbounds", JSONArray(autoTags))
                    .put("url", input.core.testUrl.ifEmpty { TEST_URL })
                    .put("interval", "5m")
                    .put("tolerance", 150)
                    .put("idle_timeout", "30m"),
            )
            choices.put(AUTO)
        }
        selectableTags.forEach { choices.put(it) }
        // A chosen free way is selectable too, even though it is not a personal server id.
        tags[input.selected]?.takeIf { isWayTag(it) && it !in selectableTags }?.let { choices.put(it) }
        if (tags.containsValue(WARP_TAG)) input.warpSpares.indices.forEach { choices.put(warpSpareTag(it)) }
        // A specifically selected server must never silently fall back to another
        // server (that hid the Xray failure behind a Shadowsocks/Germany exit).
        if (input.selected != AUTO && !Ways.isWay(input.selected) && input.selected !in tags) {
            throw IllegalStateException("سرور انتخاب‌شده قابل استفاده نیست و اتصال به سرور دیگری منتقل نشد؛ کانفیگ آن را بررسی کنید")
        }
        if (input.chainPort != null && input.chainDefault.isNotEmpty() && input.chainDefault !in tags) {
            throw IllegalStateException("سرور پیش‌فرض زنجیره قابل استفاده نیست و اتصال به سرور دیگری منتقل نشد؛ کانفیگ آن را بررسی کنید")
        }
        val default = if (input.chainPort != null) {
            tags[input.chainDefault] ?: tags[input.selected] ?: autoCandidates.firstOrNull() ?: tags.values.first()
        } else {
            tags[input.selected] ?: if (useAuto) AUTO else autoCandidates.firstOrNull() ?: tags.values.first()
        }
        outbounds.put(JSONObject().put("type", "selector").put("tag", "proxy").put("outbounds", choices).put("default", default).put("interrupt_exist_connections", true))
        outbounds.put(JSONObject().put("type", "direct").put("tag", "direct"))

        val iranRules = input.bypassIran && input.rulesDir != null
        val dnsRules = JSONArray()
        val routeRules = JSONArray()
        if (input.core.sniffing) routeRules.put(JSONObject().put("action", "sniff"))
        routeRules.put(JSONObject().put("protocol", "dns").put("action", "hijack-dns"))
        if (input.proxy != null) routeRules.put(JSONObject().put("inbound", JSONArray().put("bridge-in")).put("outbound", "proxy"))
        // Xray proxy-chain steps dial their member through the previous member.
        input.xrayChainPrevious.entries.forEachIndexed { i, (id, previousId) ->
            if (input.chainDialerPorts[id] != null && tags[previousId] != null) {
                routeRules.put(JSONObject().put("inbound", JSONArray().put("chain-dialer-$i")).put("outbound", tags[previousId]))
            }
        }
        fun domainSuffixes(domains: List<String>): JSONArray? = domains
            .map { it.trim().lowercase().removePrefix(".") }
            .filter { it.matches(Regex("[a-z0-9.-]+\\.[a-z]{2,}")) }
            .distinct()
            .takeIf { it.isNotEmpty() }
            ?.let { JSONArray(it) }
        val directSuffixes = domainSuffixes(input.directDomains)
        val proxySuffixes = domainSuffixes(input.proxyDomains)
        if (directSuffixes != null) {
            dnsRules.put(JSONObject().put("domain_suffix", directSuffixes).put("server", "local"))
            routeRules.put(JSONObject().put("domain_suffix", JSONArray(directSuffixes.toString())).put("outbound", "direct"))
        }
        if (proxySuffixes != null) {
            routeRules.put(JSONObject().put("domain_suffix", proxySuffixes).put("outbound", "proxy"))
        }
        input.core.customRules.forEach { line -> customRule(line)?.let { routeRules.put(it) } }
        if (input.directIps.isNotEmpty()) routeRules.put(JSONObject().put("ip_cidr", JSONArray(input.directIps.map { if (':' in it) "$it/128" else "$it/32" })).put("outbound", "direct"))
        routeRules.put(JSONObject().put("ip_cidr", JSONArray().put(IRAN_FAKE_RANGE)).put("action", "reject"))
        // IPv6 comes into the VPN (so it doesn't leak), but most servers and WARP only carry IPv4:
        // refused at once, apps such as Telegram fall back to IPv4 instead of waiting.
        if (!input.core.ipv6) routeRules.put(JSONObject().put("ip_version", 6).put("action", "reject"))
        // Without FakeIP, made-up addresses apps kept from an earlier connection lead nowhere:
        // refused at once, so the app asks for the real address instead of waiting.
        if (!input.fakeIp) routeRules.put(JSONObject().put("ip_cidr", JSONArray().put(FAKE_RANGE)).put("action", "reject"))
        if (input.core.bypassLan) routeRules.put(JSONObject().put("ip_is_private", true).put("outbound", "direct"))
        if (input.tcpOnly) {
            // Sites announce HTTP/3 in this DNS answer; without it, and refused at once, browsers use TCP straight away.
            dnsRules.put(JSONObject().put("query_type", JSONArray().put("HTTPS")).put("action", "predefined").put("rcode", "NOERROR"))
        }
        if (input.bypassIran) {
            dnsRules.put(JSONObject().put("domain_suffix", JSONArray().put(".ir")).put("server", "local"))
            routeRules.put(JSONObject().put("domain_suffix", JSONArray().put(".ir")).put("outbound", "direct"))
            if (iranRules) {
                dnsRules.put(JSONObject().put("rule_set", JSONArray().put("geosite-ir")).put("server", "local"))
                routeRules.put(JSONObject().put("rule_set", JSONArray().put("geosite-ir").put("geoip-ir")).put("outbound", "direct"))
            }
        }

        if (input.tcpOnly) routeRules.put(JSONObject().put("inbound", JSONArray().put("tun-in")).put("network", "udp").put("port", 443).put("action", "reject").put("no_drop", true))

        // After the Iranian rules, so Iranian sites still get their real addresses from the phone's DNS.
        if (input.fakeIp) dnsRules.put(JSONObject().put("query_type", JSONArray().put("A").put("AAAA")).put("server", "fake"))

        val route = JSONObject()
            .put("rules", routeRules)
            .put("final", "proxy")
            .put("default_domain_resolver", "local")
            .put("auto_detect_interface", true)
        val ruleSets = JSONArray()
        if (iranRules) {
            ruleSets.put(JSONObject().put("type", "local").put("tag", "geoip-ir").put("format", "binary").put("path", "${input.rulesDir}/geoip-ir.srs"))
            ruleSets.put(JSONObject().put("type", "local").put("tag", "geosite-ir").put("format", "binary").put("path", "${input.rulesDir}/geosite-ir.srs"))
        }
        if (input.rulesDir != null) {
            input.core.ruleSets.forEach { name ->
                val safe = name.replace(Regex("[^A-Za-z0-9._-]"), "_")
                if (safe.isNotEmpty()) {
                    ruleSets.put(JSONObject().put("type", "local").put("tag", safe.removeSuffix(".srs"))
                        .put("format", "binary").put("path", "${input.rulesDir}/custom/$safe"))
                }
            }
        }
        if (ruleSets.length() > 0) route.put("rule_set", ruleSets)

        val inbounds = JSONArray()
        if (!input.core.proxyOnly) inbounds.put(
            JSONObject()
                .put("type", "tun")
                .put("tag", "tun-in")
                // IPv6 too, as on Windows: on networks with IPv6 (Hamrah-e Aval and others) the
                // phone's IPv6 traffic then comes into the VPN as well instead of having no way out.
                .put("address", JSONArray().put("172.19.0.1/30").put("fdfe:dcba:9876::1/126"))
                .put("mtu", input.core.mtu)
                .put("auto_route", true)
                // gVisor for TCP too. "mixed" hands TCP to Android's own network stack, whose replies
                // leave by the app's routes; Bridge is left out of the VPN (so Xray and Aether reach
                // their servers directly), so those replies missed the VPN and no TCP connection ever
                // opened: only UDP (QUIC) got through.
                .put("stack", "gvisor"),
        )
        input.proxy?.let { p ->
            inbounds.put(
                JSONObject()
                    .put("type", "mixed")
                    .put("tag", "bridge-in")
                    .put("listen", input.proxyListen)
                    .put("listen_port", p.port)
                    .also { inbound ->
                        if (p.user.isNotEmpty() || p.secret.isNotEmpty()) {
                            inbound.put("users", JSONArray().put(JSONObject().put("username", p.user).put("password", p.secret)))
                        }
                    },
            )
        }

        input.xrayChainPrevious.entries.forEachIndexed { i, (id, _) ->
            val port = input.chainDialerPorts[id] ?: return@forEachIndexed
            val inbound = JSONObject()
                .put("type", "socks")
                .put("tag", "chain-dialer-$i")
                .put("listen", "127.0.0.1")
                .put("listen_port", port)
            input.chainDialerAuth?.let { auth ->
                inbound.put("users", JSONArray().put(JSONObject().put("username", auth.user).put("password", auth.secret)))
            }
            inbounds.put(inbound)
        }

        val log = JSONObject().put("level", input.logLevel).put("timestamp", true)
        input.logPath?.let { log.put("output", it) }
        val config = JSONObject()
            .put("log", log)
            .put(
                "dns",
                JSONObject()
                    .put(
                        "servers",
                        JSONArray()
                            .put(JSONObject().put("type", "https").put("tag", "remote").put("server", input.remoteDns.trim().takeIf { it.matches(Regex("[0-9.]+")) } ?: "1.1.1.1").put("detour", "proxy"))
                            .put(directDnsServer(input))
                            .also {
                                if (input.fakeIp) {
                                    val fake = JSONObject().put("type", "fakeip").put("tag", "fake").put("inet4_range", FAKE_RANGE)
                                    if (input.core.ipv6) fake.put("inet6_range", "fc00::/18")
                                    it.put(fake)
                                }
                            },
                    )
                    .put("rules", dnsRules)
                    .put("final", "remote")
                    .put("strategy", input.core.dnsStrategy.ifEmpty { "ipv4_only" })
                    // An answer just past its TTL is used at once and refreshed behind the scenes.
                    .put("optimistic", JSONObject().put("enabled", true).put("timeout", "1h")),
            )
            .put("inbounds", inbounds)
            .put("outbounds", outbounds)
            .also { if (endpoints.length() > 0) it.put("endpoints", endpoints) }
            .put("route", route)
        val experimental = JSONObject()
        input.clash?.let { c -> experimental.put("clash_api", JSONObject().put("external_controller", "127.0.0.1:${c.port}").put("secret", c.secret)) }
        // store_fakeip keeps the made-up answers across reconnects, so apps that kept one still work.
        input.cachePath?.let { experimental.put("cache_file", JSONObject().put("enabled", true).put("path", it).put("store_fakeip", input.fakeIp)) }
        if (experimental.length() > 0) config.put("experimental", experimental)
        return BuiltConfig(config.toString(2), tags)
    }

    private fun directDnsServer(input: BoxInput): JSONObject {
        val direct = input.core.directDns.trim()
        return if (direct.matches(Regex("[0-9.]+")) || direct.contains(':')) {
            JSONObject().put("type", "udp").put("tag", "local").put("server", direct).put("detour", "direct")
        } else {
            JSONObject().put("type", "local").put("tag", "local")
        }
    }

    /**
     * One custom routing rule per line:
     * domain:example.com -> direct|proxy|block
     * ip:1.2.3.0/24 -> direct, port:443 -> proxy, network:udp -> block,
     * protocol:tls -> proxy, ruleset:my-file -> direct
     */
    fun customRule(line: String): JSONObject? {
        val parts = line.split("->").map { it.trim() }
        if (parts.size != 2) return null
        val action = parts[1].lowercase()
        if (action !in setOf("direct", "proxy", "block")) return null
        val match = parts[0]
        val rule = JSONObject()
        when {
            match.startsWith("domain:") -> rule.put("domain_suffix", JSONArray().put(match.removePrefix("domain:").trim().removePrefix(".")))
            match.startsWith("domain-full:") -> rule.put("domain", JSONArray().put(match.removePrefix("domain-full:").trim()))
            match.startsWith("ip:") -> rule.put("ip_cidr", JSONArray().put(match.removePrefix("ip:").trim()))
            match.startsWith("port:") -> {
                val port = match.removePrefix("port:").trim().toIntOrNull()?.takeIf { it in 1..65535 } ?: return null
                rule.put("port", port)
            }
            match.startsWith("network:") -> rule.put("network", match.removePrefix("network:").trim().lowercase())
            match.startsWith("protocol:") -> rule.put("protocol", match.removePrefix("protocol:").trim().lowercase())
            match.startsWith("ruleset:") -> rule.put("rule_set", JSONArray().put(match.removePrefix("ruleset:").trim().removeSuffix(".srs")))
            else -> return null
        }
        if (action == "block") rule.put("action", "reject") else rule.put("outbound", action)
        return rule
    }
}
