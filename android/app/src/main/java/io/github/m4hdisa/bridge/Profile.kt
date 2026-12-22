package io.github.m4hdisa.bridge

import android.content.Context
import java.io.File
import java.io.FileNotFoundException
import org.json.JSONArray
import org.json.JSONObject

/** Turns what the user set into what BoxConfig needs. */
object Profile {
    /** sing-box keeps every server in memory; a few hundred is far more than anyone picks from. */
    private const val MAX_SERVERS = 300

    /** Auto tests its servers every few minutes, so it gets the best few only. */
    private const val MAX_AUTO = 30

    /** Member server ids of a proxychain:// profile, in order, or null if it is not one. */
    fun chainMembers(link: String): List<String>? =
        if (PattngProfiles.typeOf(link) == "proxychain") PattngProfiles.groupMembers(link) else null

    fun policyMembers(link: String): List<String>? =
        if (PattngProfiles.typeOf(link) == "policy") PattngProfiles.groupMembers(link) else null

    fun groupMembers(link: String): List<String>? = PattngProfiles.groupMembers(link)

    fun input(store: Store, rulesDir: String?): BoxInput {
        val servers = store.servers
        val byId = servers.associateBy { it.id }
        val warnings = mutableListOf<String>()
        val parsedById = servers.mapNotNull { s ->
            if (groupMembers(s.link) != null) null
            else runCatching {
                if (s.link.contains("security=reality", true) && s.link.contains("type=ws", true)) {
                    throw LinkException("کانفیگ نامعتبر است: REALITY با انتقال websocket کار نمی‌کند؛ فقط RAW، XHTTP یا gRPC پشتیبانی می‌شود")
                }
                val parsed = applyCore(store, s.link, ShareLink.parse(s.link))
                parsed.xray?.let { Xray.validationError(it) }?.let { throw LinkException(it) }
                s.id to parsed
            }.onFailure { e ->
                warnings += "هشدار: سرور «${s.name.ifEmpty { s.id }}» به‌علت کانفیگ نامعتبر کنار گذاشته شد: ${e.message ?: "خطای نامشخص"}"
            }.getOrNull()
        }.toMap()

        fun validGroup(id: String, seen: Set<String> = emptySet()): Boolean {
            if (id in seen) return false
            val server = byId[id] ?: return false
            val members = groupMembers(server.link) ?: return id in parsedById
            return members.size >= 2 && members.distinct().size == members.size &&
                members.all { member -> member in parsedById || validGroup(member, seen + id) }
        }
        val groups = servers.filter { groupMembers(it.link) != null && validGroup(it.id) }.map { it.id }.toSet()
        val selected = store.selected
        if (selected != AUTO && !Ways.isWay(selected) && selected in byId && selected !in parsedById && selected !in groups) {
            throw LinkException("سرور انتخاب‌شده «${byId[selected]?.name?.ifEmpty { selected } ?: selected}» کانفیگ نامعتبر دارد و اتصال به سرور دیگری منتقل نشد. ${warnings.firstOrNull { selected in it || byId[selected]?.name?.let { n -> n in it } == true }.orEmpty()}")
        }
        if (store.foxChain && store.chainDefault.isNotEmpty() && store.chainDefault in byId &&
            store.chainDefault !in parsedById && store.chainDefault !in groups) {
            throw LinkException("سرور پیش‌فرض زنجیره کانفیگ نامعتبر دارد و اتصال به سرور دیگری منتقل نشد")
        }
        if (parsedById.isEmpty() && groups.isEmpty() && Ways.isWay(selected)) {
            return BoxInput(emptyList(), selected, emptyList(), store.bypassIran, rulesDir, null, null, null,
                fakeIp = store.fakeIp, directDomains = store.directDomains, proxyDomains = store.proxyDomains,
                remoteDns = store.remoteDns, core = store.core)
        }
        if (parsedById.isEmpty() && groups.isEmpty()) {
            throw LinkException(if (servers.isEmpty()) "Add a server first" else "None of the servers can be used in this version")
        }

        val normalServers = mutableListOf<Pair<String, ParsedLink>>()
        val endpoints = mutableListOf<Pair<String, JSONObject>>()
        val extraOutbounds = mutableListOf<Pair<String, JSONObject>>()
        val xrayChainPrevious = linkedMapOf<String, String>()
        val aetherProfiles = linkedMapOf<String, AetherProfile>()
        val built = mutableSetOf<String>()

        fun addParsed(stepId: String, parsed: ParsedLink, previousId: String?) {
            if (stepId in built) return
            built += stepId
            when {
                parsed.aether != null -> {
                    normalServers.add(stepId to parsed)
                    aetherProfiles[stepId] = parsed.aether
                    if (previousId != null) xrayChainPrevious[stepId] = previousId
                }
                parsed.usesXray -> {
                    normalServers.add(stepId to parsed)
                    if (previousId != null) xrayChainPrevious[stepId] = previousId
                }
                parsed.endpoint -> {
                    val node = JSONObject(parsed.outbound.toString())
                    if (previousId != null) node.put("detour", previousId)
                    endpoints.add(stepId to node)
                }
                previousId != null -> {
                    extraOutbounds.add(stepId to JSONObject(parsed.outbound.toString()).put("detour", previousId))
                }
                else -> normalServers.add(stepId to parsed)
            }
        }

        // Resolve one profile (normal, chain or policy) to an outbound id. Nested groups are
        // expanded with step ids, so a Policy group can be a Proxy Chain member and vice versa.
        fun resolve(id: String, stepId: String, previousId: String?, seen: Set<String>): String {
            require(id !in seen) { "Group cycle" }
            val server = byId[id] ?: throw LinkException("Group member is missing")
            val members = groupMembers(server.link)
            if (members == null) {
                addParsed(stepId, parsedById[id] ?: throw LinkException("Server cannot be used"), previousId)
                return stepId
            }
            return when (PattngProfiles.typeOf(server.link)) {
                "proxychain" -> {
                    var previous = previousId
                    var last = stepId
                    members.forEachIndexed { index, member ->
                        val memberStep = if (index == members.lastIndex) stepId else "$stepId-step${index + 1}"
                        last = resolve(member, memberStep, previous, seen + id)
                        previous = last
                    }
                    last
                }
                "policy" -> {
                    val fields = PattngProfiles.groupFields(server.link)
                    val mode = fields["mode"].orEmpty().ifEmpty { "leastPing" }
                    when (mode) {
                        "random" -> resolve(members.random(), stepId, previousId, seen + id)
                        "roundRobin" -> resolve(members[store.nextPolicyIndex(id, members.size)], stepId, previousId, seen + id)
                        else -> {
                            val memberIds = members.mapIndexed { index, member ->
                                // Direct policy members keep their own ids when possible; chained
                                // policy members get clones detouring through the previous step.
                                if (previousId == null && member in parsedById && parsedById[member]?.aether == null) {
                                    addParsed(member, parsedById.getValue(member), null)
                                    member
                                } else {
                                    resolve(member, "$stepId-member${index + 1}", previousId, seen + id)
                                }
                            }
                            if (stepId !in built) {
                                built += stepId
                                val group = JSONObject()
                                    .put("type", if (mode == "selector") "selector" else "urltest")
                                    .put("outbounds", JSONArray(memberIds))
                                if (mode == "selector") {
                                    group.put("default", memberIds.first())
                                } else {
                                    group.put("url", fields["url"]?.takeIf { it.isNotEmpty() } ?: store.core.testUrl)
                                    group.put("interval", fields["interval"]?.takeIf { it.isNotEmpty() } ?: "5m")
                                    group.put("tolerance", fields["tolerance"]?.toIntOrNull() ?: if (mode == "fallback") 0 else 150)
                                    group.put("idle_timeout", "30m")
                                }
                                extraOutbounds.add(stepId to group)
                            }
                            stepId
                        }
                    }
                }
                else -> throw LinkException("Unknown group type")
            }
        }

        val keptIds = LinkedHashSet<String>()
        servers.forEach { if (it.id in parsedById && keptIds.size < MAX_SERVERS) keptIds.add(it.id) }
        // Selected/default groups and Aether profiles must be built even past the cap.
        listOf(selected, store.chainDefault).forEach { id ->
            if (id in parsedById || id in groups) keptIds.add(id)
        }
        keptIds.toList().forEach { id ->
            if (id in groups) resolve(id, id, null, emptySet())
            else if (parsedById[id]?.aether != null) {
                // Only start Aether when it is selected/default; other Aether rows stay selectable
                // after a reconnect instead of opening many WARP tunnels at once.
                if (id == selected || id == store.chainDefault) addParsed(id, parsedById.getValue(id), null)
            } else {
                addParsed(id, parsedById.getValue(id), null)
            }
        }
        // Every group is selectable; resolving all of them also makes their members reachable.
        // Aether members inside a group are only started when that group is selected/default,
        // which resolve() above already handled for those two; other groups are built without
        // starting Aether by leaving them out until selected.
        groups.forEach { id ->
            if (id !in built && (id == selected || id == store.chainDefault)) resolve(id, id, null, emptySet())
        }
        val selectableIds = (normalServers.map { it.first } + endpoints.map { it.first } + extraOutbounds.map { it.first })
            .filter { it in byId }.toSet() + groups.filter { it in built }
        val publicIds = store.subscriptions.filter { it.public }.map { it.id }.toSet()
        val auto = Servers.autoGroup(
            servers.filter {
                it.id in keptIds && parsedById[it.id]?.endpoint != true && parsedById[it.id]?.aether == null
            },
            publicIds, MAX_AUTO,
        ).map { it.id }
        return BoxInput(
            normalServers, selected, auto, store.bypassIran, rulesDir, null, null, null,
            fakeIp = store.fakeIp, chainDefault = store.chainDefault,
            endpoints = endpoints, extraOutbounds = extraOutbounds, selectableIds = selectableIds,
            xrayChainPrevious = xrayChainPrevious,
            directDomains = store.directDomains, proxyDomains = store.proxyDomains, remoteDns = store.remoteDns,
            aetherProfiles = aetherProfiles, core = store.core, warnings = warnings,
        )
    }

    /** Global PattNG core settings: allow insecure, fingerprint, Mux, Fragment/finalmask and anti-DPI. */
    private fun applyCore(store: Store, link: String, parsed: ParsedLink): ParsedLink {
        val core = store.core
        val scheme = link.substringBefore("://", "").lowercase()
        val xraySchemes = setOf("vless", "vmess", "trojan", "ss", "socks", "socks4", "socks5", "http", "https", "masque")
        val antiDpi = "off" // Anti-DPI section removed until a working solution exists.
        val realityAntiDpi = false
        if ((core.mux || core.fragment || core.finalMask.isNotEmpty() || antiDpi == "xray" || realityAntiDpi) && scheme in xraySchemes && !parsed.usesXray) {
            val converted = runCatching { Xray.outbound(link) }
            converted.getOrNull()?.let { outbound ->
                Xray.validationError(outbound)?.let { throw LinkException(it) }
                return parsed.copy(xray = applyCoreToXray(core, outbound, antiDpi))
            }
            // An intrinsically invalid combo (REALITY+WS) is isolated as a bad
            // server; it must not enter sing-box or kill every Xray server.
            converted.exceptionOrNull()?.message?.takeIf { "REALITY" in it }?.let { throw LinkException(it) }
            // Xray could not take it: record/tcp still apply in sing-box below; an
            // explicit xray mode falls back to TCP fragmentation there rather than
            // silently doing nothing.
        }
        if (parsed.usesXray) {
            Xray.validationError(parsed.xray!!)?.let { throw LinkException(it) }
            return parsed.copy(xray = applyCoreToXray(core, JSONObject(parsed.xray.toString()), antiDpi))
        }
        if (parsed.aether != null || parsed.endpoint) return parsed
        val outbound = JSONObject(parsed.outbound.toString())
        if (antiDpi != "off") {
            AntiDpi.applyToSingBox(outbound, if (antiDpi == "xray") "tcp" else antiDpi)
        }
        outbound.optJSONObject("tls")?.let { tls ->
            if (core.allowInsecure) tls.put("insecure", true)
            if (core.fingerprint.isNotEmpty() && core.fingerprint != "unsafe") {
                tls.put("utls", JSONObject().put("enabled", true).put("fingerprint", core.fingerprint))
            }
        }
        if (core.mux && outbound.optString("type") in setOf("vless", "vmess", "trojan", "shadowsocks")) {
            outbound.put("multiplex", JSONObject().put("enabled", true).put("protocol", "smux")
                .put("max_connections", core.muxConcurrency.coerceAtLeast(1)))
        }
        return parsed.copy(outbound = outbound)
    }

    private fun applyCoreToXray(core: CoreSettings, outbound: JSONObject, antiDpi: String = "off"): JSONObject {
        val stream = outbound.optJSONObject("streamSettings") ?: JSONObject().also { outbound.put("streamSettings", it) }
        stream.optJSONObject("tlsSettings")?.let { tls ->
            if (core.allowInsecure) tls.put("allowInsecure", true)
            if (core.fingerprint.isNotEmpty()) tls.put("fingerprint", core.fingerprint)
            if (core.mux || core.fragment || core.finalMask.isNotEmpty()) Unit
        }
        stream.optJSONObject("realitySettings")?.let { reality ->
            if (core.fingerprint.isNotEmpty() && core.fingerprint != "unsafe") reality.put("fingerprint", core.fingerprint)
        }
        if (core.mux && !outbound.has("mux")) {
            Xray.mux(true, core.muxConcurrency.toString(), core.xudpConcurrency.toString())?.let { outbound.put("mux", it) }
        }
        if (antiDpi != "off") AntiDpi.applyToXray(outbound, antiDpi, core)
        if (!stream.has("finalmask") && (core.fragment || core.finalMask.isNotEmpty())) {
            Xray.finalMask(
                core.finalMask.takeIf { it.isNotEmpty() },
                if (core.fragment) core.fragmentPackets else null,
                if (core.fragment) core.fragmentLength else null,
                if (core.fragment) core.fragmentDelay else null,
            )?.let { stream.put("finalmask", it) }
        }
        return outbound
    }
}

/** The Iranian site and address lists (Chocolate4U/Iran-sing-box-rules), shipped in the APK and copied out for sing-box. */
object Rules {
    private val FILES = listOf("geoip-ir.srs", "geosite-ir.srs")

    /** The folder holding both files, or null if this build has none. */
    fun install(context: Context): String? {
        val dir = File(context.filesDir, "rules").apply { mkdirs() }
        File(dir, "custom").mkdirs()
        val stamp = File(dir, "version")
        val version = BuildConfig.VERSION_CODE.toString()
        if (stamp.exists() && stamp.readText() == version && FILES.all { File(dir, it).length() > 0 }) return dir.path
        // A user-updated geo file is newer than the bundled one; keep it across app updates.
        if (File(dir, "geo-updated").exists() && FILES.all { File(dir, it).length() > 0 }) {
            stamp.writeText(version)
            return dir.path
        }
        return try {
            for (name in FILES) {
                context.assets.open("rules/$name").use { input -> File(dir, name).outputStream().use { input.copyTo(it) } }
            }
            stamp.writeText(version)
            dir.path
        } catch (_: FileNotFoundException) {
            null
        }
    }
}
