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
        assertTrue(DefaultAether.equivalent(saved))
    }

    @Test
    fun defaultAetherSeedsOnceAndNeverAfterDelete() {
        // Fresh install: added once, as an ordinary named server.
        val fresh = DefaultAether.seed(emptyList(), alreadySeeded = false)
        assertEquals(1, fresh.size)
        assertEquals("All/Hamrah", fresh[0].name)
        assertEquals(DefaultAether.LINK, fresh[0].link)
        // Second run (flag set): no duplicate.
        assertEquals(fresh, DefaultAether.seed(fresh, alreadySeeded = true))
        // Even without the flag, the equivalent config already there blocks a duplicate.
        assertEquals(fresh, DefaultAether.seed(fresh, alreadySeeded = false))
        // Deleted by the user (flag stays set): never re-added.
        assertTrue(DefaultAether.seed(emptyList(), alreadySeeded = true).isEmpty())
        // Existing user configs are kept untouched, default appended after them.
        val mine = Server("mine", "Mine", "vless://$uuid@203.0.113.1:443?security=tls#Mine")
        val upgraded = DefaultAether.seed(listOf(mine), alreadySeeded = false)
        assertEquals(listOf(mine), upgraded.dropLast(1))
        assertEquals("All/Hamrah", upgraded.last().name)
    }

    @Test
    fun defaultAetherEquivalentDetection() {
        assertTrue(DefaultAether.equivalent(DefaultAether.LINK))
        // Same endpoint in our internal form, different name/identity: equivalent.
        val internal = PattngProfiles.encode("aether", mapOf(
            "remarks" to "Renamed", "protocol" to "masque", "transport" to "http3",
            "sni" to "www.chess.com", "scanMode" to "balanced", "address" to "2606:4700:103::1",
            "port" to "443", "ipVersion" to "both", "identity" to "some-identity",
        ))
        assertTrue(DefaultAether.equivalent(internal))
        // Edited endpoint or settings: a different config, so seeding still adds the default.
        assertFalse(DefaultAether.equivalent(DefaultAether.LINK.replace("2606:4700:103::1", "2606:4700:103::2")))
        assertFalse(DefaultAether.equivalent(DefaultAether.LINK.replace("www.chess.com", "chatgpt.com")))
        assertFalse(DefaultAether.equivalent("vless://$uuid@203.0.113.1:443?security=tls#Mine"))
    }

    @Test
    fun defaultAetherIsOrdinaryEditableAndDeletable() {
        // Seeded exactly like a user-added server: no lock, no special flag on the server itself.
        val seeded = DefaultAether.seed(emptyList(), alreadySeeded = false).single()
        assertEquals(null, seeded.subscription)
        // Edit through the same decode -> encode path the manual editor Save uses, then reopen.
        val fields = PattngProfiles.decode(seeded.link).second.toMutableMap()
        fields["remarks"] = "My Hamrah"
        fields["sni"] = "chatgpt.com"
        fields["scanMode"] = "turbo"
        fields["identity"] = "edited-identity"
        val edited = seeded.copy(name = "My Hamrah", link = PattngProfiles.encode("aether", fields))
        val reopened = PattngProfiles.decode(edited.link).second
        assertEquals("My Hamrah", reopened["remarks"])
        assertEquals("chatgpt.com", reopened["sni"])
        assertEquals("turbo", reopened["scanMode"])
        assertEquals("2606:4700:103::1", reopened["address"])
        ShareLink.parse(edited.link)
        // The edit persists: later launches/upgrades (seed flag set) neither restore the
        // original nor add a second copy beside the edited one.
        assertEquals(listOf(edited), DefaultAether.seed(listOf(edited), alreadySeeded = true))
        // Deletion persists the same way.
        assertTrue(DefaultAether.seed(emptyList(), alreadySeeded = true).isEmpty())
    }
}
