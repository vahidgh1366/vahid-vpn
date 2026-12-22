package io.github.m4hdisa.bridge

import org.json.JSONArray
import org.json.JSONObject
import java.net.URLDecoder
import java.net.URLEncoder

/**
 * Manual PattNG/v2rayNG-style profiles.
 *
 * The profile itself is stored as an ordinary server link, so the existing list, duplicate,
 * delete, backup, subscription-detach, Proxy Chain and selection code all keep working.
 * Standard protocols use their standard share-link form; MASQUE, AETHER, Policy group and
 * Custom outbound use explicit schemes understood by this app.
 */
object PattngProfiles {
    val TYPES = listOf(
        "policy", "proxychain", "vmess", "vless", "shadowsocks", "socks", "http",
        "trojan", "wireguard", "hysteria2", "masque", "aether", "custom",
    )

    fun typeOf(link: String): String? = when (val scheme = link.trim().substringBefore("://", "").lowercase()) {
        "ss" -> "shadowsocks"
        "socks", "socks4", "socks5" -> "socks"
        "http", "https" -> "http"
        "hy2" -> "hysteria2"
        else -> scheme.takeIf { it in TYPES }
    }

    fun isGroup(link: String): Boolean = typeOf(link) in setOf("policy", "proxychain")

    fun groupMembers(link: String): List<String>? {
        val type = typeOf(link)
        if (type !in setOf("policy", "proxychain")) return null
        return link.trim().substringAfter("://").substringBefore('#').substringBefore('?')
            .split(',').map { it.trim() }.filter { it.isNotEmpty() }
    }

    fun groupFields(link: String): Map<String, String> = query(link)

    fun encode(type: String, fields: Map<String, String>): String {
        val f = fields.mapValues { it.value.trim() }.toMutableMap()
        fun alias(to: String, from: String) {
            if (f[to].isNullOrEmpty() && !f[from].isNullOrEmpty()) f[to] = f[from]!!
        }
        alias("tlsSecurity", "security")
        alias("cs", "cipherSuites"); alias("cp", "curvePreferences"); alias("fm", "finalMask")
        alias("keepAlive", "keepalive")
        // Editor-facing spellings win over the stored ones: decode() supplies both, and the
        // editor edits sni/scanMode, so a stale masqueSni/scan must not override the edit.
        if (!f["sni"].isNullOrEmpty()) f["masqueSni"] = f["sni"]!!
        if (!f["scanMode"].isNullOrEmpty()) f["scan"] = f["scanMode"]!!
        alias("masqueSni", "sni"); alias("scan", "scanMode")
        alias("ipVersion", "ip")
        if (type == "aether") {
            val (proto, transport) = AetherProfile.canonicalProtocol(f["protocol"], f["transport"])
            f["protocol"] = proto
            if (transport.isNotEmpty()) f["transport"] = transport
            val sni = AetherProfile.normalizeSni(f["sni"]?.takeIf { it.isNotEmpty() } ?: f["masqueSni"])
            f["sni"] = sni; f["masqueSni"] = sni
            f["opener"] = AetherProfile.canonicalOpener(f["opener"]).takeIf { it != "auto" }.orEmpty()
            // fingerprint=go is preserved verbatim; only the core mapping changes (see AetherProfile).
            f["fingerprint"] = f["fingerprint"].orEmpty().trim().lowercase()
            f["ipVersion"] = AetherProfile.canonicalIp(f["ipVersion"]?.takeIf { it.isNotEmpty() } ?: f["ip"])
            f["ip"] = f["ipVersion"]!!
        }
        if (f["enableSessionResumption"] == "true") f["esr"] = "1"
        listOf("mux", "allowInsecure", "ech", "quickReconnect").forEach { key ->
            when (f[key]) {
                "true" -> f[key] = "1"
                "false" -> f[key] = if (key == "quickReconnect") "0" else ""
            }
        }
        if (f["fragment"] !in setOf("true", "1")) {
            f.remove("fragmentPackets"); f.remove("fragmentLength"); f.remove("fragmentDelay")
        }
        val name = f["remarks"].orEmpty().ifEmpty { defaultName(type, f) }
        return when (type) {
            "vmess" -> {
                val j = JSONObject()
                    .put("v", "2").put("ps", name).put("add", f.req("address")).put("port", f.port())
                    .put("id", f.req("uuid")).put("aid", f["alterId"]?.toIntOrNull() ?: 0)
                    .put("scy", f["vmessSecurity"].orEmpty().ifEmpty { f["security"].orEmpty().ifEmpty { "auto" } })
                    .put("net", f["network"].orEmpty().ifEmpty { "tcp" })
                    .put("type", f["headerType"].orEmpty().ifEmpty { "none" })
                    .put("host", f["host"].orEmpty()).put("path", f["path"].orEmpty())
                    .put("tls", f["tlsSecurity"].orEmpty().takeIf { it == "tls" } ?: "")
                    .put("sni", f["sni"].orEmpty()).put("alpn", f["alpn"].orEmpty())
                    .put("fp", f["fingerprint"].orEmpty())
                listOf("cs", "cp", "esr", "fm", "mux", "muxConcurrency", "xudpConcurrency", "fragmentPackets", "fragmentLength", "fragmentDelay", "antiDpi")
                    .forEach { key -> f[key]?.takeIf { it.isNotEmpty() }?.let { j.put(key, it) } }
                if (f["allowInsecure"] == "1") j.put("allowInsecure", "1")
                "vmess://" + Base64Text.encode(j.toString())
            }
            "vless" -> url("vless", f.req("uuid"), f, streamParams(f) + listOf(
                "encryption" to f["encryption"].orEmpty().ifEmpty { "none" },
                "flow" to f["flow"].orEmpty(),
            ), name)
            "trojan" -> url("trojan", f.req("password"), f, streamParams(f), name)
            "shadowsocks" -> {
                val user = Base64Text.encode("${f.req("method")}:${f.req("password")}")
                val params = listOf(
                    "plugin" to pluginValue(f),
                    "mux" to f["mux"].orEmpty(), "muxConcurrency" to f["muxConcurrency"].orEmpty(),
                    "fm" to f["fm"].orEmpty(),
                )
                "ss://$user@${host(f.req("address"))}:${f.port()}${queryString(params)}#${enc(name)}"
            }
            "socks" -> {
                val scheme = if (f["version"] == "4") "socks4" else "socks5"
                url(scheme, userPass(f), f, emptyList(), name)
            }
            "http" -> {
                val scheme = if (f["tlsSecurity"] == "tls") "https" else "http"
                url(scheme, userPass(f), f, listOf(
                    "security" to f["tlsSecurity"].orEmpty().ifEmpty { "none" },
                    "sni" to f["sni"].orEmpty(), "alpn" to f["alpn"].orEmpty(),
                    "allowInsecure" to f["allowInsecure"].orEmpty(),
                    "headers" to f["headers"].orEmpty(),
                    "mux" to f["mux"].orEmpty(), "muxConcurrency" to f["muxConcurrency"].orEmpty(),
                    "fm" to f["fm"].orEmpty(),
                ), name)
            }
            "wireguard" -> url("wireguard", f.req("privateKey"), f, listOf(
                "publickey" to f.req("publicKey"),
                "presharedkey" to f["presharedKey"].orEmpty(),
                "address" to f["localAddress"].orEmpty().ifEmpty { "172.16.0.2/32" },
                "allowedips" to f["allowedIps"].orEmpty().ifEmpty { "0.0.0.0/0,::/0" },
                "reserved" to f["reserved"].orEmpty(),
                "mtu" to f["mtu"].orEmpty(),
                "persistentkeepalive" to f["keepAlive"].orEmpty(),
                "dns" to f["dns"].orEmpty(),
            ), name)
            "hysteria2" -> url("hysteria2", f["password"].orEmpty(), f, listOf(
                "sni" to f["sni"].orEmpty(), "insecure" to f["allowInsecure"].orEmpty(),
                "alpn" to f["alpn"].orEmpty().ifEmpty { "h3" },
                "obfs" to f["obfs"].orEmpty(), "obfs-password" to f["obfsPassword"].orEmpty(),
                "mport" to f["portRange"].orEmpty(), "up" to f["upMbps"].orEmpty(), "down" to f["downMbps"].orEmpty(),
            ), name)
            "masque" -> url("masque", f["privateKey"].orEmpty(), f, listOf(
                "type" to "masque", "security" to "tls",
                "publickey" to f["publicKey"].orEmpty(), "address" to f["localAddress"].orEmpty(),
                "dns" to f["remoteDns"].orEmpty(), "host" to f["host"].orEmpty(), "path" to f["path"].orEmpty(),
                "headers" to f["headers"].orEmpty(), "username" to f["username"].orEmpty(), "password" to f["password"].orEmpty(),
                "sni" to f["sni"].orEmpty(), "fp" to f["fingerprint"].orEmpty(), "alpn" to f["alpn"].orEmpty().ifEmpty { "h3" },
                "allowInsecure" to f["allowInsecure"].orEmpty(), "cs" to f["cs"].orEmpty(), "cp" to f["cp"].orEmpty(),
                "esr" to f["enableSessionResumption"].orEmpty(), "fm" to f["finalMask"].orEmpty(), "mux" to f["mux"].orEmpty(),
                "cs" to f["cipherSuites"].orEmpty(), "cp" to f["curvePreferences"].orEmpty(),
                "echConfigList" to f["echConfigList"].orEmpty(), "echOutbound" to f["echOutbound"].orEmpty(),
                "vcn" to f["verifyPeerCertByName"].orEmpty(), "pcs" to f["pinnedCA256"].orEmpty(),
                "finalMaskPreset" to f["finalMaskPreset"].orEmpty(), "dialMode" to f["dialMode"].orEmpty(),
                "tut" to f["tcpUserTimeout"].orEmpty(), "targetStrategy" to f["targetStrategy"].orEmpty(),
                "muxConcurrency" to f["muxConcurrency"].orEmpty(), "xudpConcurrency" to f["xudpConcurrency"].orEmpty(),
            ), name)
            "aether" -> {
                val params = AETHER_KEYS.map { it to f[it].orEmpty() } +
                    AetherProfile.extraPairs(f["extraParams"]).filter { (k, _) -> k !in AETHER_KEYS }
                "aether://profile${queryString(params)}#${enc(name)}"
            }
            "policy" -> {
                val members = f.req("members").split(',').map { it.trim() }.filter { it.isNotEmpty() }
                require(members.size >= 2) { "Policy group needs at least two members" }
                "policy://${members.joinToString(",")}" + queryString(listOf(
                    "mode" to f["mode"].orEmpty().ifEmpty { "leastPing" },
                    "url" to f["testUrl"].orEmpty(), "interval" to f["interval"].orEmpty(),
                    "tolerance" to f["tolerance"].orEmpty(),
                )) + "#${enc(name)}"
            }
            "proxychain" -> {
                val members = f.req("members").split(',').map { it.trim() }.filter { it.isNotEmpty() }
                require(members.size >= 2) { "Proxy chain needs at least two members" }
                "proxychain://${members.joinToString(",")}#${enc(name)}"
            }
            "custom" -> {
                val raw = f.req("json")
                JSONObject(raw) // validate now; ShareLink validates the outbound itself
                "custom://${base64Url(raw)}#${enc(name)}"
            }
            else -> throw LinkException("Unknown manual profile type: $type")
        }
    }

    /** Fields for reopening the manual editor. Unknown imported links still get every field we can read. */
    fun decode(link: String): Pair<String?, Map<String, String>> {
        val type = typeOf(link)
        val name = urlDecode(link.substringAfter('#', ""))
        if (type == "vmess") {
            val j = runCatching { JSONObject(Base64Text.decode(link.substringAfter("://"))) }.getOrDefault(JSONObject())
            fun s(k: String) = if (j.isNull(k)) "" else j.opt(k)?.toString().orEmpty()
            return type to mapOf(
                "remarks" to s("ps"), "address" to s("add"), "port" to s("port"), "uuid" to s("id"),
                "alterId" to s("aid"), "security" to s("scy"), "network" to s("net"), "headerType" to s("type"),
                "host" to s("host"), "path" to s("path"), "tlsSecurity" to s("tls"), "sni" to s("sni"),
                "alpn" to s("alpn"), "fingerprint" to s("fp"), "allowInsecure" to s("allowInsecure"),
                "cs" to s("cs"), "cp" to s("cp"), "esr" to s("esr"), "fm" to s("fm"), "mux" to s("mux"),
                "muxConcurrency" to s("muxConcurrency"), "xudpConcurrency" to s("xudpConcurrency"),
                "fragmentPackets" to s("fragmentPackets"), "fragmentLength" to s("fragmentLength"), "fragmentDelay" to s("fragmentDelay"),
                "antiDpi" to s("antiDpi"),
                "vmessSecurity" to s("scy"), "cipherSuites" to s("cs"), "curvePreferences" to s("cp"),
                "enableSessionResumption" to if (s("esr") == "1") "true" else "false", "finalMask" to s("fm"),
                "fragment" to if (s("fragmentPackets").isNotEmpty()) "true" else "false",
                "mux" to if (s("mux") == "1") "true" else s("mux"),
                "allowInsecure" to if (s("allowInsecure") == "1") "true" else s("allowInsecure"),
            )
        }
        if (type in setOf("policy", "proxychain")) {
            val q = query(link)
            return type to mapOf(
                "remarks" to name, "members" to groupMembers(link).orEmpty().joinToString(","),
                "mode" to q["mode"].orEmpty(), "testUrl" to q["url"].orEmpty(),
                "interval" to q["interval"].orEmpty(), "tolerance" to q["tolerance"].orEmpty(),
            )
        }
        if (type == "aether") {
            val q = query(link).toMutableMap()
            q["remarks"] = name
            // External links carry the endpoint in the authority, e.g.
            // aether://[2606:4700:103::1]:443?protocol=masque&ip=both&sni=www.chess.com#Name
            // Our own links use aether://profile?... with address/port in the query.
            val authority = link.trim().substringAfter("://").substringBefore('?').substringBefore('#').substringBefore('/')
            if (authority.isNotEmpty() && authority != "profile") {
                val host: String
                val portText: String
                if (authority.startsWith("[")) {
                    host = authority.substringAfter('[').substringBefore(']')
                    portText = authority.substringAfter(']', "").removePrefix(":")
                } else {
                    val bare = authority.substringAfterLast('@')
                    host = bare.substringBefore(':')
                    portText = bare.substringAfter(':', "")
                }
                if (q["address"].isNullOrEmpty() && host.isNotEmpty()) q["address"] = urlDecode(host)
                if (q["port"].isNullOrEmpty() && portText.isNotEmpty()) q["port"] = portText
            }
            // Alias pairs: external ip/sni, internal ipVersion/masqueSni. Keep both spellings
            // so the editor, AetherProfile and re-encoding all see the same values.
            val sni = AetherProfile.normalizeSni(q["sni"]?.takeIf { it.isNotEmpty() } ?: q["masqueSni"])
            q["sni"] = sni
            q["masqueSni"] = sni
            val ipVersion = AetherProfile.canonicalIp(q["ipVersion"]?.takeIf { it.isNotEmpty() } ?: q["ip"])
            q["ipVersion"] = ipVersion
            q["ip"] = ipVersion
            val scan = q["scan"].orEmpty().ifEmpty { q["scanMode"].orEmpty() }
            q["scan"] = scan
            q["scanMode"] = scan
            val (proto, transport) = AetherProfile.canonicalProtocol(q["protocol"], q["transport"])
            q["protocol"] = proto
            q["transport"] = when (transport.ifEmpty { "h3" }) { "h3" -> "http3"; "h2" -> "http2"; "h2-fragment" -> "fragment"; else -> transport }
            q["opener"] = AetherProfile.canonicalOpener(q["opener"])
            // fingerprint keeps its original value (go stays go); the core runs it as Chrome.
            q["fingerprint"] = q["fingerprint"].orEmpty().trim().lowercase()
            // dialMode is its own setting, never folded into domainStrategy/exitDialMode.
            q["dialMode"] = q["dialMode"].orEmpty().trim()
            if (q["exitDialMode"].isNullOrEmpty() && !q["domainStrategy"].isNullOrEmpty()) q["exitDialMode"] = q["domainStrategy"]!!
            q["ech"] = if (q["ech"] == "1" || q["ech"] == "true") "true" else "false"
            q["quickReconnect"] = if (q["quickReconnect"] == "0" || q["quickReconnect"] == "false") "false" else "true"
            // Anything we do not understand is kept verbatim in extraParams, so an imported
            // config round-trips instead of silently losing settings.
            val known = AETHER_KEYS.toSet() + setOf(
                "remarks", "sni", "scanMode", "ip", "domainStrategy", "extraParams",
            )
            val extra = q.entries.filter { it.key !in known && it.value.isNotEmpty() }
                .joinToString("&") { "${it.key}=${it.value}" }
            val givenExtra = q["extraParams"].orEmpty()
            q["extraParams"] = listOf(givenExtra, extra).filter { it.isNotEmpty() }.joinToString("&")
            return type to q
        }
        if (type == "custom") {
            val raw = link.substringAfter("://").substringBefore('#')
            val json = runCatching { Base64Text.decode(raw) }.getOrDefault("")
            return type to mapOf("remarks" to name, "json" to json)
        }
        val p = parts(link)
        val q = p.params
        val common = mutableMapOf(
            "remarks" to name, "address" to p.host, "port" to p.port.toString(),
            "username" to p.user, "password" to p.pass,
            "network" to q["type"].orEmpty(), "tlsSecurity" to q["security"].orEmpty(),
            "host" to q["host"].orEmpty(), "path" to q["path"].orEmpty(), "serviceName" to q["serviceName"].orEmpty(),
            "authority" to q["authority"].orEmpty(), "mode" to q["mode"].orEmpty(), "extra" to q["extra"].orEmpty(),
            "headerType" to q["headerType"].orEmpty(), "seed" to q["seed"].orEmpty(), "sni" to q["sni"].orEmpty(),
            "fingerprint" to q["fp"].orEmpty(), "alpn" to q["alpn"].orEmpty(),
            "allowInsecure" to (q["allowInsecure"] ?: q["insecure"]).orEmpty(),
            "publicKey" to (q["pbk"] ?: q["publickey"] ?: q["publicKey"]).orEmpty(),
            "shortId" to q["sid"].orEmpty(), "spiderX" to q["spx"].orEmpty(), "pqv" to q["pqv"].orEmpty(),
            "cs" to q["cs"].orEmpty(), "cp" to q["cp"].orEmpty(), "esr" to q["esr"].orEmpty(), "fm" to q["fm"].orEmpty(),
            "mux" to q["mux"].orEmpty(), "muxConcurrency" to q["muxConcurrency"].orEmpty(),
            "xudpConcurrency" to q["xudpConcurrency"].orEmpty(), "xudpProxyUDP443" to q["xudpProxyUDP443"].orEmpty(),
            "fragmentPackets" to q["fragmentPackets"].orEmpty(), "fragmentLength" to q["fragmentLength"].orEmpty(),
            "fragmentDelay" to q["fragmentDelay"].orEmpty(), "headers" to q["headers"].orEmpty(),
            "antiDpi" to q["antiDpi"].orEmpty(),
        )
        common["security"] = common["tlsSecurity"].orEmpty()
        common["cipherSuites"] = common["cs"].orEmpty()
        common["curvePreferences"] = common["cp"].orEmpty()
        common["enableSessionResumption"] = if (common["esr"] == "1") "true" else "false"
        common["finalMask"] = common["fm"].orEmpty()
        common["fragment"] = if (!common["fragmentPackets"].isNullOrEmpty()) "true" else "false"
        common["mux"] = if (common["mux"] == "1") "true" else common["mux"].orEmpty()
        common["allowInsecure"] = if (common["allowInsecure"] == "1") "true" else common["allowInsecure"].orEmpty()
        when (type) {
            "vless" -> { common["uuid"] = p.user; common["encryption"] = q["encryption"].orEmpty(); common["flow"] = q["flow"].orEmpty() }
            "trojan" -> common["password"] = p.user
            "shadowsocks" -> {
                val decoded = runCatching { Base64Text.decode(p.user) }.getOrDefault(p.user)
                common["method"] = decoded.substringBefore(':')
                common["password"] = decoded.substringAfter(':', "")
                val plugin = q["plugin"].orEmpty()
                common["plugin"] = plugin.substringBefore(';')
                common["pluginOpts"] = plugin.substringAfter(';', "")
            }
            "socks" -> common["version"] = if (link.lowercase().startsWith("socks4://")) "4" else "5"
            "wireguard" -> {
                common["privateKey"] = p.user
                common["presharedKey"] = (q["presharedkey"] ?: q["preSharedKey"]).orEmpty()
                common["localAddress"] = q["address"].orEmpty()
                common["allowedIps"] = (q["allowedips"] ?: q["allowed_ips"]).orEmpty()
                common["reserved"] = q["reserved"].orEmpty(); common["mtu"] = q["mtu"].orEmpty()
                common["keepAlive"] = (q["persistentkeepalive"] ?: q["keepalive"]).orEmpty(); common["keepalive"] = common["keepAlive"].orEmpty(); common["dns"] = q["dns"].orEmpty()
            }
            "hysteria2" -> {
                common["password"] = if (p.pass.isNotEmpty()) "${p.user}:${p.pass}" else p.user
                common["obfs"] = q["obfs"].orEmpty(); common["obfsPassword"] = q["obfs-password"].orEmpty()
                common["portRange"] = q["mport"].orEmpty(); common["upMbps"] = q["up"].orEmpty(); common["downMbps"] = q["down"].orEmpty()
            }
            "masque" -> {
                common["privateKey"] = p.user
                common["localAddress"] = q["address"].orEmpty(); common["remoteDns"] = q["dns"].orEmpty()
                common["username"] = q["username"].orEmpty(); common["password"] = q["password"].orEmpty()
                common["host"] = q["host"].orEmpty(); common["path"] = q["path"].orEmpty(); common["headers"] = q["headers"].orEmpty()
                common["publicKey"] = (q["publickey"] ?: q["publicKey"]).orEmpty()
                common["echConfigList"] = q["echConfigList"].orEmpty(); common["echOutbound"] = q["echOutbound"].orEmpty()
                common["verifyPeerCertByName"] = q["vcn"].orEmpty(); common["pinnedCA256"] = q["pcs"].orEmpty()
                common["finalMaskPreset"] = q["finalMaskPreset"].orEmpty(); common["dialMode"] = q["dialMode"].orEmpty()
                common["tcpUserTimeout"] = q["tut"].orEmpty(); common["targetStrategy"] = q["targetStrategy"].orEmpty()
                common["enableSessionResumption"] = q["esr"].orEmpty()
            }
        }
        return type to common
    }

    val AETHER_KEYS = listOf(
        "protocol", "transport", "masqueSni", "ech", "scan", "obfuscation", "fingerprint",
        "opener", "dialMode",
        "exitNode", "exitFinalMask", "exitFinalMaskPreset", "exitDialMode", "psiphon", "psiphonRegion", "psiphonConnection", "psiphonTactics", "psiphonCdnIps", "psiphonCdnSets", "psiphonCdnSni", "psiphonBundledList", "handshakePsiphon", "tor",
        "address", "port", "ipVersion", "mtu", "quickReconnect", "dnsInsideTunnel", "exitLocation", "tcpUserTimeout", "targetStrategy", "noize", "other", "identity",
    )

    private fun streamParams(f: Map<String, String>): List<Pair<String, String>> = listOf(
        "type" to f["network"].orEmpty().ifEmpty { "tcp" },
        "security" to f["tlsSecurity"].orEmpty().ifEmpty { "none" },
        "host" to f["host"].orEmpty(), "path" to f["path"].orEmpty(),
        "serviceName" to f["serviceName"].orEmpty(), "authority" to f["authority"].orEmpty(),
        "mode" to f["mode"].orEmpty(), "extra" to f["extra"].orEmpty(),
        "headerType" to f["headerType"].orEmpty(), "seed" to f["seed"].orEmpty(),
        "sni" to f["sni"].orEmpty(), "fp" to f["fingerprint"].orEmpty(), "alpn" to f["alpn"].orEmpty(),
        "allowInsecure" to f["allowInsecure"].orEmpty(), "pbk" to f["publicKey"].orEmpty(),
        "sid" to f["shortId"].orEmpty(), "spx" to f["spiderX"].orEmpty(), "pqv" to f["pqv"].orEmpty(),
        "cs" to f["cs"].orEmpty(), "cp" to f["cp"].orEmpty(), "esr" to f["esr"].orEmpty(), "fm" to f["fm"].orEmpty(),
        "mux" to f["mux"].orEmpty(), "muxConcurrency" to f["muxConcurrency"].orEmpty(),
        "xudpConcurrency" to f["xudpConcurrency"].orEmpty(), "xudpProxyUDP443" to f["xudpProxyUDP443"].orEmpty(),
        "fragmentPackets" to f["fragmentPackets"].orEmpty(), "fragmentLength" to f["fragmentLength"].orEmpty(),
        "fragmentDelay" to f["fragmentDelay"].orEmpty(),
        "antiDpi" to f["antiDpi"].orEmpty(),
    )

    private fun pluginValue(f: Map<String, String>): String {
        val plugin = f["plugin"].orEmpty()
        if (plugin.isEmpty()) return ""
        val opts = f["pluginOpts"].orEmpty()
        return if (opts.isEmpty()) plugin else "$plugin;$opts"
    }

    private fun userPass(f: Map<String, String>): String {
        val user = f["username"].orEmpty()
        val pass = f["password"].orEmpty()
        return when {
            user.isEmpty() -> ""
            pass.isEmpty() -> user
            else -> "$user:$pass"
        }
    }

    private fun url(scheme: String, userInfo: String, f: Map<String, String>, params: List<Pair<String, String>>, name: String): String {
        val auth = if (userInfo.isEmpty()) "" else encUser(userInfo) + "@"
        return "$scheme://$auth${host(f.req("address"))}:${f.port()}${queryString(params)}#${enc(name)}"
    }

    private fun Map<String, String>.req(key: String): String =
        this[key]?.takeIf { it.isNotEmpty() } ?: throw LinkException("Missing $key")

    private fun Map<String, String>.port(): Int =
        this["port"]?.toIntOrNull()?.takeIf { it in 1..65535 } ?: throw LinkException("Invalid port")

    private fun defaultName(type: String, f: Map<String, String>): String =
        f["address"]?.takeIf { it.isNotEmpty() }?.let { "$type $it" } ?: type.uppercase()

    private fun host(value: String): String = if (':' in value && !value.startsWith("[")) "[$value]" else value

    private fun queryString(params: List<Pair<String, String>>): String {
        val clean = params.filter { it.second.isNotEmpty() }
        return if (clean.isEmpty()) "" else "?" + clean.joinToString("&") { "${it.first}=${enc(it.second)}" }
    }

    private fun enc(value: String): String = URLEncoder.encode(value, "UTF-8").replace("+", "%20")

    private fun encUser(value: String): String {
        val user = value.substringBefore(':')
        val pass = value.substringAfter(':', "")
        return if (pass.isEmpty() && ':' !in value) enc(user) else "${enc(user)}:${enc(pass)}"
    }

    private fun base64Url(text: String): String =
        Base64Text.encode(text).replace('+', '-').replace('/', '_').trimEnd('=')

    private class Parts(val user: String, val pass: String, val host: String, val port: Int, val params: Map<String, String>)

    private fun parts(link: String): Parts {
        val rest = link.substringAfter("://").substringBefore('#')
        val beforeQuery = rest.substringBefore('?')
        val userInfo = beforeQuery.substringBeforeLast('@', "")
        val address = beforeQuery.substringAfterLast('@').substringBefore('/')
        val host: String
        val portText: String
        if (address.startsWith("[")) {
            host = address.substringAfter('[').substringBefore(']')
            portText = address.substringAfter(']', "").removePrefix(":")
        } else {
            host = address.substringBefore(':')
            portText = address.substringAfter(':', "")
        }
        return Parts(
            urlDecode(userInfo.substringBefore(':')), urlDecode(userInfo.substringAfter(':', "")),
            host, portText.toIntOrNull() ?: 443, query(link),
        )
    }

    fun query(link: String): Map<String, String> =
        link.substringAfter('?', "").substringBefore('#').split('&').filter { it.isNotEmpty() }
            .associate { urlDecode(it.substringBefore('=')) to urlDecode(it.substringAfter('=', "")) }

    private fun urlDecode(value: String): String = try {
        URLDecoder.decode(value.replace("+", "%2B"), "UTF-8")
    } catch (_: IllegalArgumentException) {
        value
    }
}

/** One independent AETHER profile, as in PattNG's Aether editor. */
data class AetherProfile(val fields: Map<String, String>) {
    val remarks: String get() = fields["remarks"].orEmpty().ifEmpty { "AETHER" }

    /** Canonical core protocol: wg-over-masque, not the editor spelling wireguard-over-masque. */
    val protocol: String get() {
        val (proto, _) = canonicalProtocol(fields["protocol"], fields["transport"])
        return if (proto == "wireguard-over-masque") "wg-over-masque" else proto
    }
    val transport: String get() {
        val (_, transport) = canonicalProtocol(fields["protocol"], fields["transport"])
        return transport.ifEmpty { "h3" }
    }
    val address: String get() = fields["address"].orEmpty().trim().removeSurrounding("[", "]")
    val port: Int get() = fields["port"]?.toIntOrNull()?.takeIf { it in 1..65535 } ?: 443

    /** The fingerprint as imported/typed, preserved verbatim (go stays go). */
    val fingerprintOriginal: String get() = fields["fingerprint"].orEmpty().trim().lowercase().ifEmpty { "chrome" }

    /** What the bundled Aether core actually runs: go has no core switch, so it maps to Chrome. */
    val fingerprintEffective: String get() = when (fingerprintOriginal) {
        "chrome-pq" -> "chrome-pq"
        else -> "chrome"
    }

    /** Persian warning shown when an imported value had to be mapped; null when nothing was mapped. */
    val fingerprintWarningFa: String?
        get() = if (fingerprintOriginal !in setOf("chrome", "chrome-pq")) {
            "هشدار: fingerprint=$fingerprintOriginal در هسته Aether همراه برنامه پشتیبانی نمی‌شود؛ با Chrome اجرا می‌شود و مقدار اصلی در کانفیگ حفظ شده است."
        } else null

    val opener: String get() = canonicalOpener(fields["opener"])

    /** PattNG/Xray-fork dialMode (oob.0, Decoy222.…), kept separate from domainStrategy. */
    val dialMode: String get() = fields["dialMode"].orEmpty().trim()

    /** Xray sockopt.domainStrategy, from exitDialMode/domainStrategy only. */
    val domainStrategy: String
        get() = (fields["targetStrategy"]?.takeIf { it.isNotEmpty() && it != "default" }
            ?: fields["exitDialMode"]?.takeIf { it.isNotEmpty() } ?: fields["domainStrategy"]).orEmpty().ifEmpty { "default" }

    val sniList: List<String>
        get() = normalizeSni(fields["sni"]?.takeIf { it.isNotEmpty() } ?: fields["masqueSni"])
            .split(',').filter { it.isNotEmpty() }

    fun validate() {
        require(protocol in setOf("masque", "wireguard", "warp-in-warp", "masque-in-masque", "wg-over-masque")) {
            "پروتکل AETHER ناشناخته است: ${fields["protocol"].orEmpty()}"
        }
        if (protocol in setOf("masque", "masque-in-masque", "wg-over-masque")) {
            require(transport in setOf("h3", "h2", "h2-fragment")) { "ترنسپورت MASQUE ناشناخته است: ${fields["transport"].orEmpty()}" }
        }
        sniList.forEach {
            require(it.matches(Regex("[a-z0-9]([a-z0-9-]*[a-z0-9])?(\\.[a-z0-9]([a-z0-9-]*[a-z0-9])?)+"))) {
                "SNI نامعتبر است: $it"
            }
        }
        if (address.isNotEmpty()) require(address.matches(Regex("[A-Za-z0-9.:_-]+"))) { "آدرس AETHER نامعتبر است: $address" }
        val psiphon = fields["psiphon"].orEmpty().ifEmpty { "off" }.let { if (it == "reverse") "around" else it }
        val tor = fields["tor"].orEmpty().ifEmpty { "off" }.let { if (it == "reverse") "around" else it }
        require(psiphon in setOf("off", "inside", "around", "only")) { "حالت Psiphon ناشناخته است: $psiphon" }
        require(tor in setOf("off", "inside", "around", "only")) { "حالت Tor ناشناخته است: $tor" }
        require(!(psiphon != "off" && tor != "off" && psiphon == tor)) {
            "Psiphon و Tor فقط به‌صورت تو در تو ترکیب می‌شوند: یکی inside و دیگری around"
        }
        require(!(psiphon == "around" && protocol in setOf("wireguard", "warp-in-warp"))) {
            "Psiphon در حالت around به پروتکل MASQUE نیاز دارد"
        }
        require(!(tor == "around" && protocol in setOf("wireguard", "warp-in-warp"))) {
            "Tor در حالت around به پروتکل MASQUE نیاز دارد"
        }
        fields["exitFinalMask"]?.takeIf { it.isNotEmpty() }?.let {
            runCatching { JSONObject(it) }.getOrElse { throw LinkException("exit-node finalMask باید JSON معتبر باشد") }
        }
        val exitNode = fields["exitNode"].orEmpty().ifEmpty { "freedom" }.lowercase()
        require(exitNode == "freedom" || exitNode == "direct" || exitNode.startsWith("server:")) { "exit-node نامعتبر است" }
        require(domainStrategy in setOf("default", "AsIs", "UseIP", "UseIPv4", "UseIPv6", "UseIPv4v6", "UseIPv6v4", "ForceIP", "ForceIPv4", "ForceIPv6", "ForceIPv4v6", "ForceIPv6v4")) {
            "domainStrategy خروجی ناشناخته است: $domainStrategy"
        }
        require(dialMode.isEmpty() || dialMode.matches(Regex("[A-Za-z0-9][A-Za-z0-9._-]*"))) {
            "dialMode نامعتبر است: $dialMode"
        }
        require(opener in setOf("auto", "stun", "quic-v2", "off")) { "opener ناشناخته است: ${fields["opener"].orEmpty()}" }
        require(fingerprintOriginal in setOf("chrome", "chrome-120", "firefox", "semi-python", "go", "chrome-pq")) {
            "fingerprint ناشناخته است: $fingerprintOriginal"
        }
        val handshake = fields["handshakePsiphon"].orEmpty().trim().uppercase()
        require(handshake.isEmpty() || handshake.matches(Regex("[A-Z]{2}"))) { "کشور Handshake through Psiphon نامعتبر است" }
        require(handshake.isEmpty() || (protocol in setOf("masque", "masque-in-masque", "wg-over-masque") && transport == "h3")) {
            "Handshake through Psiphon فقط با MASQUE روی HTTP/3 کار می‌کند"
        }
        val preset = fields["exitFinalMaskPreset"].orEmpty().ifEmpty { "default" }
        require(preset in setOf("default", "tlshello-0-len", "tlshello", "udp-noise", "merge")) { "پیش‌تنظیم finalMask ناشناخته است: $preset" }
        extraPairs(fields["extraParams"]).forEach { (key, _) ->
            require(key.matches(Regex("[A-Za-z0-9._-]+"))) { "پارامتر اضافه نامعتبر است: $key" }
        }
        fields["other"]?.takeIf { it.isNotEmpty() }?.let {
            require(it.lines().all { line -> line.isBlank() || line.contains('=') }) {
                "تنظیمات دیگر باید خط‌های key=value باشند"
            }
        }
    }

    /**
     * Arguments for the bundled Aether core (2.5.0). --opener is a real core flag
     * (auto|stun|quic-v2|off) and only means something ahead of an HTTP/3 handshake,
     * so it is emitted for MASQUE-carried protocols on h3 and left out otherwise.
     */
    fun args(localPort: Int, configFile: String, psiphonBin: String?, psiphonPort: Int?, upstreamPort: Int?): List<String> {
        validate()
        val out = mutableListOf<String>()
        when (protocol) {
            "masque" -> {
                out += "--masque"
                when (transport) {
                    "h3" -> out += "--h3"
                    "h2" -> out += "--h2"
                    "h2-fragment" -> { out += "--h2"; out += "--fragment" }
                }
            }
            "wireguard" -> out += "--wg"
            "warp-in-warp" -> out += "--gool-classic"
            "masque-in-masque" -> out += "--mim"
            "wg-over-masque" -> out += "--gool"
        }
        if (protocol in setOf("masque", "masque-in-masque", "wg-over-masque") && transport == "h3" && opener != "auto") {
            out += listOf("--opener", opener)
        }
        when (canonicalIp(fields["ipVersion"]?.takeIf { it.isNotEmpty() } ?: fields["ip"])) {
            "ipv4" -> out += "-4"
            "ipv6" -> out += "-6"
            "both", "auto", "" -> Unit
            else -> throw LinkException("نسخه IP ناشناخته است: ${fields["ipVersion"] ?: fields["ip"].orEmpty()}")
        }
        val effectiveSni = sniList.ifEmpty {
            if (protocol in setOf("masque", "masque-in-masque", "wg-over-masque")) listOf("www.chess.com") else emptyList()
        }
        if (effectiveSni.isNotEmpty()) out += listOf("--masque-sni", effectiveSni.joinToString(","))
        fields["handshakePsiphon"]?.trim()?.uppercase()?.takeIf { it.isNotEmpty() }?.let {
            out += listOf("--handshake-via", it)
        }
        if (address.isNotEmpty()) out += listOf("--peer", if (':' in address && address.count { it == ':' } > 1) "[$address]:$port" else "$address:$port")
        val scan = (fields["scanMode"]?.takeIf { it.isNotEmpty() } ?: fields["scan"]).orEmpty().ifEmpty { "balanced" }.lowercase()
        require(scan in setOf("turbo", "balanced", "thorough", "stealth", "verified", "ironclad")) { "حالت اسکن ناشناخته است: $scan" }
        out += listOf("--scan", scan)
        val obfuscation = fields["obfuscation"].orEmpty().ifEmpty { "automatic" }.lowercase()
        if (obfuscation !in setOf("automatic", "none", "off")) {
            require(obfuscation in setOf("light", "firewall", "balanced", "gfw", "aggressive")) { "حالت obfuscation ناشناخته است: $obfuscation" }
            out += listOf("--noize", obfuscation)
        }
        fields["noize"]?.takeIf { it.isNotEmpty() }?.let { out += listOf("--noize", it) }
        // go maps to Chrome, which is the core default: no flag. chrome-pq has its own.
        if (fingerprintEffective == "chrome-pq") out += "--tls-chrome-pq"
        fields["mtu"]?.takeIf { it.isNotEmpty() }?.let {
            val mtu = it.toIntOrNull()?.takeIf { value -> value in 576..9000 } ?: throw LinkException("MTU نامعتبر است: $it")
            out += listOf("--mtu", mtu.toString())
        }
        if (fields["quickReconnect"] in setOf("0", "false")) out += "--no-quick-reconnect" else out += "--quick-reconnect"
        out += listOf("--bind", "127.0.0.1:$localPort", "--config", configFile)
        val psiphon = fields["psiphon"].orEmpty().ifEmpty { "off" }.let { if (it == "reverse") "around" else it }
        if (psiphon == "inside") {
            require(!psiphonBin.isNullOrEmpty() && psiphonPort != null) { "هسته Psiphon در دسترس نیست" }
            out += listOf("--psiphon", "--psiphon-bin", psiphonBin, "--psiphon-bind", "127.0.0.1:$psiphonPort")
            fields["psiphonRegion"]?.takeIf { it.isNotEmpty() }?.let { out += listOf("--psiphon-region", it) }
        } else if (psiphon == "only") {
            out += "--psiphon-only"
            fields["psiphonRegion"]?.takeIf { it.isNotEmpty() }?.let { out += listOf("--psiphon-region", it) }
        } else if (psiphon == "around") {
            require(!psiphonBin.isNullOrEmpty()) { "هسته Psiphon در دسترس نیست" }
            out += listOf("--psiphon-reverse", "--psiphon-bin", psiphonBin)
            fields["psiphonRegion"]?.takeIf { it.isNotEmpty() }?.let { out += listOf("--psiphon-region", it) }
        }
        when (fields["tor"].orEmpty().ifEmpty { "off" }) {
            "inside" -> out += "--tor"
            "around", "reverse" -> out += "--tor-reverse"
            "only" -> out += "--tor-only"
        }
        when (fields["psiphonTactics"].orEmpty()) {
            "on" -> out += listOf("--psiphon-tactics", "on")
            "off" -> out += listOf("--psiphon-tactics", "off")
        }
        when (fields["psiphonConnection"].orEmpty().ifEmpty { "automatic" }) {
            "cdn" -> out += listOf("--psiphon-mode", "cdn")
            "direct" -> out += listOf("--psiphon-mode", "direct")
        }
        fields["psiphonCdnIps"]?.takeIf { it.isNotEmpty() }?.let { out += listOf("--psiphon-cdn-ips", it) }
        fields["psiphonCdnSets"]?.takeIf { it.isNotEmpty() }?.let { out += listOf("--psiphon-cdn-sets", it) }
        fields["psiphonCdnSni"]?.takeIf { it.isNotEmpty() }?.let { out += listOf("--psiphon-cdn-sni", it) }
        fields["exitLocation"]?.trim()?.uppercase()?.takeIf { it.isNotEmpty() }?.let { out += listOf("--exit-loc", it) }
        if (fields["dnsInsideTunnel"] in setOf("1", "true")) out += listOf("--dns", "1.1.1.1")
        if (upstreamPort != null) out += listOf("--upstream", "socks5://127.0.0.1:$upstreamPort")
        return out
    }

    fun registerMode(): String = when (protocol) {
        "masque" -> "masque"
        "wireguard" -> "wg"
        "warp-in-warp" -> "gool-classic"
        "wg-over-masque" -> "gool"
        "masque-in-masque" -> "mim"
        else -> "all"
    }

    fun environment(): Map<String, String> {
        val env = mutableMapOf<String, String>()
        if (fields["ech"] in setOf("1", "true")) env["AETHER_ECH"] = "auto"
        fields["other"]?.lines()?.forEach { line ->
            val clean = line.trim()
            if (clean.isEmpty()) return@forEach
            val key = clean.substringBefore('=').trim()
            val value = clean.substringAfter('=', "").trim()
            require(key.matches(Regex("AETHER_[A-Z0-9_]+"))) { "کلیدهای تنظیمات دیگر باید متغیر محیطی AETHER_* باشند: $key" }
            env[key] = value
        }
        return env
    }

    val needsExitWrap: Boolean
        get() = !fields["exitFinalMask"].isNullOrEmpty() ||
            fields["exitFinalMaskPreset"].orEmpty().let { it.isNotEmpty() && it != "default" } ||
            domainStrategy != "default" ||
            fields["exitNode"].orEmpty().startsWith("server:") ||
            !fields["tcpUserTimeout"].isNullOrEmpty()

    companion object {
        fun fromLink(link: String): AetherProfile {
            val (_, fields) = PattngProfiles.decode(link)
            return AetherProfile(fields).also { it.validate() }
        }

        /**
         * Protocol aliases as other clients write them, to the editor spelling.
         * masque-h2 also pins the transport to h2. Returns (protocol, transport)
         * with transport in core spelling (h3/h2/h2-fragment), possibly empty.
         */
        fun canonicalProtocol(protocol: String?, transport: String?): Pair<String, String> {
            var t = when (transport.orEmpty().trim().lowercase()) {
                "h3", "http3", "quic" -> "h3"
                "h2", "http2" -> "h2"
                "fragment", "h2-fragment", "http2-fragment" -> "h2-fragment"
                else -> transport.orEmpty().trim().lowercase()
            }
            val p = when (protocol.orEmpty().trim().lowercase()) {
                "", "masque" -> "masque"
                "masque-h2" -> { if (t.isEmpty() || t == "h3") t = "h2"; "masque" }
                "masque-h3" -> { if (t.isEmpty()) t = "h3"; "masque" }
                "wg", "warp", "wireguard" -> "wireguard"
                "gool", "wg-over-masque", "wireguard-over-masque" -> "wireguard-over-masque"
                "gool-classic", "wiw", "warp-in-warp" -> "warp-in-warp"
                "mim", "masque-in-masque" -> "masque-in-masque"
                else -> protocol.orEmpty().trim().lowercase()
            }
            return p to t
        }

        fun canonicalOpener(opener: String?): String = when (opener.orEmpty().trim().lowercase()) {
            "", "auto" -> "auto"
            "stun" -> "stun"
            "quic-v2", "quicv2", "quic_v2", "v2" -> "quic-v2"
            "off", "none", "no" -> "off"
            else -> opener.orEmpty().trim().lowercase()
        }

        fun canonicalIp(ip: String?): String = when (ip.orEmpty().trim().lowercase()) {
            "v4", "4", "ipv4" -> "ipv4"
            "v6", "6", "ipv6" -> "ipv6"
            "both", "dual" -> "both"
            "auto", "" -> "auto"
            else -> ip.orEmpty().trim().lowercase()
        }

        /**
         * One or more SNIs (comma/semicolon/space separated, URLs and ports tolerated)
         * normalized to a lowercase comma list without duplicates or trailing dots.
         */
        fun normalizeSni(raw: String?): String {
            if (raw.isNullOrBlank()) return ""
            return raw.split(',', ';', ' ', '\n', '\t')
                .map { part ->
                    part.trim()
                        .substringAfter("://")
                        .substringBefore('/')
                        .substringBefore(':')
                        .removePrefix("*.")
                        .trim('.')
                        .lowercase()
                }
                .filter { it.isNotEmpty() }
                .distinct()
                .joinToString(",")
        }

        /** extraParams as ordered key=value pairs; values may contain '='. */
        fun extraPairs(raw: String?): List<Pair<String, String>> {
            if (raw.isNullOrBlank()) return emptyList()
            return raw.split('&', '\n').map { it.trim() }.filter { it.isNotEmpty() }
                .map { it.substringBefore('=').trim() to it.substringAfter('=', "").trim() }
                .filter { it.first.isNotEmpty() }
        }
    }
}
