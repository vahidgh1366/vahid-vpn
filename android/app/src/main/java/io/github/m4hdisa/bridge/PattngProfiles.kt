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
                listOf("cs", "cp", "esr", "fm", "mux", "muxConcurrency", "xudpConcurrency", "fragmentPackets", "fragmentLength", "fragmentDelay")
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
                "esr" to f["esr"].orEmpty(), "fm" to f["fm"].orEmpty(), "mux" to f["mux"].orEmpty(),
                "muxConcurrency" to f["muxConcurrency"].orEmpty(), "xudpConcurrency" to f["xudpConcurrency"].orEmpty(),
            ), name)
            "aether" -> {
                val params = AETHER_KEYS.map { it to f[it].orEmpty() }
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
            val sni = q["sni"].orEmpty().ifEmpty { q["masqueSni"].orEmpty() }
            q["sni"] = sni
            q["masqueSni"] = q["masqueSni"].orEmpty().ifEmpty { sni }
            val ipVersion = q["ipVersion"].orEmpty().ifEmpty { q["ip"].orEmpty() }
            q["ipVersion"] = ipVersion
            q["ip"] = q["ip"].orEmpty().ifEmpty { ipVersion }
            val scan = q["scan"].orEmpty().ifEmpty { q["scanMode"].orEmpty() }
            q["scan"] = scan
            q["scanMode"] = scan
            q["protocol"] = when (q["protocol"]) { "wg-over-masque" -> "wireguard-over-masque"; else -> q["protocol"].orEmpty() }
            q["transport"] = when (q["transport"]) { "h3" -> "http3"; "h2" -> "http2"; "h2-fragment" -> "fragment"; else -> q["transport"].orEmpty() }
            q["ech"] = if (q["ech"] == "1") "true" else "false"
            q["quickReconnect"] = if (q["quickReconnect"] == "0") "false" else "true"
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
            }
        }
        return type to common
    }

    val AETHER_KEYS = listOf(
        "protocol", "transport", "masqueSni", "ech", "scan", "obfuscation", "fingerprint",
        "exitNode", "exitFinalMask", "exitDialMode", "psiphon", "psiphonRegion", "tor",
        "address", "port", "ipVersion", "mtu", "quickReconnect", "noize", "other", "identity",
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
    val protocol: String get() = when (val raw = fields["protocol"].orEmpty().ifEmpty { "masque" }.lowercase()) {
        "wireguard-over-masque" -> "wg-over-masque"
        else -> raw
    }
    val transport: String get() = when (fields["transport"].orEmpty().ifEmpty { "h3" }.lowercase()) {
        "http3" -> "h3"
        "http2" -> "h2"
        "fragment" -> "h2-fragment"
        else -> fields["transport"].orEmpty().ifEmpty { "h3" }.lowercase()
    }
    val address: String get() = fields["address"].orEmpty()
    val port: Int get() = fields["port"]?.toIntOrNull()?.takeIf { it in 1..65535 } ?: 443

    fun validate() {
        require(protocol in setOf("masque", "wireguard", "warp-in-warp", "masque-in-masque", "wg-over-masque")) { "Unknown AETHER protocol" }
        if (protocol in setOf("masque", "masque-in-masque", "wg-over-masque")) {
            require(transport in setOf("h3", "h2", "h2-fragment")) { "Unknown MASQUE transport" }
        }
        (fields["sni"]?.takeIf { it.isNotEmpty() } ?: fields["masqueSni"])?.takeIf { it.isNotEmpty() }?.let {
            require(it.matches(Regex("[A-Za-z0-9.-]+\\.[A-Za-z]{2,}"))) { "Invalid MASQUE SNI" }
        }
        if (address.isNotEmpty()) require(address.matches(Regex("[A-Za-z0-9.:_-]+"))) { "Invalid AETHER address" }
        val psiphon = fields["psiphon"].orEmpty().ifEmpty { "off" }.let { if (it == "reverse") "around" else it }
        val tor = fields["tor"].orEmpty().ifEmpty { "off" }.let { if (it == "reverse") "around" else it }
        require(psiphon in setOf("off", "inside", "around")) { "Unknown Psiphon mode" }
        require(tor in setOf("off", "inside", "around")) { "Unknown Tor mode" }
        require(!(psiphon != "off" && tor != "off" && psiphon == tor)) {
            "Psiphon and Tor can only be combined nested: one inside, one around"
        }
        require(!(psiphon == "around" && protocol in setOf("wireguard", "warp-in-warp"))) {
            "Psiphon around needs a MASQUE-carried protocol"
        }
        require(!(tor == "around" && protocol in setOf("wireguard", "warp-in-warp"))) {
            "Tor around needs a MASQUE-carried protocol"
        }
        fields["exitFinalMask"]?.takeIf { it.isNotEmpty() }?.let { JSONObject(it) }
        val exitNode = fields["exitNode"].orEmpty().ifEmpty { "freedom" }.lowercase()
        require(exitNode in setOf("freedom", "direct")) { "Only the freedom exit-node is available with the bundled cores" }
        val dialMode = fields["exitDialMode"].orEmpty().ifEmpty { "default" }
        require(dialMode in setOf("default", "AsIs", "UseIP", "UseIPv4", "UseIPv6", "UseIPv4v6", "UseIPv6v4", "ForceIP", "ForceIPv4", "ForceIPv6")) { "Unknown exit-node dialMode" }
        val fingerprint = fields["fingerprint"].orEmpty().ifEmpty { "chrome" }.lowercase()
        require(fingerprint in setOf("chrome", "chrome-pq")) { "Aether fingerprint must be Chrome or Chrome PQ" }
        fields["other"]?.takeIf { it.isNotEmpty() }?.let {
            require(it.lines().all { line -> line.isBlank() || line.contains('=') }) { "Other settings must be key=value lines" }
        }
    }

    /**
     * Arguments for the bundled Aether core. Only flags the existing Free WARP path already
     * proves, plus the documented protocol/scan/noize/ech forms, are emitted.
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
        when (fields["ipVersion"].orEmpty().ifEmpty { "auto" }.lowercase()) {
            "ipv4", "v4", "4" -> out += "-4"
            "ipv6", "v6", "6" -> out += "-6"
            "both", "dual", "auto" -> Unit
            else -> throw LinkException("Unknown IP version")
        }
        (fields["sni"]?.takeIf { it.isNotEmpty() } ?: fields["masqueSni"])?.takeIf { it.isNotEmpty() }?.let { out += listOf("--masque-sni", it) }
        if (address.isNotEmpty()) out += listOf("--peer", if (':' in address && address.count { it == ':' } > 1) "[$address]:$port" else "$address:$port")
        val scan = (fields["scanMode"]?.takeIf { it.isNotEmpty() } ?: fields["scan"]).orEmpty().ifEmpty { "balanced" }.lowercase()
        require(scan in setOf("turbo", "balanced", "thorough", "stealth", "verified", "ironclad")) { "Unknown scan mode" }
        out += listOf("--scan", scan)
        val obfuscation = fields["obfuscation"].orEmpty().ifEmpty { "automatic" }.lowercase()
        if (obfuscation !in setOf("automatic", "none", "off")) {
            require(obfuscation in setOf("off", "none", "light", "firewall", "balanced", "gfw", "aggressive")) { "Unknown obfuscation" }
            out += listOf("--noize", obfuscation)
        }
        fields["noize"]?.takeIf { it.isNotEmpty() }?.let { out += listOf("--noize", it) }
        if (fields["fingerprint"]?.lowercase() == "chrome-pq") out += "--tls-chrome-pq"
        fields["mtu"]?.takeIf { it.isNotEmpty() }?.let {
            val mtu = it.toIntOrNull()?.takeIf { value -> value in 576..9000 } ?: throw LinkException("Invalid MTU")
            out += listOf("--mtu", mtu.toString())
        }
        if (fields["quickReconnect"] in setOf("0", "false")) out += "--no-quick-reconnect" else out += "--quick-reconnect"
        out += listOf("--bind", "127.0.0.1:$localPort", "--config", configFile)
        val psiphon = fields["psiphon"].orEmpty().ifEmpty { "off" }.let { if (it == "reverse") "around" else it }
        if (psiphon == "inside") {
            require(!psiphonBin.isNullOrEmpty() && psiphonPort != null) { "Psiphon core is not available" }
            out += listOf("--psiphon", "--psiphon-bin", psiphonBin, "--psiphon-bind", "127.0.0.1:$psiphonPort")
            fields["psiphonRegion"]?.takeIf { it.isNotEmpty() }?.let { out += listOf("--psiphon-region", it) }
        } else if (psiphon == "around") {
            require(!psiphonBin.isNullOrEmpty()) { "Psiphon core is not available" }
            out += listOf("--psiphon-reverse", "--psiphon-bin", psiphonBin)
            fields["psiphonRegion"]?.takeIf { it.isNotEmpty() }?.let { out += listOf("--psiphon-region", it) }
        }
        when (fields["tor"].orEmpty().ifEmpty { "off" }) {
            "inside" -> out += "--tor"
            "around", "reverse" -> out += "--tor-reverse"
        }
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
            require(key.matches(Regex("AETHER_[A-Z0-9_]+"))) { "Other settings keys must be AETHER_* environment variables" }
            env[key] = value
        }
        return env
    }

    val needsExitWrap: Boolean
        get() = !fields["exitFinalMask"].isNullOrEmpty() ||
            fields["exitDialMode"].orEmpty().ifEmpty { "default" } != "default"

    companion object {
        fun fromLink(link: String): AetherProfile {
            val (_, fields) = PattngProfiles.decode(link)
            return AetherProfile(fields).also { it.validate() }
        }
    }
}
