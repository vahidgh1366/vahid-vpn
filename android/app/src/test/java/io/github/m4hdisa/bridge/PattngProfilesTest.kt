package io.github.m4hdisa.bridge

import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PattngProfilesTest {
    private val uuid = "b831381d-6324-4d53-ad4f-8cda48b30811"

    @Test
    fun manualEditorsRoundTripEveryType() {
        val cases = mapOf(
            "vmess" to mapOf("remarks" to "VM", "address" to "vm.example.com", "port" to "443", "uuid" to uuid, "network" to "ws", "security" to "tls", "host" to "cdn.example.com", "path" to "/ws", "sni" to "vm.example.com"),
            "vless" to mapOf("remarks" to "VL", "address" to "vl.example.com", "port" to "443", "uuid" to uuid, "network" to "xhttp", "security" to "reality", "publicKey" to "AAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAA", "shortId" to "0123", "sni" to "www.google.com", "path" to "/signin", "mux" to "true", "fragment" to "true"),
            "shadowsocks" to mapOf("remarks" to "SS", "address" to "ss.example.com", "port" to "8388", "method" to "aes-256-gcm", "password" to "secret"),
            "socks" to mapOf("remarks" to "SO", "address" to "127.0.0.1", "port" to "1080", "version" to "5", "username" to "u", "password" to "p"),
            "http" to mapOf("remarks" to "HT", "address" to "proxy.example.com", "port" to "8443", "security" to "tls", "sni" to "proxy.example.com", "username" to "u", "password" to "p"),
            "trojan" to mapOf("remarks" to "TR", "address" to "tr.example.com", "port" to "443", "password" to "secret", "security" to "tls", "sni" to "tr.example.com"),
            "wireguard" to mapOf("remarks" to "WG", "address" to "engage.cloudflareclient.com", "port" to "2408", "privateKey" to "AAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAA=", "publicKey" to "AAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAA=", "localAddress" to "172.16.0.2/32"),
            "hysteria2" to mapOf("remarks" to "HY", "address" to "hy.example.com", "port" to "443", "password" to "secret", "sni" to "hy.example.com", "upMbps" to "20", "downMbps" to "100"),
            "masque" to mapOf("remarks" to "MQ", "address" to "162.159.198.1", "port" to "443", "privateKey" to "AAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAA=", "publicKey" to "AAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAA=", "localAddress" to "172.16.0.2/32", "sni" to "consumer-masque.cloudflareclient.com"),
            "aether" to mapOf("remarks" to "AE", "protocol" to "masque", "transport" to "http3", "sni" to "chatgpt.com", "scanMode" to "balanced", "obfuscation" to "automatic", "fingerprint" to "chrome", "identity" to "test-aether"),
            "policy" to mapOf("remarks" to "PG", "members" to "a,b", "mode" to "leastPing", "testUrl" to "https://www.gstatic.com/generate_204", "interval" to "180", "tolerance" to "50"),
            "proxychain" to mapOf("remarks" to "PC", "members" to "a,b"),
            "custom" to mapOf("remarks" to "CU", "json" to "{\"protocol\":\"socks\",\"settings\":{\"servers\":[{\"address\":\"127.0.0.1\",\"port\":1080}]}}"),
        )
        for ((type, fields) in cases) {
            val link = PattngProfiles.encode(type, fields)
            assertEquals(type, type, PattngProfiles.typeOf(link))
            val decoded = PattngProfiles.decode(link).second
            assertEquals(type, fields["remarks"], decoded["remarks"])
            if (type !in setOf("policy", "proxychain")) {
                ShareLink.parse(link)
            }
        }
    }

    @Test
    fun aetherManualEditSaveAndReopenKeepsEveryEditedField() {
        val edited = mapOf(
            "remarks" to "Aether edited", "protocol" to "wireguard-over-masque", "transport" to "http2",
            "sni" to "www.chess.com", "ech" to "true", "scanMode" to "ironclad",
            "obfuscation" to "aggressive", "fingerprint" to "chrome-pq", "exitNode" to "direct",
            "exitFinalMask" to "{\"tcp\":[]}", "exitDialMode" to "UseIPv6", "psiphon" to "inside",
            "psiphonRegion" to "DE", "tor" to "around", "address" to "162.159.198.2", "port" to "8443",
            "ipVersion" to "ipv6", "mtu" to "1400", "quickReconnect" to "false", "noize" to "7",
            "other" to "AETHER_EXAMPLE=value", "identity" to "edited-identity",
        )
        // This is the exact encode/decode pair ManualEditorPage + saveManualProfile use.
        val savedLink = PattngProfiles.encode("aether", edited)
        val reopened = PattngProfiles.decode(savedLink).second
        edited.forEach { (key, value) -> assertEquals(key, value, reopened[key]) }
        ShareLink.parse(savedLink)
    }

    @Test
    fun aetherArgumentsCoverPattngModes() {
        val masque = AetherProfile(mapOf("protocol" to "masque", "transport" to "fragment", "sni" to "chatgpt.com", "ech" to "true", "identity" to "x"))
        assertTrue(masque.args(1080, "/tmp/aether.toml", "/bin/psiphon", 2081, null).containsAll(listOf("--masque", "--h2", "--fragment", "--masque-sni", "chatgpt.com")))
        assertEquals("auto", masque.environment()["AETHER_ECH"])
        assertTrue(AetherProfile(mapOf("protocol" to "wireguard", "identity" to "x")).args(1080, "/tmp/aether.toml", "/bin/psiphon", 2081, null).contains("--wg"))
        assertTrue(AetherProfile(mapOf("protocol" to "warp-in-warp", "identity" to "x")).args(1080, "/tmp/aether.toml", "/bin/psiphon", 2081, null).contains("--gool-classic"))
        assertTrue(AetherProfile(mapOf("protocol" to "masque-in-masque", "identity" to "x")).args(1080, "/tmp/aether.toml", "/bin/psiphon", 2081, null).contains("--mim"))
        assertTrue(AetherProfile(mapOf("protocol" to "wireguard-over-masque", "identity" to "x")).args(1080, "/tmp/aether.toml", "/bin/psiphon", 2081, null).contains("--gool"))
        val nested = AetherProfile(mapOf("protocol" to "masque", "psiphon" to "inside", "tor" to "around", "identity" to "x"))
        nested.validate()
        assertTrue(nested.args(1080, "/tmp/aether.toml", "/bin/psiphon", 2081, 2080).containsAll(listOf("--psiphon", "--tor-reverse", "--upstream", "socks5://127.0.0.1:2080")))
    }

    @Test
    fun masqueMuxFragmentAndCustomReachXray() {
        val masque = ShareLink.parse(PattngProfiles.encode("masque", mapOf(
            "remarks" to "MQ", "address" to "162.159.198.1", "port" to "443",
            "privateKey" to "AAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAA=",
            "publicKey" to "AAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAA=",
            "localAddress" to "172.16.0.2/32", "mux" to "true",
        )))
        val outbound = masque.xray!!
        assertEquals("masque", outbound.getString("protocol"))
        assertEquals("masque", outbound.getJSONObject("streamSettings").getString("method"))
        assertTrue(outbound.has("mux"))

        val vless = ShareLink.parse(PattngProfiles.encode("vless", mapOf(
            "remarks" to "VL", "address" to "vl.example.com", "port" to "443", "uuid" to uuid,
            "security" to "tls", "sni" to "vl.example.com", "mux" to "true", "fragment" to "true", "fragmentPackets" to "tlshello", "fragmentLength" to "100-200", "fragmentDelay" to "10-20",
        )))
        val stream = vless.xray!!.getJSONObject("streamSettings")
        assertTrue(stream.has("finalmask"))
        assertTrue(vless.xray.has("mux"))

        val custom = ShareLink.parse(PattngProfiles.encode("custom", mapOf(
            "remarks" to "CU",
            "json" to "{\"outbounds\":[{\"protocol\":\"socks\",\"settings\":{\"servers\":[{\"address\":\"127.0.0.1\",\"port\":1080}]}}]}",
        )))
        assertEquals("socks", custom.xray!!.getString("protocol"))
    }

    @Test
    fun coreSettingsReachSingBox() {
        val server = "id0" to ShareLink.parse("vless://$uuid@203.0.113.1:443?security=tls&sni=s.example.com#S")
        val input = BoxInput(
            listOf(server), "id0", listOf("id0"), false, "/tmp/rules", null,
            LocalAccess(9090, "", "secret"), LocalAccess(2080, "", ""),
            core = CoreSettings(
                proxyOnly = true, sniffing = false, bypassLan = false, ipv6 = true,
                customRules = listOf("domain:example.com -> direct", "port:53 -> block"),
                ruleSets = listOf("custom.srs"),
            ),
            proxyListen = "0.0.0.0",
        )
        val config = JSONObject(BoxConfig.build(input).json)
        val inbounds = config.getJSONArray("inbounds")
        assertEquals(1, inbounds.length())
        assertEquals("0.0.0.0", inbounds.getJSONObject(0).getString("listen"))
        val rules = config.getJSONObject("route").getJSONArray("rules").toString()
        assertTrue(rules.contains("example.com"))
        assertTrue(config.getJSONObject("route").getJSONArray("rule_set").toString().contains("custom"))
        assertFalse(rules.contains("\"sniff\""))
    }

    @Test
    fun externalAetherLinkKeepsEndpointAndAliases() {
        val link = "aether://[2606:4700:103::1]:443?protocol=masque&scan=balanced&ip=both&transport=h3&sni=www.chess.com#All%2FHamrah"
        val decoded = PattngProfiles.decode(link).second
        assertEquals("All/Hamrah", decoded["remarks"])
        assertEquals("2606:4700:103::1", decoded["address"])
        assertEquals("443", decoded["port"])
        assertEquals("masque", decoded["protocol"])
        assertEquals("balanced", decoded["scan"])
        assertEquals("balanced", decoded["scanMode"])
        assertEquals("both", decoded["ip"])
        assertEquals("both", decoded["ipVersion"])
        assertEquals("http3", decoded["transport"])
        assertEquals("www.chess.com", decoded["sni"])
        assertEquals("www.chess.com", decoded["masqueSni"])

        val profile = AetherProfile.fromLink(link)
        assertEquals("2606:4700:103::1", profile.address)
        assertEquals(443, profile.port)
        val args = profile.args(1080, "/tmp/aether.toml", "/bin/psiphon", 2081, null)
        assertTrue(args.containsAll(listOf("--masque", "--h3", "--peer", "[2606:4700:103::1]:443", "--masque-sni", "www.chess.com", "--scan", "balanced")))
        assertFalse(args.contains("-4"))
        assertFalse(args.contains("-6"))
        assertEquals("All/Hamrah", ShareLink.parse(link).name)

        // Saving from the editor (internal aether://profile form) keeps every value.
        val saved = PattngProfiles.encode("aether", decoded)
        val reopened = PattngProfiles.decode(saved).second
        assertEquals("2606:4700:103::1", reopened["address"])
        assertEquals("443", reopened["port"])
        assertEquals("both", reopened["ipVersion"])
        assertEquals("www.chess.com", reopened["sni"])
        assertEquals("balanced", reopened["scanMode"])
        assertTrue(DefaultAether.equivalent(saved, DefaultAether.OLD_DEFAULTS[2]))
    }

    @Test
    fun defaultAetherSeedsExactlyThreeOnceAndNeverAfterDelete() {
        // Fresh install: exactly the three bundled defaults, in order.
        val fresh = DefaultAether.seed(emptyList(), alreadySeeded = false)
        assertEquals(3, fresh.size)
        assertEquals(
            listOf("Aether (wifi)", "Ather/Mobile", "Masque -> Psiphon king"),
            fresh.map { it.name },
        )
        assertEquals(DefaultAether.DEFAULTS.map { it.link }, fresh.map { it.link })
        fresh.forEach { ShareLink.parse(it.link) }
        // Exact supplied parameters (identity value itself is never asserted/logged).
        val wifi = PattngProfiles.decode(fresh[0].link).second
        assertEquals("162.159.198.2", wifi["address"]); assertEquals("443", wifi["port"])
        assertEquals("masque", wifi["protocol"]); assertEquals("ironclad", wifi["scanMode"])
        assertEquals("both", wifi["ipVersion"]); assertEquals("http3", wifi["transport"])
        assertEquals("stun", wifi["opener"])
        val mobile = PattngProfiles.decode(fresh[1].link).second
        assertEquals("2606:4700:103::1", mobile["address"]); assertEquals("443", mobile["port"])
        assertEquals("masque", mobile["protocol"]); assertEquals("http3", mobile["transport"])
        assertEquals("www.chess.com", mobile["masqueSni"]); assertEquals("balanced", mobile["scanMode"])
        assertEquals("automatic", mobile["obfuscation"]); assertEquals("freedom", mobile["exitNode"])
        assertEquals("default", mobile["exitDialMode"]); assertEquals("off", mobile["psiphon"])
        assertEquals("off", mobile["tor"]); assertEquals("both", mobile["ipVersion"])
        assertEquals("1280", mobile["mtu"]); assertEquals("1", mobile["quickReconnect"])
        assertTrue(mobile["identity"].orEmpty().isNotEmpty())
        val king = PattngProfiles.decode(fresh[2].link).second
        assertEquals("162.159.199.2", king["address"]); assertEquals("4443", king["port"])
        assertEquals("masque", king["protocol"]); assertEquals("balanced", king["scanMode"])
        assertEquals("ipv4", king["ipVersion"]); assertEquals("http3", king["transport"])
        assertEquals("go", king["fingerprint"]); assertEquals("oob.0", king["dialMode"])
        assertEquals("www.chess.com", king["masqueSni"]); assertEquals("automatic", king["obfuscation"])
        assertTrue(king["opener"].isNullOrEmpty())
        // No other default profile exists.
        assertTrue(fresh.none { it.name.contains("irancell", true) || it.name == "All/Hamrah" })
        // Second run (flag set): no duplicates, nothing re-added.
        assertEquals(fresh, DefaultAether.seed(fresh, alreadySeeded = true))
        assertEquals(fresh, DefaultAether.seed(fresh, alreadySeeded = false))
        // Deleted by the user (flag stays set): never re-added on relaunch.
        assertTrue(DefaultAether.seed(emptyList(), alreadySeeded = true).isEmpty())
        assertEquals(fresh.drop(1), DefaultAether.seed(fresh.drop(1), alreadySeeded = true))
        // Existing manual/subscription configs are kept untouched, defaults after them.
        val mine = Server("mine", "Mine", "vless://$uuid@203.0.113.1:443?security=tls#Mine")
        val sub = Server("sub1", "Sub", "vless://$uuid@203.0.113.2:443?security=tls#Sub", subscription = "sub")
        val upgraded = DefaultAether.seed(listOf(mine, sub), alreadySeeded = false)
        assertEquals(listOf(mine, sub), upgraded.take(2))
        assertEquals(5, upgraded.size)
    }

    @Test
    fun defaultAetherMigrationToExactlyThree() {
        val mine = Server("mine", "Mine", "vless://$uuid@203.0.113.1:443?security=tls#Mine")
        val sub = Server("sub1", "Sub", "vless://$uuid@203.0.113.2:443?security=tls#Sub", subscription = "sub")
        // Five-profile set: untouched Irancell pair removed, exactly three remain.
        val five = DefaultAether.DEFAULTS.map { Server.fromLink(it.link) } +
            DefaultAether.REMOVED_DEFAULTS.drop(1).map { Server.fromLink(it.link) }
        val migrated = DefaultAether.migrateV6(listOf(mine, sub) + five, priorVersion = 5)
        assertEquals(listOf("Mine", "Sub", "Aether (wifi)", "Ather/Mobile", "Masque -> Psiphon king"), migrated.map { it.name })
        // A final default deleted in the five era stays deleted; Irancell still removed.
        val afterDelete = DefaultAether.migrateV6(five.drop(1), priorVersion = 5)
        assertEquals(listOf("Ather/Mobile", "Masque -> Psiphon king"), afterDelete.map { it.name })
        // Old three: All/Hamrah and old King replaced in place (same ids), wifi kept.
        val oldThree = listOf(
            Server("k", DefaultAether.OLD_DEFAULTS[0].name, DefaultAether.OLD_DEFAULTS[0].link),
            Server("w", "Aether (wifi)", DefaultAether.DEFAULTS[0].link),
            Server("h", "All/Hamrah", DefaultAether.LINK),
        )
        val fromThree = DefaultAether.migrateV6(oldThree, priorVersion = 3)
        assertEquals(listOf("k", "w", "h"), fromThree.map { it.id })
        assertEquals(listOf("Masque -> Psiphon king", "Aether (wifi)", "Ather/Mobile"), fromThree.map { it.name })
        assertEquals(DefaultAether.DEFAULTS[2].link, fromThree[0].link)
        assertEquals(DefaultAether.DEFAULTS[1].link, fromThree[2].link)
        // Deleted old defaults are not resurrected.
        assertEquals(listOf(mine), DefaultAether.migrateV6(listOf(mine), priorVersion = 3))
        // Single All/Hamrah era: mapped to Ather/Mobile, wifi + King arrive, manual kept.
        val old = Server("old", "All/Hamrah", DefaultAether.LINK)
        val fromSingle = DefaultAether.migrateV6(listOf(mine, old), priorVersion = 1)
        assertEquals(4, fromSingle.size)
        assertEquals("old", fromSingle[1].id); assertEquals("Ather/Mobile", fromSingle[1].name)
        assertEquals(setOf("Aether (wifi)", "Masque -> Psiphon king"), fromSingle.drop(2).map { it.name }.toSet())
        // Single default deleted back then: Ather/Mobile stays deleted, other two arrive.
        val singleDeleted = DefaultAether.migrateV6(listOf(mine), priorVersion = 1)
        assertEquals(listOf("Mine", "Aether (wifi)", "Masque -> Psiphon king"), singleDeleted.map { it.name })
        // Genuinely edited same-name configs are preserved; no duplicate beside them.
        val editedWifi = Server("ew", "Aether (wifi)", DefaultAether.DEFAULTS[0].link.replace("162.159.198.2", "162.159.198.9"))
        val preservedWifi = DefaultAether.migrateV6(listOf(editedWifi), priorVersion = 1)
        assertTrue(preservedWifi.contains(editedWifi))
        assertEquals(1, preservedWifi.count { it.name == "Aether (wifi)" })
        val editedIrancell = Server("ei", "Aether (irancell)", DefaultAether.REMOVED_DEFAULTS[1].link.replace("2606:4700:103::a29f:c459", "2606:4700:103::9"))
        val preservedIrancell = DefaultAether.migrateV6(five + editedIrancell, priorVersion = 5)
        assertTrue(preservedIrancell.contains(editedIrancell))
        assertEquals(4, preservedIrancell.size)
        // Edited-and-renamed old default is a manual config now: preserved untouched.
        val editedOld = Server("old2", "My Hamrah", DefaultAether.LINK.replace("www.chess.com", "chatgpt.com"))
        assertTrue(DefaultAether.migrateV6(listOf(editedOld), priorVersion = 3).contains(editedOld))
        // Subscription copy of a removed default is never deleted; stray untouched
        // All/Hamrah beside Ather/Mobile is removed; duplicates collapse to one.
        val subCopy = Server("subcopy", "All/Hamrah", DefaultAether.LINK, subscription = "sub")
        val stray = Server("stray", "All/Hamrah", DefaultAether.LINK)
        val dupWifi = Server("dup", "Aether (wifi)", DefaultAether.DEFAULTS[0].link)
        val cleaned = DefaultAether.migrateV6(five + listOf(stray, dupWifi, subCopy), priorVersion = 5)
        assertEquals(4, cleaned.size)
        assertTrue(cleaned.contains(subCopy))
        assertTrue(cleaned.none { it.id == "stray" || it.id == "dup" })
        // Fresh install through migration gets exactly three.
        assertEquals(3, DefaultAether.migrateV6(emptyList(), priorVersion = 0).size)
    }

    @Test
    fun defaultAetherEquivalentDetection() {
        assertTrue(DefaultAether.equivalent(DefaultAether.LINK, DefaultAether.OLD_DEFAULTS[2]))
        // Same endpoint in our internal form, different name/identity: equivalent.
        val internal = PattngProfiles.encode("aether", mapOf(
            "remarks" to "Renamed", "protocol" to "masque", "transport" to "http3",
            "sni" to "www.chess.com", "scanMode" to "balanced", "address" to "2606:4700:103::1",
            "port" to "443", "ipVersion" to "both", "identity" to "some-identity",
            "obfuscation" to "automatic", "exitNode" to "freedom", "exitDialMode" to "default",
            "psiphon" to "off", "tor" to "off", "mtu" to "1280", "quickReconnect" to "1",
        ))
        assertTrue(DefaultAether.equivalent(internal))
        // Edited endpoint or settings: a different config, so seeding still adds the default.
        assertFalse(DefaultAether.equivalent(DefaultAether.LINK.replace("2606:4700:103::1", "2606:4700:103::2"), DefaultAether.OLD_DEFAULTS[2]))
        assertFalse(DefaultAether.equivalent(DefaultAether.LINK.replace("www.chess.com", "chatgpt.com"), DefaultAether.OLD_DEFAULTS[2]))
        assertFalse(DefaultAether.equivalent("vless://$uuid@203.0.113.1:443?security=tls#Mine"))
        // Each default is equivalent to itself and not to the others.
        for (default in DefaultAether.DEFAULTS) {
            assertTrue(DefaultAether.equivalent(default.link, default))
            for (other in DefaultAether.DEFAULTS - default) {
                assertFalse(DefaultAether.equivalent(default.link, other))
            }
        }
    }

    @Test
    fun defaultAetherIsOrdinaryEditableAndDeletable() {
        // Seeded exactly like user-added servers: no lock, no special flag.
        val seeded = DefaultAether.seed(emptyList(), alreadySeeded = false)
        seeded.forEach { assertEquals(null, it.subscription) }
        val hamrah = seeded[1]
        // Edit through the same decode -> encode path the manual editor Save uses, then reopen.
        val fields = PattngProfiles.decode(hamrah.link).second.toMutableMap()
        fields["remarks"] = "My Hamrah"
        fields["sni"] = "chatgpt.com"
        fields["scanMode"] = "turbo"
        fields["identity"] = "edited-identity"
        val edited = hamrah.copy(name = "My Hamrah", link = PattngProfiles.encode("aether", fields))
        val reopened = PattngProfiles.decode(edited.link).second
        assertEquals("My Hamrah", reopened["remarks"])
        assertEquals("chatgpt.com", reopened["sni"])
        assertEquals("turbo", reopened["scanMode"])
        assertEquals("2606:4700:103::1", reopened["address"])
        ShareLink.parse(edited.link)
        // The edit persists: later launches (seed flag set) neither restore the
        // original nor add a second copy beside the edited one.
        val afterEdit = seeded.map { if (it.id == hamrah.id) edited else it }
        assertEquals(afterEdit, DefaultAether.seed(afterEdit, alreadySeeded = true))
        // Deletion persists the same way.
        assertTrue(DefaultAether.seed(emptyList(), alreadySeeded = true).isEmpty())
    }

}
