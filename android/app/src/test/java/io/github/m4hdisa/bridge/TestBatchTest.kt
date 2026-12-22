package io.github.m4hdisa.bridge

import android.app.Application
import android.content.Context
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Assert.assertThrows
import org.junit.Assert.fail
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

/**
 * The approved test batch: Aether import fixes, anti-DPI, corporate WireGuard,
 * chain health verdicts, report sanitizer, and the three bundled defaults.
 */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [35], application = Application::class)
class TestBatchTest {
    private val context = ApplicationProvider.getApplicationContext<Context>()
    private val prefs = context.getSharedPreferences("bridge", Context.MODE_PRIVATE)
    private val uuid = "b831381d-6324-4d53-ad4f-8cda48b30811"

    // The profile as first supplied (with opener), and the bundled default form
    // of it (without opener). Both must import; opener is preserved when present.
    private val kingWithOpener =
        "aether://162.159.199.2:4443?protocol=masque&scan=balanced&ip=v4&transport=h3&fingerprint=go&opener=stun&dialMode=oob.0#Masque%20Psiphon%20king"

    @Test
    fun masquePsiphonKingImportsWithPattngSemantics() {
        val parsed = ShareLink.parse(kingWithOpener)
        assertEquals("Masque Psiphon king", parsed.name)
        assertEquals("162.159.199.2", parsed.host)
        assertEquals(4443, parsed.port)
        val profile = parsed.aether!!
        assertEquals("masque", profile.protocol)
        assertEquals("h3", profile.transport)
        assertEquals("stun", profile.opener)
        assertEquals("oob.0", profile.dialMode)
        // fingerprint=go: accepted, original preserved, mapped to Chrome, Persian warning.
        assertEquals("go", profile.fingerprintOriginal)
        assertEquals("chrome", profile.fingerprintEffective)
        assertTrue(profile.fingerprintWarningFa!!.contains("هشدار"))
        assertTrue(profile.fingerprintWarningFa!!.contains("go"))
        // dialMode is separate from domainStrategy, and needs the exit wrap.
        assertEquals("default", profile.domainStrategy)
        assertFalse(profile.needsExitWrap)
        // Core args: masque h3, opener stun, IPv4, peer, scan; no chrome-pq flag for go.
        val args = profile.args(1080, "/tmp/aether.toml", "/bin/psiphon", 2081, null)
        assertTrue(args.containsAll(listOf(
            "--masque", "--h3", "--opener", "stun", "-4",
            "--peer", "162.159.199.2:4443", "--scan", "balanced",
        )))
        assertFalse(args.contains("--tls-chrome-pq"))
        // Editor round-trip keeps every value, fingerprint=go included.
        val decoded = PattngProfiles.decode(kingWithOpener).second
        assertEquals("go", decoded["fingerprint"])
        assertEquals("stun", decoded["opener"])
        assertEquals("oob.0", decoded["dialMode"])
        assertEquals("ipv4", decoded["ipVersion"])
        val saved = PattngProfiles.encode("aether", decoded)
        val reopened = PattngProfiles.decode(saved).second
        assertEquals("go", reopened["fingerprint"])
        assertEquals("stun", reopened["opener"])
        assertEquals("oob.0", reopened["dialMode"])
        assertEquals("162.159.199.2", reopened["address"])
        assertEquals("4443", reopened["port"])
        ShareLink.parse(saved)
    }

    @Test
    fun bundledKingDefaultHasAutomaticOpenerAndImports() {
        val king = DefaultAether.DEFAULTS[2]
        assertFalse(king.link.contains("opener="))
        val profile = AetherProfile.fromLink(king.link)
        assertEquals("Masque -> Psiphon king", profile.remarks)
        assertEquals("auto", profile.opener)
        assertEquals("go", profile.fingerprintOriginal)
        assertEquals("oob.0", profile.dialMode)
        val args = profile.args(1080, "/tmp/aether.toml", "/bin/psiphon", 2081, null)
        assertTrue(args.containsAll(listOf("--peer", "162.159.199.2:4443")))
        // Saving from the editor keeps the supplied opener param.
        val saved = PattngProfiles.encode("aether", PattngProfiles.decode(king.link).second)
        assertEquals("auto", PattngProfiles.decode(saved).second["opener"].orEmpty().ifEmpty { "auto" })
    }

    @Test
    fun kingIsSelectableAndUsableInProxyChain() {
        prefs.edit().clear().commit()
        val store = Store(context)
        val king = store.servers.first { it.name == "Masque -> Psiphon king" }
        val personal = Server("personal", "Personal", "vless://$uuid@203.0.113.1:443?security=tls&sni=s.example.com#Personal")
        val chain = Server("chain1", "Personal › King", "proxychain://personal,${king.id}#Chain")
        store.servers = store.servers + personal + chain

        // Selected by itself: built and selectable, Aether profile started.
        store.selected = king.id
        val alone = Profile.input(store, null)
        assertTrue(alone.aetherProfiles.containsKey(king.id))
        assertTrue(alone.selectableIds!!.contains(king.id))

        // As the last Proxy Chain member: dials through the personal config.
        // The previous hop is the chain's step clone of Personal (chain1-step1),
        // not Personal's own id: steps are clones so a member can also be a
        // group, and Personal stays separately selectable under its own id.
        store.selected = chain.id
        val chained = Profile.input(store, null)
        assertTrue(chained.aetherProfiles.containsKey(chain.id))
        assertEquals("chain1-step1", chained.xrayChainPrevious[chain.id])
        assertEquals(
            "203.0.113.1",
            chained.servers.first { it.first == "chain1-step1" }.second.host,
        )
        val built = BoxConfig.build(
            chained.copy(
                clash = LocalAccess(9090, "", "secret"),
                proxy = LocalAccess(2080, "", ""),
                aetherPorts = mapOf(chain.id to 31001, king.id to 31002),
                chainDialerPorts = mapOf(chain.id to 31003),
            ),
        )
        assertTrue(built.tags.containsKey(chain.id))
        val config = JSONObject(built.json)
        assertTrue(config.toString().contains("31001"))
        // King's chain-dialer inbound routes out through the Personal step clone.
        val rules = config.getJSONObject("route").getJSONArray("rules")
        val dialerRule = (0 until rules.length()).map { rules.getJSONObject(it) }
            .first { it.optJSONArray("inbound")?.optString(0) == "chain-dialer-0" }
        assertEquals(built.tags["chain1-step1"], dialerRule.getString("outbound"))
    }

    @Test
    fun aetherProtocolAliasesOpenerAndSniNormalization() {
        val aliases = mapOf(
            "wg" to "wireguard", "warp" to "wireguard",
            "gool" to "wireguard-over-masque",
            "gool-classic" to "warp-in-warp", "wiw" to "warp-in-warp",
            "mim" to "masque-in-masque",
        )
        for ((alias, canonical) in aliases) {
            val decoded = PattngProfiles.decode("aether://profile?protocol=$alias#X").second
            assertEquals(alias, canonical, decoded["protocol"])
            AetherProfile.fromLink("aether://profile?protocol=$alias#X")
        }
        val h2 = PattngProfiles.decode("aether://profile?protocol=masque-h2#X").second
        assertEquals("masque", h2["protocol"])
        assertEquals("http2", h2["transport"])
        // Opener values and aliases; emitted only ahead of HTTP/3.
        for (opener in listOf("auto", "stun", "quic-v2", "off")) {
            val profile = AetherProfile.fromLink("aether://profile?protocol=masque&transport=h3&opener=$opener#X")
            assertEquals(opener, profile.opener)
            val args = profile.args(1080, "/tmp/aether.toml", null, null, null)
            val at = args.indexOf("--opener")
            assertTrue(if (opener == "auto") at < 0 else at >= 0 && args[at + 1] == opener)
        }
        val h2Profile = AetherProfile.fromLink("aether://profile?protocol=masque&transport=h2&opener=stun#X")
        assertFalse(h2Profile.args(1080, "/tmp/aether.toml", null, null, null).contains("--opener"))
        // SNI: multi, URLs, case, trailing dots and duplicates normalize to a list.
        val sni = AetherProfile.normalizeSni("HTTPS://WWW.Chess.com., chatgpt.com;www.chess.com")
        assertEquals("www.chess.com,chatgpt.com", sni)
        val multi = AetherProfile.fromLink("aether://profile?protocol=masque&sni=WWW.Chess.com.,chatgpt.com#X")
        assertEquals(listOf("www.chess.com", "chatgpt.com"), multi.sniList)
        assertTrue(multi.args(1080, "/tmp/aether.toml", null, null, null)
            .containsAll(listOf("--masque-sni", "www.chess.com,chatgpt.com")))
    }

    @Test
    fun aetherExtraParamsRoundTripAndPersianErrors() {
        val link = "aether://162.159.198.2:443?protocol=masque&transport=h3&futureThing=abc%3Ddef&x-custom=1#X"
        val decoded = PattngProfiles.decode(link).second
        assertTrue(decoded["extraParams"]!!.contains("futureThing=abc=def"))
        assertTrue(decoded["extraParams"]!!.contains("x-custom=1"))
        val saved = PattngProfiles.encode("aether", decoded)
        assertTrue(saved.contains("futureThing=abc%3Ddef"))
        assertTrue(saved.contains("x-custom=1"))
        val reopened = PattngProfiles.decode(saved).second
        assertEquals(decoded["extraParams"], reopened["extraParams"])
        ShareLink.parse(saved)
        // Errors are Persian and name the bad value.
        try {
            AetherProfile.fromLink("aether://profile?protocol=nope#X")
            fail("expected a Persian protocol error")
        } catch (e: Exception) {
            assertTrue(e.message!!.contains("پروتکل"))
            assertTrue(e.message!!.contains("nope"))
        }
        val firefox = AetherProfile.fromLink("aether://profile?protocol=masque&fingerprint=firefox#X")
        assertEquals("firefox", firefox.fingerprintOriginal)
        assertTrue(firefox.fingerprintWarningFa!!.contains("firefox"))
        // dialMode and domainStrategy stay separate in the Xray exit wrap.
        val entry = Xray.Entry(
            port = 31001,
            outbound = JSONObject().put("protocol", "freedom"),
            aetherPort = 31002,
            exitDomainStrategy = "UseIPv4",
            dialMode = "oob.0",
        )
        val config = Xray.config(listOf(entry), "u", "p")
        val sockopt = config.getJSONArray("outbounds").let { outbounds ->
            (0 until outbounds.length()).map { outbounds.getJSONObject(it) }
                .first { it.optString("tag") == "out-0" }
                .getJSONObject("streamSettings").getJSONObject("sockopt")
        }
        assertEquals("UseIPv4", sockopt.getString("domainStrategy"))
        assertEquals("oob.0", sockopt.getString("dialMode"))
    }

    @Test
    fun antiDpiRemovedAndStoredModeIgnored() {
        prefs.edit().clear().commit()
        val store = Store(context)
        val vless = Server("v1", "V", "vless://$uuid@203.0.113.1:443?security=tls&sni=s.example.com&antiDpi=record#V")
        store.servers = listOf(vless)
        store.selected = "v1"
        store.core = store.core.copy(antiDpiMode = "record")
        val parsed = Profile.input(store, null).servers.first { it.first == "v1" }.second
        assertFalse(parsed.usesXray)
        assertFalse(parsed.outbound.getJSONObject("tls").has("record_fragment"))
        assertFalse(parsed.outbound.getJSONObject("tls").has("fragment"))
    }

    @Test
    fun realityWebSocketIsIsolatedAndValidCdnWsSurvives() {
        prefs.edit().clear().commit()
        val store = Store(context)
        val bad = Server("bad", "Bad Reality WS", "vless://$uuid@bad.example.com:443?type=ws&security=reality&sni=www.google.com&pbk=${"A".repeat(43)}&host=bad.example.com&path=%2Fws#Bad")
        val good = Server("good", "CDN WS", "vless://$uuid@cdn.example.com:443?security=tls&type=ws&host=cdn.example.com&path=%2Fws&sni=cdn.example.com#Good")
        val ss = Server("ss", "SS", "ss://YWVzLTI1Ni1nY206cGFzc3dvcmQ@ss.example.com:8388#SS")
        // Inbound-37 shape: XHTTP + REALITY must keep its transport/security
        // exactly under anti-DPI; only finalmask fragment may be added.
        val xhttp = Server("x37", "XHTTP Reality", "vless://$uuid@x.example.com:444?type=xhttp&security=reality&sni=www.google.com&fp=chrome&pbk=${"A".repeat(43)}&sid=abcd&path=%2Fsignin&host=n8n.example.com&mode=stream-one#X37")
        store.servers = listOf(bad, good, ss, xhttp)
        store.selected = "good"
        store.core = store.core.copy(antiDpiMode = "record")
        val input = Profile.input(store, null)
        assertFalse(input.servers.any { it.first == "bad" })
        assertTrue(input.servers.any { it.first == "good" })
        assertTrue(input.warnings.any { "Bad Reality WS" in it && "REALITY" in it })
        val xhttpStream = input.servers.first { it.first == "x37" }.second.xray!!.getJSONObject("streamSettings")
        assertEquals("xhttp", xhttpStream.getString("method"))
        assertEquals("reality", xhttpStream.getString("security"))
        assertTrue(xhttpStream.has("xhttpSettings"))
        assertFalse(xhttpStream.has("wsSettings"))
        assertFalse(xhttpStream.has("tlsSettings"))
        assertFalse(xhttpStream.has("finalmask"))
        // Mixed Xray config: only invalid outbound dropped, valid CDN WS remains.
        val badOutbound = JSONObject().put("protocol", "vless")
            .put("settings", JSONObject().put("address", "bad.example.com").put("port", 443).put("id", uuid))
            .put("streamSettings", JSONObject().put("method", "websocket").put("security", "reality")
                .put("wsSettings", JSONObject().put("path", "/ws"))
                .put("realitySettings", JSONObject().put("password", "A".repeat(43))))
        assertTrue(Xray.validationError(badOutbound)!!.contains("REALITY"))
        val goodOutbound = Xray.outbound(good.link)
        val config = Xray.config(listOf(Xray.Entry(31011, badOutbound), Xray.Entry(31012, goodOutbound)), "u", "p")
        val outbounds = config.getJSONArray("outbounds")
        assertEquals(1, outbounds.length())
        assertEquals("websocket", outbounds.getJSONObject(0).getJSONObject("streamSettings").getString("method"))
        assertEquals("tls", outbounds.getJSONObject(0).getJSONObject("streamSettings").getString("security"))
        // Selected invalid: visible failure, never silent fallback to SS/other.
        store.selected = "bad"
        val e = assertThrows(LinkException::class.java) { Profile.input(store, null) }
        assertTrue(e.message!!.contains("منتقل نشد"))
    }

    @Test
    fun corporateWireGuardConfImportAndTemplates() {
        val conf = """
            # Name = Office
            [Interface]
            PrivateKey = ${"A".repeat(43)}=
            Address = 10.8.0.2/32, fd00::2/128
            DNS = 10.8.0.1
            MTU = 1380

            [Peer]
            PublicKey = ${"B".repeat(43)}=
            PresharedKey = ${"C".repeat(43)}=
            Endpoint = vpn.corp.example:51820
            AllowedIPs = 10.0.0.0/8, 192.168.0.0/16
            PersistentKeepalive = 25
        """.trimIndent()
        val parsed = WireGuardConf.parse(conf)
        assertEquals(1, parsed.size)
        assertEquals("Office", parsed[0].name)
        assertEquals("10.0.0.0/8,192.168.0.0/16", parsed[0].allowedIps)
        assertEquals("10.8.0.1", parsed[0].dns)
        val link = ShareLink.parse(parsed[0].link)
        assertTrue(link.endpoint)
        val peer = link.outbound.getJSONArray("peers").getJSONObject(0)
        assertEquals("vpn.corp.example", peer.getString("address"))
        assertEquals(51820, peer.getInt("port"))
        assertEquals(25, peer.getInt("persistent_keepalive_interval"))
        assertEquals(1380, link.outbound.getInt("mtu"))
        // Extract (paste/file path) finds it too.
        assertEquals(listOf(parsed[0].link), ShareLink.extract(conf))
        // Chain templates: dial order, exit last.
        assertEquals(listOf("corp"), WireGuardConf.chainMembers(WireGuardConf.Template.CorporateOnly, "corp", "me"))
        assertEquals(listOf("corp", "me"), WireGuardConf.chainMembers(WireGuardConf.Template.CorporateThenPersonal, "corp", "me"))
        assertEquals(listOf("me", "corp"), WireGuardConf.chainMembers(WireGuardConf.Template.PersonalThenCorporate, "corp", "me"))
        // Bad key: Persian error, no config.
        try {
            WireGuardConf.parse(conf.replace("${"A".repeat(43)}=", "short"))
            fail("expected a Persian key error")
        } catch (e: Exception) {
            assertTrue(e.message!!.contains("کلید خصوصی"))
        }
    }

    @Test
    fun chainHealthVerdicts() {
        val clean = ChainHealth.Setup(
            connected = true, perApp = false, bypassIran = false,
            directDomains = 0, ipv6Enabled = false, proxyOnly = false,
        )
        assertEquals(ChainHealth.Status.Ok, ChainHealth.failClosed(clean).status)
        assertEquals(
            ChainHealth.Status.Warn,
            ChainHealth.failClosed(clean.copy(bypassIran = true)).status,
        )
        assertEquals(
            ChainHealth.Status.Warn,
            ChainHealth.failClosed(clean.copy(perApp = true)).status,
        )
        assertEquals(
            ChainHealth.Status.Unknown,
            ChainHealth.failClosed(clean.copy(connected = false)).status,
        )
        assertEquals(ChainHealth.Status.Ok, ChainHealth.ipv6Verdict(clean, null).status)
        assertEquals(
            ChainHealth.Status.Warn,
            ChainHealth.ipv6Verdict(clean.copy(ipv6Enabled = true), null).status,
        )
        assertEquals(
            ChainHealth.Status.Ok,
            ChainHealth.ipv6Verdict(clean.copy(ipv6Enabled = true), "2001:db8::1").status,
        )
        val offline = ChainHealth.run(null, clean.copy(connected = false))
        assertEquals(5, offline.items.size)
        assertEquals(ChainHealth.Status.Unknown, offline.worst)
    }

    @Test
    fun reportSanitizerAndPayload() {
        val raw = """
            connecting vless://$uuid@203.0.113.9:443?security=tls#secret
            subscription https://panel.example/sub/abcdef?token=xyz
            Authorization: Bearer abcdefghijklmnopqrstuvwxyz0123456789
            password=hunter2 privateKey=${"A".repeat(43)}=
            exit 198.51.100.23 user someone@example.com
            ordinary error line stays
        """.trimIndent()
        val clean = LogSanitizer.sanitize(raw)
        assertFalse(clean.contains(uuid))
        assertFalse(clean.contains("203.0.113.9"))
        assertFalse(clean.contains("hunter2"))
        assertFalse(clean.contains("someone@example.com"))
        assertFalse(clean.contains("198.51.100.23"))
        assertFalse(clean.contains("token=xyz"))
        assertTrue(clean.contains("ordinary error line stays"))
        val report = BugReport.of("it broke", "0.12.2", "Pixel", "Android 15 (SDK 35)", raw, crash = true)
        val json = report.toJson()
        assertEquals("it broke", json.getString("description"))
        assertEquals("0.12.2", json.getString("app_version"))
        assertEquals("android", json.getString("platform"))
        assertEquals("Pixel", json.getString("device"))
        assertEquals("Android 15 (SDK 35)", json.getString("os_version"))
        assertTrue(json.getBoolean("crash"))
        assertFalse(json.getString("log").contains(uuid))
        assertEquals("/api/reports", ReportSender.PATH)
    }

    @Test
    fun storeSeedsThreeDefaultsFreshUpgradeAndDelete() {
        // Fresh install.
        prefs.edit().clear().commit()
        var store = Store(context)
        assertEquals(
            listOf("Aether (wifi)", "Ather/Mobile", "Masque -> Psiphon king"),
            store.servers.map { it.name },
        )
        // Relaunch: still exactly three.
        store = Store(context)
        assertEquals(3, store.servers.size)
        // Delete one, relaunch: it does not reappear.
        val wifi = store.servers.first { it.name == "Aether (wifi)" }
        store.removeServer(wifi.id)
        store = Store(context)
        assertEquals(2, store.servers.size)
        assertTrue(store.servers.none { it.name == "Aether (wifi)" })

        // Upgrade from the old single default, with a user config beside it.
        val mine = Server("mine", "Mine", "vless://$uuid@203.0.113.1:443?security=tls#Mine")
        val old = Server("old", "All/Hamrah", DefaultAether.LINK)
        prefs.edit().clear()
            .putString("servers", JSONArray(listOf(mine.toJson(), old.toJson())).toString())
            .putBoolean(DefaultAether.SEEDED_KEY, true)
            .commit()
        store = Store(context)
        assertEquals(4, store.servers.size)
        assertEquals(1, store.servers.count { DefaultAether.equivalent(it.link) })
        assertNotNull(store.servers.firstOrNull { it.id == "mine" })
        assertNotNull(store.servers.firstOrNull { it.id == "old" })
        // Relaunch after migration: stable.
        val names = store.servers.map { it.name }
        store = Store(context)
        assertEquals(names, store.servers.map { it.name })
    }
}
