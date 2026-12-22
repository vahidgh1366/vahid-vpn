package io.github.m4hdisa.bridge

import org.json.JSONArray
import org.json.JSONException
import org.json.JSONObject
import java.net.URLDecoder

/**
 * Links only Xray can run (xhttp, VLESS Encryption, TCP HTTP camouflage, fragmenting), the same
 * way as `xray.ts` in the Windows app. sing-box stays in charge of the VPN, routing and DNS;
 * those servers run in a separate Xray process, and sing-box reaches each one through a local
 * SOCKS port:
 *   app -> VPN -> sing-box (rules) -> socks 127.0.0.1 -> Xray -> VPN server
 */
object Xray {
    /** The proxy chain's first hop inside Xray: Firefox VPN (Arman) on its local SOCKS port. */
    const val CHAIN_TAG = "vahid-chain"

    class XrayLinkException(message: String) : Exception(message)

    private fun truthy(v: String?) = v == "1" || v == "true"

    private fun list(v: String?): JSONArray? = v?.split(',')?.map { it.trim() }?.filter { it.isNotEmpty() }?.takeIf { it.isNotEmpty() }?.let { JSONArray(it) }

    private fun JSONObject.putIf(key: String, value: Any?): JSONObject {
        if (value != null && value != "") put(key, value)
        return this
    }

    private class Params(val get: (String) -> String?) {
        fun of(key: String): String? = get(key)?.takeIf { it.isNotEmpty() }
    }

    private fun buildStream(
        type: String?,
        security: String?,
        sni: String?,
        fp: String?,
        alpn: String?,
        insecure: Boolean,
        pbk: String?,
        sid: String?,
        spx: String?,
        pqv: String?,
        host: String?,
        path: String?,
        mode: String?,
        extra: String?,
        serviceName: String?,
        authority: String?,
        headerType: String?,
        seed: String?,
        cipherSuites: String? = null,
        curvePreferences: String? = null,
        sessionResumption: Boolean = false,
        ech: String? = null,
        verifyPeerCertByName: String? = null,
        pinnedCA256: String? = null,
        echOutbound: String? = null,
        dialMode: String? = null,
        tcpUserTimeout: String? = null,
        targetStrategy: String? = null,
    ): JSONObject {
        val stream = JSONObject()
        when (val t = (type ?: "raw").lowercase()) {
            "raw", "tcp", "" -> {
                stream.put("method", "raw")
                if ((headerType ?: "").lowercase() == "http") {
                    val request = JSONObject().put("path", list(path) ?: JSONArray().put("/"))
                    list(host)?.let { request.put("headers", JSONObject().put("Host", it)) }
                    stream.put("rawSettings", JSONObject().put("header", JSONObject().put("type", "http").put("request", request)))
                }
            }
            "xhttp", "splithttp" -> {
                stream.put("method", "xhttp")
                val xhttp = JSONObject().putIf("host", host).put("path", path ?: "/").put("mode", mode ?: "auto")
                // A malformed "extra" is left out; the basic settings still work.
                extra?.let { runCatching { xhttp.put("extra", JSONObject(it)) } }
                stream.put("xhttpSettings", xhttp)
            }
            "ws", "websocket" -> {
                stream.put("method", "websocket")
                val ws = JSONObject().putIf("host", host)
                var wsPath = path ?: "/"
                Regex("[?&]ed=(\\d+)").find(wsPath)?.let { match ->
                    ws.put("maxEarlyData", match.groupValues[1].toInt())
                    ws.put("earlyDataHeaderName", "Sec-WebSocket-Protocol")
                    wsPath = wsPath.replace(match.value, "").removeSuffix("?").ifEmpty { "/" }
                }
                ws.put("path", wsPath)
                // Current Xray: independent wsSettings.host is the HTTP Host;
                // headers.Host is deprecated (phone log 0.12.7) and must not be emitted.
                stream.put("wsSettings", ws)
            }
            "httpupgrade" -> {
                stream.put("method", "httpupgrade")
                stream.put("httpupgradeSettings", JSONObject().put("path", path ?: "/").putIf("host", host))
            }
            "grpc" -> {
                stream.put("method", "grpc")
                stream.put(
                    "grpcSettings",
                    JSONObject().putIf("serviceName", serviceName ?: path).putIf("authority", authority).also { if (mode == "multi") it.put("multiMode", true) },
                )
            }
            "http", "h2" -> {
                stream.put("method", "http")
                stream.put("httpSettings", JSONObject().putIf("host", list(host)).put("path", path ?: "/"))
            }
            "masque" -> {
                stream.put("method", "masque")
                stream.put("masqueSettings", JSONObject().putIf("host", host).putIf("path", path))
            }
            "kcp", "mkcp" -> {
                stream.put("method", "mkcp")
                stream.put("kcpSettings", JSONObject().putIf("seed", seed))
            }
            else -> throw XrayLinkException("Transport \"$t\" is not supported")
        }
        when ((security ?: "none").lowercase()) {
            "tls" -> {
                stream.put("security", "tls")
                stream.put(
                    "tlsSettings",
                    JSONObject()
                        .putIf("serverName", sni ?: host)
                        .put("fingerprint", fp ?: "chrome")
                        .putIf("alpn", list(alpn))
                        // PattNG advanced TLS: cs/cp/esr in share links.
                        .putIf("cipherSuites", cipherSuites)
                        .putIf("curvePreferences", list(curvePreferences))
                        .also {
                            if (insecure) it.put("allowInsecure", true)
                            if (sessionResumption) it.put("enableSessionResumption", true)
                            // ECH: preserve a supplied echConfigList verbatim.
                            ech?.takeIf { v -> v.length > 8 }?.let { v -> it.put("echConfigList", v) }
                            verifyPeerCertByName?.takeIf { v -> v.isNotEmpty() }?.let { v -> it.put("verifyPeerCertByName", v) }
                            pinnedCA256?.takeIf { v -> v.isNotEmpty() }?.let { v -> it.put("pinnedPeerCertSha256", v) }
                            echOutbound?.takeIf { v -> v.isNotEmpty() }?.let { v ->
                                runCatching { it.put("echOutbound", JSONObject(v)) }.getOrElse { _ -> it.put("echOutbound", v) }
                            }
                        },
                )
            }
            "reality" -> {
                val method = stream.optString("method").lowercase()
                if (method !in setOf("raw", "xhttp", "grpc")) {
                    throw XrayLinkException("کانفیگ نامعتبر است: REALITY با انتقال ${method.ifEmpty { "نامشخص" }} کار نمی‌کند؛ فقط RAW، XHTTP یا gRPC پشتیبانی می‌شود")
                }
                if (pbk == null) throw XrayLinkException("The REALITY link is missing pbk (public key)")
                stream.put("security", "reality")
                stream.put(
                    "realitySettings",
                    JSONObject()
                        .putIf("serverName", sni)
                        // REALITY needs uTLS, so Xray's "unsafe" (plain Go TLS) is not allowed here.
                        .put("fingerprint", fp?.takeIf { it != "unsafe" } ?: "chrome")
                        .put("password", pbk)
                        .putIf("shortId", sid)
                        .putIf("spiderX", spx)
                        .putIf("mldsa65Verify", pqv),
                )
            }
        }
        val sockopt = JSONObject()
        dialMode?.takeIf { it.isNotEmpty() && it != "default" }?.let { sockopt.put("dialMode", it) }
        tcpUserTimeout?.toIntOrNull()?.let { sockopt.put("tcpUserTimeout", it) }
        targetStrategy?.takeIf { it.isNotEmpty() && it != "default" }?.let { sockopt.put("domainStrategy", it) }
        if (sockopt.length() > 0) stream.put("sockopt", sockopt)
        return stream
    }

    fun finalMask(raw: String?, fragmentPackets: String? = null, fragmentLength: String? = null, fragmentDelay: String? = null): JSONObject? {
        raw?.takeIf { it.isNotEmpty() }?.let { return JSONObject(it) }
        if (fragmentPackets.isNullOrEmpty() && fragmentLength.isNullOrEmpty() && fragmentDelay.isNullOrEmpty()) return null
        // Current Xray finalmask fragment settings are plural arrays
        // (lengths/delays); the singular length/delay form is rejected/ignored
        // by the bundled core, which left the ClientHello unfragmented.
        val settings = JSONObject()
            .put("packets", fragmentPackets?.takeIf { it.isNotEmpty() } ?: "tlshello")
            .put("lengths", JSONArray().put(fragmentLength?.takeIf { it.isNotEmpty() } ?: "10-20"))
            .put("delays", JSONArray().put(fragmentDelay?.takeIf { it.isNotEmpty() } ?: "10-20"))
        return JSONObject().put("tcp", JSONArray().put(JSONObject().put("type", "fragment").put("settings", settings)))
    }

    fun mux(enabled: Boolean, concurrency: String? = null, xudpConcurrency: String? = null, xudpProxyUDP443: String? = null): JSONObject? {
        if (!enabled) return null
        return JSONObject().put("enabled", true)
            .put("concurrency", concurrency?.toIntOrNull() ?: 8)
            .put("xudpConcurrency", xudpConcurrency?.toIntOrNull() ?: 16)
            .putIf("xudpProxyUDP443", xudpProxyUDP443)
    }

    private fun JSONObject.withMux(p: Params): JSONObject {
        mux(truthy(p.of("mux")), p.of("muxConcurrency"), p.of("xudpConcurrency"), p.of("xudpProxyUDP443"))?.let { put("mux", it) }
        return this
    }

    private fun streamFromParams(p: Params, defaultSecurity: String? = null): JSONObject {
        val stream = buildStream(
            type = p.of("type"),
            security = p.get("security") ?: defaultSecurity,
            sni = p.of("sni") ?: p.of("peer"),
            fp = p.of("fp"),
            alpn = p.of("alpn"),
            insecure = truthy(p.of("allowInsecure")) || truthy(p.of("insecure")),
            pbk = p.of("pbk"),
            sid = p.of("sid"),
            spx = p.of("spx"),
            pqv = p.of("pqv"),
            host = p.of("host"),
            path = p.of("path"),
            mode = p.of("mode"),
            extra = p.of("extra"),
            serviceName = p.of("serviceName"),
            authority = p.of("authority"),
            headerType = p.of("headerType"),
            seed = p.of("seed"),
            ech = p.of("echConfigList") ?: p.of("ech"),
            verifyPeerCertByName = p.of("vcn"), pinnedCA256 = p.of("pcs"), echOutbound = p.of("echOutbound"),
            dialMode = p.of("dialMode"), tcpUserTimeout = p.of("tut"), targetStrategy = p.of("targetStrategy"),
            cipherSuites = p.of("cs"),
            curvePreferences = p.of("cp"),
            sessionResumption = p.of("esr") == "1",
        )
        // Xray's own share links carry finalmask as JSON in "fm"; manual fragment fields build one.
        try {
            finalMask(p.of("fm"), p.of("fragmentPackets"), p.of("fragmentLength"), p.of("fragmentDelay"))
                ?.let { stream.put("finalmask", it) }
        } catch (_: JSONException) {
            throw XrayLinkException("finalmask is not valid JSON")
        }
        return stream
    }

    private class UrlParts(val user: String, val pass: String, val host: String, val port: Int, val params: Params)

    private fun urlParts(link: String): UrlParts {
        val rest = link.substringAfter("://").substringBefore('#')
        val query = rest.substringAfter('?', "")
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
        val port = if (portText.isEmpty()) 443 else portText.toIntOrNull()?.takeIf { it in 1..65535 } ?: throw XrayLinkException("The link has an invalid port")
        if (host.isEmpty()) throw XrayLinkException("The link is missing the server address")
        val params = query.split('&').filter { it.isNotEmpty() }.associate { decode(it.substringBefore('='), true) to decode(it.substringAfter('=', ""), true) }
        return UrlParts(decode(userInfo.substringBefore(':'), false), decode(userInfo.substringAfter(':', ""), false), host.lowercase(), port, Params { params[it] })
    }

    private fun decode(text: String, plusIsSpace: Boolean): String = try {
        URLDecoder.decode(if (plusIsSpace) text else text.replace("+", "%2B"), "UTF-8")
    } catch (_: IllegalArgumentException) {
        text
    }

    /** A share link as an Xray outbound (without a tag). Throws if Xray can't run it. */
    fun outbound(link: String): JSONObject {
        val text = link.trim()
        return when (val scheme = text.substringBefore("://", "").lowercase()) {
            "vless" -> {
                val u = urlParts(text)
                if (u.user.isEmpty()) throw XrayLinkException("The VLESS link is missing the UUID")
                JSONObject()
                    .put("protocol", "vless")
                    .put(
                        "settings",
                        JSONObject().put("address", u.host).put("port", u.port).put("id", u.user)
                            .put("encryption", u.params.of("encryption") ?: "none")
                            .putIf("flow", u.params.of("flow")),
                    )
                    .put("streamSettings", streamFromParams(u.params)).withMux(u.params)
            }
            "trojan" -> {
                val u = urlParts(text)
                if (u.user.isEmpty()) throw XrayLinkException("The Trojan link is missing the password")
                JSONObject()
                    .put("protocol", "trojan")
                    .put("settings", JSONObject().put("address", u.host).put("port", u.port).put("password", u.user))
                    .put("streamSettings", streamFromParams(u.params, defaultSecurity = "tls")).withMux(u.params)
            }
            "vmess" -> {
                val j = try {
                    JSONObject(Base64Text.decode(text.substringAfter("://")))
                } catch (_: Exception) {
                    throw XrayLinkException("The VMess link is not valid base64 JSON")
                }
                fun s(key: String): String? = if (j.isNull(key)) null else j.opt(key)?.toString()?.takeIf { it.isNotEmpty() }
                val address = s("add") ?: throw XrayLinkException("The VMess link is missing the address")
                val id = s("id") ?: throw XrayLinkException("The VMess link is missing the id")
                JSONObject()
                    .put("protocol", "vmess")
                    .put(
                        "settings",
                        JSONObject().put("address", address.lowercase()).put("port", s("port")?.toIntOrNull() ?: 443).put("id", id).put("security", s("scy") ?: "auto"),
                    )
                    .put(
                        "streamSettings",
                        buildStream(
                            type = s("net"), security = s("tls"), sni = s("sni"), fp = s("fp"), alpn = s("alpn"),
                            insecure = false, pbk = null, sid = null, spx = null, pqv = null,
                            host = s("host"), path = s("path"), mode = s("mode"), extra = null,
                            serviceName = s("path"), authority = null, headerType = s("type"), seed = null,
                            cipherSuites = s("cs"), curvePreferences = s("cp"), sessionResumption = s("esr") == "1",
                        ).also { stream ->
                            finalMask(s("fm"), s("fragmentPackets"), s("fragmentLength"), s("fragmentDelay"))
                                ?.let { stream.put("finalmask", it) }
                        },
                    ).also { outbound ->
                        mux(s("mux") == "1", s("muxConcurrency"), s("xudpConcurrency"))?.let { outbound.put("mux", it) }
                    }
            }

            "ss" -> {
                val u = urlParts(text)
                val decoded = runCatching { Base64Text.decode(u.user) }.getOrDefault(u.user)
                val method = decoded.substringBefore(':')
                val password = decoded.substringAfter(':', "")
                if (method.isEmpty() || password.isEmpty()) throw XrayLinkException("The Shadowsocks link is missing method or password")
                JSONObject().put("protocol", "shadowsocks")
                    .put("settings", JSONObject().put("address", u.host).put("port", u.port).put("method", method).put("password", password))
                    .put("streamSettings", streamFromParams(u.params, defaultSecurity = "none")).withMux(u.params)
            }
            "socks", "socks4", "socks5" -> {
                val u = urlParts(text)
                var user = u.user
                var pass = u.pass
                if (pass.isEmpty() && user.isNotEmpty()) {
                    runCatching { Base64Text.decode(user) }.getOrNull()?.takeIf { ':' in it }?.let {
                        user = it.substringBefore(':'); pass = it.substringAfter(':')
                    }
                }
                JSONObject().put("protocol", "socks")
                    .put("settings", JSONObject().put("address", u.host).put("port", u.port)
                        .putIf("user", user).putIf("pass", pass))
                    .put("streamSettings", streamFromParams(u.params, defaultSecurity = "none")).withMux(u.params)
            }
            "http", "https" -> {
                val u = urlParts(text)
                val settings = JSONObject().put("address", u.host).put("port", u.port)
                    .putIf("user", u.user).putIf("pass", u.pass)
                u.params.of("headers")?.let { raw ->
                    runCatching { settings.put("headers", JSONObject(raw)) }
                        .onFailure { throw XrayLinkException("HTTP headers must be a JSON object") }
                }
                JSONObject().put("protocol", "http").put("settings", settings)
                    .put("streamSettings", streamFromParams(u.params, defaultSecurity = if (scheme == "https") "tls" else "none"))
                    .withMux(u.params)
            }
            "wireguard" -> {
                val u = urlParts(text)
                val publicKey = u.params.of("publickey") ?: u.params.of("publicKey")
                    ?: throw XrayLinkException("The WireGuard link is missing publickey")
                val peer = JSONObject().put("endpoint", "${u.host}:${u.port}").put("publicKey", publicKey)
                    .put("allowedIPs", list(u.params.of("allowedips") ?: u.params.of("allowed_ips")) ?: JSONArray().put("0.0.0.0/0").put("::/0"))
                (u.params.of("presharedkey") ?: u.params.of("preSharedKey"))?.let { peer.put("preSharedKey", it) }
                u.params.of("persistentkeepalive")?.toIntOrNull()?.let { peer.put("keepAlive", it) }
                val settings = JSONObject().put("secretKey", u.user)
                    .put("address", list(u.params.of("address")) ?: JSONArray().put("172.16.0.2/32"))
                    .put("peers", JSONArray().put(peer))
                u.params.of("mtu")?.toIntOrNull()?.let { settings.put("mtu", it) }
                list(u.params.of("reserved"))?.let { values ->
                    val reserved = JSONArray()
                    for (i in 0 until values.length()) values.optString(i).toIntOrNull()?.let { reserved.put(it) }
                    if (reserved.length() > 0) settings.put("reserved", reserved)
                }
                JSONObject().put("protocol", "wireguard").put("settings", settings)
                    .put("streamSettings", streamFromParams(u.params, defaultSecurity = "none")).withMux(u.params)
            }
            "masque" -> {
                val u = urlParts(text)
                val settings = JSONObject().put("address", u.host).put("port", u.port)
                list(u.params.of("dns"))?.let { settings.put("remoteDNS", it) }
                u.params.of("username")?.let { settings.put("user", it) }
                u.params.of("password")?.let { settings.put("pass", it) }
                val stream = streamFromParams(u.params, defaultSecurity = "tls")
                stream.put("method", "masque")
                val masque = JSONObject().putIf("host", u.params.of("host")).putIf("path", u.params.of("path"))
                u.params.of("headers")?.let { raw ->
                    runCatching { masque.put("headers", JSONObject(raw)) }
                        .onFailure { throw XrayLinkException("MASQUE headers must be a JSON object") }
                }
                val privateKey = u.user
                val publicKey = u.params.of("publickey") ?: u.params.of("publicKey")
                if (privateKey.isNotEmpty() || !publicKey.isNullOrEmpty()) {
                    if (privateKey.isEmpty() || publicKey.isNullOrEmpty()) {
                        throw XrayLinkException("WARP MASQUE needs both private and public keys")
                    }
                    masque.put("warp", JSONObject().put("privateKey", privateKey).put("publicKey", publicKey)
                        .put("address", list(u.params.of("address")) ?: JSONArray().put("172.16.0.2/32").put("2606:4700:110::2/128")))
                }
                stream.put("masqueSettings", masque)
                JSONObject().put("protocol", "masque").put("settings", settings)
                    .put("streamSettings", stream).withMux(u.params)
            }
            else -> throw XrayLinkException("$scheme:// links are not handled by the Xray core in Bridge")
        }
    }

    /** Persian reason this outbound would stop the whole Xray process, or null when valid. */
    fun validationError(o: JSONObject): String? {
        val protocol = o.optString("protocol").lowercase()
        if (protocol.isEmpty()) return "پروتکل خروجی Xray مشخص نیست"
        val stream = o.optJSONObject("streamSettings") ?: return null
        val method = stream.optString("method").lowercase().ifEmpty { "raw" }
        val security = stream.optString("security").lowercase()
        if (security == "reality") {
            if (method !in setOf("raw", "xhttp", "grpc")) {
                return "REALITY با انتقال $method کار نمی‌کند؛ فقط RAW، XHTTP یا gRPC پشتیبانی می‌شود"
            }
            val reality = stream.optJSONObject("realitySettings")
            if (reality == null || reality.optString("password").isEmpty()) return "کلید عمومی REALITY (pbk) وجود ندارد"
        }
        if (method !in setOf("raw", "xhttp", "websocket", "ws", "httpupgrade", "grpc", "http", "masque", "mkcp", "kcp")) {
            return "انتقال $method در Xray پشتیبانی نمی‌شود"
        }
        return null
    }

    /** The VPN server an Xray outbound connects to. */
    fun server(o: JSONObject): Pair<String, Int> {
        val s = o.optJSONObject("settings") ?: JSONObject()
        val address = s.optString("address")
        if (address.isNotEmpty()) return address to s.optInt("port")
        val endpoint = s.optJSONArray("peers")?.optJSONObject(0)?.optString("endpoint").orEmpty()
        val host = endpoint.substringBeforeLast(':').trim('[', ']')
        val port = endpoint.substringAfterLast(':', "").toIntOrNull() ?: 0
        return host to port
    }

    /** Dials the resolved IP and keeps the server's name for TLS and the HTTP Host. */
    fun withServerIp(o: JSONObject, ip: String): JSONObject {
        val host = server(o).first
        if (host.isEmpty() || host == ip) return o
        val out = JSONObject(o.toString())
        out.getJSONObject("settings").put("address", ip)
        val stream = out.optJSONObject("streamSettings") ?: JSONObject().also { out.put("streamSettings", it) }
        if (stream.optString("security") == "tls") {
            val tls = stream.optJSONObject("tlsSettings") ?: JSONObject().also { stream.put("tlsSettings", it) }
            if (!tls.has("serverName")) tls.put("serverName", host)
        }
        keepHost(stream, host)
        return out
    }

    /** Keeps the server's name in the HTTP Host of ws / httpupgrade / xhttp once Xray dials another address. */
    private fun keepHost(stream: JSONObject, host: String) {
        for (key in listOf("wsSettings", "httpupgradeSettings", "xhttpSettings")) {
            val settings = stream.optJSONObject(key) ?: continue
            if (settings.optString("host").isEmpty()) settings.put("host", host)
            if (key == "wsSettings") settings.optJSONObject("headers")?.remove("Host")
        }
    }

    /**
     * Plain VLESS / Trojan: no TLS, no REALITY and no VLESS Encryption. Xray 26 only dials these to
     * a private address, so they go through a local relay inside the same Xray. The traffic is the
     * same; only the hop to the server changes.
     */
    fun needsRelay(o: JSONObject): Boolean {
        if (o.optJSONObject("streamSettings")?.optString("security").orEmpty().isNotEmpty()) return false
        return when (o.optString("protocol")) {
            "vless" -> (o.optJSONObject("settings")?.optString("encryption") ?: "none").ifEmpty { "none" } == "none"
            "trojan" -> true
            else -> false
        }
    }

    /** One server for the Xray process: the local SOCKS port sing-box reaches it on, and its relay port if it needs one. */
    class Entry(val port: Int, val outbound: JSONObject, val relayPort: Int? = null, val dialerPort: Int? = null, val aetherPort: Int? = null, val exitFinalMask: String? = null, val exitDomainStrategy: String? = null, val dialMode: String? = null, val tcpUserTimeout: Int? = null)

    /**
     * One local SOCKS port per server, with a password so other apps on the phone can't use it;
     * each port is routed to its own outbound. Xray's own connections leave outside the VPN,
     * because Bridge itself is left out of it.
     */
    fun config(entries: List<Entry>, user: String, secret: String, logLevel: String = "warning", chainPort: Int? = null, dialerAuth: LocalAccess? = null): JSONObject {
        val inbounds = JSONArray()
        val outbounds = JSONArray()
        val rules = JSONArray()
        // Proxy chain: every personal server is dialed through Firefox VPN (Arman) first, so the
        // exit address stays the personal server's.
        if (chainPort != null) {
            outbounds.put(
                JSONObject().put("tag", CHAIN_TAG).put("protocol", "socks")
                    .put("settings", JSONObject().put("address", "127.0.0.1").put("port", chainPort)),
            )
        }
        fun chained(o: JSONObject, entryIndex: Int = -1, dialerPort: Int? = null): JSONObject {
            // A proxy-chain step dials through the previous member (a sing-box SOCKS inbound);
            // that takes precedence over the free-way chain for this entry.
            val tag = when {
                dialerPort != null -> {
                    val dialerTag = "dialer-$entryIndex"
                    val settings = JSONObject().put("address", "127.0.0.1").put("port", dialerPort)
                    dialerAuth?.let { settings.put("user", it.user).put("pass", it.secret) }
                    outbounds.put(JSONObject().put("tag", dialerTag).put("protocol", "socks").put("settings", settings))
                    dialerTag
                }
                chainPort != null -> CHAIN_TAG
                else -> return o
            }
            val stream = o.optJSONObject("streamSettings") ?: JSONObject().also { o.put("streamSettings", it) }
            val sockopt = stream.optJSONObject("sockopt") ?: JSONObject().also { stream.put("sockopt", it) }
            sockopt.put("dialerProxy", tag)
            return o
        }
        val validEntries = entries.filter { it.aetherPort != null || validationError(it.outbound) == null }
        validEntries.forEachIndexed { i, e ->
            inbounds.put(
                JSONObject()
                    .put("tag", "in-$i")
                    .put("listen", "127.0.0.1")
                    .put("port", e.port)
                    .put("protocol", "socks")
                    .put("settings", JSONObject().put("auth", "password").put("accounts", JSONArray().put(JSONObject().put("user", user).put("pass", secret))).put("udp", true)),
            )
            rules.put(JSONObject().put("inboundTag", JSONArray().put("in-$i")).put("outboundTag", "out-$i"))
            val o = JSONObject(e.outbound.toString())
            if (e.aetherPort != null) {
                val aetherTag = "aether-exit-$i"
                outbounds.put(JSONObject().put("tag", aetherTag).put("protocol", "socks")
                    .put("settings", JSONObject().put("address", "127.0.0.1").put("port", e.aetherPort)))
                val stream = o.optJSONObject("streamSettings") ?: JSONObject()
                finalMask(e.exitFinalMask)?.let { stream.put("finalmask", it) }
                val sockopt = JSONObject().put("dialerProxy", aetherTag)
                // domainStrategy and dialMode are different settings: the first is Xray's own
                // DNS strategy, the second is the PattNG fork's dial mode (oob.0, Decoy222.…).
                // They are emitted under their own keys, never folded into each other. The
                // bundled official Xray has no dialMode support, so it may ignore that key;
                // the value is preserved in the config either way.
                e.exitDomainStrategy?.takeIf { it.isNotEmpty() && it != "default" }?.let { sockopt.put("domainStrategy", it) }
                e.dialMode?.takeIf { it.isNotEmpty() && it != "default" }?.let { sockopt.put("dialMode", it) }
                e.tcpUserTimeout?.let { sockopt.put("tcpUserTimeout", it) }
                stream.put("sockopt", sockopt)
                outbounds.put(o.put("tag", "out-$i").put("streamSettings", stream))
                return@forEachIndexed
            }
            if (e.relayPort == null) {
                outbounds.put(chained(o, i, e.dialerPort).put("tag", "out-$i"))
                return@forEachIndexed
            }
            val (host, port) = server(o)
            o.getJSONObject("settings").put("address", "127.0.0.1").put("port", e.relayPort)
            keepHost(o.optJSONObject("streamSettings") ?: JSONObject().also { o.put("streamSettings", it) }, host)
            outbounds.put(o.put("tag", "out-$i"))
            inbounds.put(
                JSONObject()
                    .put("tag", "relay-in-$i")
                    .put("listen", "127.0.0.1")
                    .put("port", e.relayPort)
                    .put("protocol", "dokodemo-door")
                    .put("settings", JSONObject().put("address", host).put("port", port).put("network", "tcp,udp")),
            )
            outbounds.put(chained(JSONObject().put("tag", "relay-out-$i").put("protocol", "freedom"), i, e.dialerPort))
            rules.put(JSONObject().put("inboundTag", JSONArray().put("relay-in-$i")).put("outboundTag", "relay-out-$i"))
        }
        // Xray writes its log to its output, which Bridge copies into the connection log.
        return JSONObject()
            // At "info" (the detailed log) every connection is written too.
            .put("log", JSONObject().put("loglevel", logLevel).put("access", if (logLevel == "info" || logLevel == "debug") "" else "none"))
            .put("inbounds", inbounds)
            .put("outbounds", outbounds)
            .put("routing", JSONObject().put("rules", rules))
    }
}
