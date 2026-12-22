package io.github.m4hdisa.bridge

import org.json.JSONArray
import org.json.JSONObject

/**
 * Anti-DPI TLS fragmentation, per config with a global default (off).
 *
 * Modes:
 * - off: nothing changes.
 * - record: split the ClientHello into several TLS records. sing-box runs it as
 *   tls.record_fragment (the 1.14 name for tls_record_fragment); on an Xray-only
 *   config it becomes Xray's finalmask fragment, which is the closest Xray has.
 * - tcp: split the ClientHello into TCP segments. sing-box tls.fragment
 *   (tls_fragment); Xray finalmask fragment on Xray-only configs.
 * - xray: force the config through Xray with its manual fragment settings
 *   (packets/length/delay from Core settings), even when sing-box could run it.
 *
 * Only TLS-carrying outbounds are touched; a config without TLS is left alone
 * rather than pretending fragmentation happened.
 */
object AntiDpi {
    val MODES = listOf("off", "record", "record-safe", "record-mild", "tcp", "xray")
    val AUTO_MATRIX = listOf("off", "record", "record-safe", "record-mild", "tcp")

    fun canonical(mode: String?): String = when (mode.orEmpty().trim().lowercase()) {
        "", "off", "none", "no" -> "off"
        "record", "tls-record", "record-fragment", "tls_record_fragment", "pattng" -> "record"
        "record-safe", "safe" -> "record-safe"
        "record-mild", "mild" -> "record-mild"
        "tcp", "tls", "fragment", "tls_fragment", "segment" -> "tcp"
        "xray", "xray-manual", "manual" -> "xray"
        else -> mode.orEmpty().trim().lowercase()
    }

    /** Per-config value wins; empty per-config means "use the global default". */
    fun effective(perConfig: String?, global: String?): String {
        val own = perConfig.orEmpty().trim()
        return canonical(if (own.isNotEmpty()) own else global)
    }

    /** The antiDpi a link carries, if any (query param, or the VMess JSON field). */
    fun perConfigOf(link: String): String {
        val scheme = link.trim().substringBefore("://", "").lowercase()
        if (scheme == "vmess") {
            return runCatching {
                JSONObject(Base64Text.decode(link.substringAfter("://"))).optString("antiDpi")
            }.getOrDefault("")
        }
        return PattngProfiles.query(link)["antiDpi"].orEmpty()
    }

    /** Applies record/tcp to a sing-box outbound's tls block. False when it has no TLS. */
    fun applyToSingBox(outbound: JSONObject, mode: String): Boolean {
        val tls = outbound.optJSONObject("tls") ?: return false
        if (!tls.optBoolean("enabled", true)) return false
        when (canonical(mode)) {
            "record", "record-safe", "record-mild" -> {
                tls.remove("fragment")
                tls.put("record_fragment", true)
            }
            "tcp" -> {
                tls.remove("record_fragment")
                tls.put("fragment", true)
            }
            else -> return false
        }
        return true
    }

    /**
     * Applies any mode to an Xray outbound as finalmask fragment, using the manual
     * packets/length/delay. An existing finalmask (the config's own) is kept.
     * False when the outbound carries no TLS/REALITY stream to fragment.
     */
    fun applyToXray(outbound: JSONObject, mode: String, core: CoreSettings): Boolean {
        val canonicalMode = canonical(mode)
        if (canonicalMode == "off") return false
        val stream = outbound.optJSONObject("streamSettings") ?: return false
        val security = stream.optString("security").lowercase()
        if (security != "tls" && security != "reality" && security != "xtls") return false
        // Presets must split inside the SNI: 100-200 byte chunks (the old manual
        // default) leave the server name intact in the first chunk, so DPI still
        // throttled the upload. record/tcp therefore use small first fragments;
        // xray mode keeps the user's manual packets/length/delay.
        fun mask(packets: String, lengths: List<String>, delays: List<String>, maxSplit: String? = null) =
            JSONObject().put("type", "fragment").put("settings", JSONObject()
                .put("packets", packets).put("lengths", JSONArray(lengths)).put("delays", JSONArray(delays))
                .also { if (maxSplit != null) it.put("maxSplit", maxSplit) })
        // Phone test 0.12.4: small delayed TCP fragments changed nothing (DPI
        // reassembles). Record mode is true TLS-record fragmentation in ONE
        // segment (delays 0): empty record + 104 + 1-byte records, plus the
        // reported PattNG second mask splitting the first write 114/1.
        val masks = when (canonicalMode) {
            // 0.12.7 phone test: empty/1-byte records and 10-30B TCP pieces
            // broke the WS handshake (EOF, no exit), while 100-200B reached
            // the exit. Keep every preset handshake-safe: one mask, pieces
            // >=40B, small delays; modes differ in piece size/split count.
            "record" -> listOf(mask("tlshello", listOf("90-110"), listOf("5-10"), "2-3"))
            "record-safe" -> listOf(mask("tlshello", listOf("120-160"), listOf("5-10"), "2-2"))
            "record-mild" -> listOf(mask("tlshello", listOf("100-200"), listOf("0"), "3-6"))
            "tcp" -> listOf(mask("tlshello", listOf("40-80"), listOf("5-10"), "2-4"))
            else -> listOf(mask(
                core.fragmentPackets.ifEmpty { "tlshello" },
                listOf(core.fragmentLength.ifEmpty { "10-20" }),
                listOf(core.fragmentDelay.ifEmpty { "10-20" }),
            ))
        }
        // IPv4 upload is throttled on every operator/CDN protocol while
        // IPv6 only works unrestricted on Hamrah: force IPv4 dial for all
        // TLS transports under anti-DPI, drop mux, WS needs HTTP/1.1 ALPN.
        if (stream.optString("method") in setOf("websocket", "httpupgrade")) {
            stream.optJSONObject("tlsSettings")?.put("alpn", JSONArray(listOf("http/1.1")))
        }
        outbound.remove("mux")
        val sockopt = stream.optJSONObject("sockopt") ?: JSONObject().also { stream.put("sockopt", it) }
        sockopt.put("domainStrategy", "ForceIPv4")
        // Keep the config's other masks, but replace any existing fragment mask:
        // an explicit anti-DPI mode must not silently keep a weaker fragment.
        val existing = stream.optJSONObject("finalmask") ?: JSONObject()
        val tcp = existing.optJSONArray("tcp") ?: JSONArray()
        val kept = JSONArray()
        for (i in 0 until tcp.length()) {
            val item = tcp.optJSONObject(i) ?: continue
            if (!item.optString("type").equals("fragment", ignoreCase = true)) kept.put(item)
        }
        masks.forEach { kept.put(it) }
        existing.put("tcp", kept)
        stream.put("finalmask", existing)
        return true
    }

    /** True when a sing-box outbound uses REALITY, where upstream sing-box ignores tls fragment/record_fragment. */
    fun isReality(outbound: JSONObject): Boolean =
        outbound.optJSONObject("tls")?.optJSONObject("reality")?.optBoolean("enabled", false) == true

    /** WS+TLS (the Cloudflare CDN case): sing-box record/tcp fragmentation has no
     * size/delay control and did not restore throttled IPv4 upload in phone tests,
     * so these run through Xray finalmask with small delayed fragments instead. */
    fun isWebSocket(outbound: JSONObject): Boolean =
        outbound.optJSONObject("transport")?.optString("type")?.lowercase() in setOf("ws", "websocket")

    enum class Rollback { Keep, RollBack }

    /**
     * Auto-rollback decision for a connection that never carried traffic: with
     * anti-DPI on and [misses] failed health checks in a row and no success yet,
     * fragmentation is the prime suspect, so it is rolled back once and the
     * connection retried without it. A connection that worked even once keeps it.
     */
    fun rollbackDecision(mode: String, misses: Int, everSucceeded: Boolean, alreadyRolledBack: Boolean): Rollback =
        if (canonical(mode) != "off" && !everSucceeded && !alreadyRolledBack && misses >= ROLLBACK_MISSES) {
            Rollback.RollBack
        } else {
            Rollback.Keep
        }

    const val ROLLBACK_MISSES = 5
}
