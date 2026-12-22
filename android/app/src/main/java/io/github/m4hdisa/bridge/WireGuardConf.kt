package io.github.m4hdisa.bridge

import java.net.URLEncoder

/**
 * A corporate WireGuard .conf ([Interface]/[Peer], as IT departments hand out)
 * turned into the wireguard:// link the rest of the app stores, so it can be
 * selected, edited and put in a Proxy Chain like every other config.
 *
 * Split-tunnel AllowedIPs, DNS, MTU, PersistentKeepalive and PresharedKey are
 * preserved. Several [Peer] sections become several configs (one peer each,
 * which is what a share link can carry).
 */
object WireGuardConf {
    data class Parsed(val name: String, val link: String, val allowedIps: String, val dns: String, val endpoint: String)

    fun isConf(text: String): Boolean =
        text.contains("[Interface]", ignoreCase = true) && text.contains("[Peer]", ignoreCase = true)

    /** Every peer in the file as a config; Persian errors, since the import dialog shows them. */
    fun parse(text: String, fallbackName: String = "WireGuard"): List<Parsed> {
        var iface: MutableMap<String, String>? = null
        val peers = mutableListOf<MutableMap<String, String>>()
        var current: MutableMap<String, String>? = null
        var nameHint = ""
        for (raw in text.lines()) {
            val line = raw.trim()
            if (line.isEmpty()) continue
            if (line.startsWith("#") || line.startsWith(";")) {
                // Some generators name the tunnel in a leading comment: "# Name = Office"
                val comment = line.trimStart('#', ';').trim()
                if (nameHint.isEmpty() && comment.contains('=')) {
                    val key = comment.substringBefore('=').trim().lowercase()
                    if (key in setOf("name", "نام")) nameHint = comment.substringAfter('=').trim()
                }
                continue
            }
            if (line.startsWith("[") && line.endsWith("]")) {
                current = when (line.trim('[', ']').trim().lowercase()) {
                    "interface" -> linkedMapOf<String, String>().also { iface = it }
                    "peer" -> linkedMapOf<String, String>().also { peers += it }
                    else -> linkedMapOf()
                }
                continue
            }
            val target = current ?: continue
            if ('=' !in line) continue
            val key = line.substringBefore('=').trim().lowercase()
            // Inline comments after a value; keys and addresses never contain # or ;
            val value = line.substringAfter('=').substringBefore('#').substringBefore(';').trim()
            if (value.isEmpty()) continue
            // Address/DNS/AllowedIPs may repeat or be comma lists: keep them all.
            val previous = target[key]
            target[key] = if (previous.isNullOrEmpty()) value else "$previous,$value"
        }
        val ifaceMap = iface ?: throw LinkException("فایل WireGuard بخش [Interface] ندارد")
        if (peers.isEmpty()) throw LinkException("فایل WireGuard بخش [Peer] ندارد")
        val privateKey = ifaceMap["privatekey"]?.takeIf { it.isNotEmpty() }
            ?: throw LinkException("فایل WireGuard کلید خصوصی (PrivateKey) ندارد")
        requireKey(privateKey, "کلید خصوصی (PrivateKey)")
        val localAddress = normalizeList(ifaceMap["address"]).ifEmpty { "172.16.0.2/32" }
        val baseName = nameHint.ifEmpty { fallbackName.ifEmpty { "WireGuard" } }
        return peers.mapIndexed { index, peer ->
            val publicKey = peer["publickey"]?.takeIf { it.isNotEmpty() }
                ?: throw LinkException("همتای WireGuard کلید عمومی (PublicKey) ندارد")
            requireKey(publicKey, "کلید عمومی (PublicKey)")
            peer["presharedkey"]?.let { requireKey(it, "کلید مشترک (PresharedKey)") }
            val endpoint = peer["endpoint"]?.takeIf { it.isNotEmpty() }
                ?: throw LinkException("همتای WireGuard نشانی Endpoint ندارد")
            val (host, port) = endpointParts(endpoint)
            val allowedIps = normalizeList(peer["allowedips"]).ifEmpty { "0.0.0.0/0,::/0" }
            val dns = normalizeList(ifaceMap["dns"])
            val name = if (peers.size > 1) "$baseName ${index + 1}" else baseName
            val query = linkedMapOf(
                "publickey" to publicKey,
                "address" to localAddress,
                "allowedips" to allowedIps,
            )
            peer["presharedkey"]?.let { query["presharedkey"] = it }
            peer["persistentkeepalive"]?.let { query["persistentkeepalive"] = it }
            ifaceMap["mtu"]?.let { query["mtu"] = it }
            if (dns.isNotEmpty()) query["dns"] = dns
            val authority = if (':' in host && !host.startsWith("[")) "[$host]:$port" else "$host:$port"
            val link = "wireguard://${enc(privateKey)}@$authority?" +
                query.entries.joinToString("&") { "${it.key}=${enc(it.value)}" } + "#" + enc(name)
            // The link must be one the app can actually run.
            ShareLink.parse(link)
            Parsed(name, link, allowedIps, dns, endpoint)
        }
    }

    /** "10.0.0.0/8, 192.168.0.0/16" -> "10.0.0.0/8,192.168.0.0/16" (canonical, no spaces). */
    private fun normalizeList(value: String?): String =
        value.orEmpty().split(',').map { it.trim() }.filter { it.isNotEmpty() }.joinToString(",")

    private fun requireKey(value: String, label: String) {
        val clean = value.trim()
        require(clean.length == 44 && clean.matches(Regex("[A-Za-z0-9+/]{43}="))) {
            "$label معتبر نیست؛ کلید WireGuard باید ۴۴ نویسه base64 باشد"
        }
    }

    private fun endpointParts(endpoint: String): Pair<String, Int> {
        val text = endpoint.trim()
        val host: String
        val portText: String
        if (text.startsWith("[")) {
            host = text.substringAfter('[').substringBefore(']')
            portText = text.substringAfter(']', "").removePrefix(":")
        } else {
            host = text.substringBeforeLast(':')
            portText = text.substringAfterLast(':', "")
        }
        val port = portText.toIntOrNull()?.takeIf { it in 1..65535 }
            ?: throw LinkException("پورت Endpoint در فایل WireGuard معتبر نیست: $endpoint")
        if (host.isEmpty()) throw LinkException("نشانی Endpoint در فایل WireGuard خالی است")
        return host to port
    }

    private fun enc(value: String) = URLEncoder.encode(value, "UTF-8").replace("+", "%20")

    /** Chain templates for a corporate tunnel and a personal config. Member order is dial order; exit is last. */
    enum class Template { CorporateOnly, CorporateThenPersonal, PersonalThenCorporate }

    fun chainMembers(template: Template, corporateId: String, personalId: String?): List<String> = when (template) {
        Template.CorporateOnly -> listOf(corporateId)
        Template.CorporateThenPersonal -> listOfNotNull(corporateId, personalId)
        Template.PersonalThenCorporate -> listOfNotNull(personalId, corporateId)
    }
}
