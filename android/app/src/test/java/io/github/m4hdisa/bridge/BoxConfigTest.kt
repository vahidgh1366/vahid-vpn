package io.github.m4hdisa.bridge

import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class BoxConfigTest {
    private val uuid = "b831381d-6324-4d53-ad4f-8cda48b30811"
    private fun server(i: Int) = "id$i" to ShareLink.parse("vless://$uuid@203.0.113.${i + 1}:443?security=tls&sni=s$i.example.com#S$i")

    private fun JSONArray.objects(): List<JSONObject> = (0 until length()).map { getJSONObject(it) }

    @Test
    fun everyServerSitsBehindOneSelector() {
        val built = Configs.build((0 until 3).map { server(it) }, "id1")
        Configs.write("many", built)
        val c = JSONObject(built.json)
        assertEquals(mapOf("id0" to "s0", "id1" to "s1", "id2" to "s2"), built.tags)
        val outbounds = c.getJSONArray("outbounds").objects().associateBy { it.getString("tag") }
        val selector = outbounds.getValue("proxy")
        assertEquals("selector", selector.getString("type"))
        assertEquals("s1", selector.getString("default"))
        assertEquals(listOf(AUTO, "s0", "s1", "s2"), (0 until selector.getJSONArray("outbounds").length()).map { selector.getJSONArray("outbounds").getString(it) })
        assertEquals("urltest", outbounds.getValue(AUTO).getString("type"))
        assertEquals("proxy", c.getJSONObject("route").getString("final"))
        assertEquals("proxy", c.getJSONObject("dns").getJSONArray("servers").getJSONObject(0).getString("detour"))
    }

    @Test
    fun autoIsTheDefaultWhenNothingElseIsChosen() {
        val c = JSONObject(Configs.build((0 until 2).map { server(it) }, AUTO).json)
        val selector = c.getJSONArray("outbounds").objects().first { it.getString("tag") == "proxy" }
        assertEquals(AUTO, selector.getString("default"))
    }

    @Test
    fun oneServerNeedsNoAuto() {
        val built = Configs.build(listOf(server(0)), AUTO)
        Configs.write("single", built)
        val tags = JSONObject(built.json).getJSONArray("outbounds").objects().map { it.getString("tag") }
        assertFalse(AUTO in tags)
        val selector = JSONObject(built.json).getJSONArray("outbounds").objects().first { it.getString("tag") == "proxy" }
        assertEquals("s0", selector.getString("default"))
    }

    @Test
    fun iranianSitesGoDirect() {
        val built = Configs.build(listOf(server(0)), "id0", bypassIran = true)
        Configs.write("iran", built)
        val c = JSONObject(built.json)
        val rules = c.getJSONObject("route").getJSONArray("rules").objects()
        assertTrue(rules.any { it.optString("outbound") == "direct" && it.optJSONArray("rule_set")?.toString()?.contains("geoip-ir") == true })
        assertTrue(c.getJSONObject("dns").getJSONArray("rules").objects().any { it.optString("server") == "local" })
        assertEquals(2, c.getJSONObject("route").getJSONArray("rule_set").length())
    }

    @Test
    fun xrayServersAreASocksHopWithAPassword() {
        val xray = "x" to ShareLink.parse("vless://$uuid@x.example.com:443?type=xhttp&security=tls#X")
        val dropped = "y" to ShareLink.parse("vless://$uuid@y.example.com:443?type=xhttp&security=tls#Y")
        val input = BoxInput(
            listOf(server(0), xray, dropped),
            "x",
            listOf("id0", "x"),
            false,
            null,
            null,
            LocalAccess(9090, "", "secret"),
            LocalAccess(2080, "user", "pass"),
            xrayPorts = mapOf("x" to 20000),
            xrayAuth = LocalAccess(0, "xu", "xs"),
            directIps = listOf("203.0.113.9"),
        )
        val built = BoxConfig.build(input)
        Configs.write("xray", built)
        assertEquals("a server Xray couldn't take is left out", setOf("id0", "x"), built.tags.keys)
        val outbounds = JSONObject(built.json).getJSONArray("outbounds").objects().associateBy { it.getString("tag") }
        val hop = outbounds.getValue(built.tags.getValue("x"))
        assertEquals("socks", hop.getString("type"))
        assertEquals(20000, hop.getInt("server_port"))
        assertEquals("xu", hop.getString("username"))
        assertEquals("xs", hop.getString("password"))
        val rules = JSONObject(built.json).getJSONObject("route").getJSONArray("rules").objects()
        assertTrue(rules.any { it.optString("outbound") == "direct" && it.optJSONArray("ip_cidr")?.getString(0) == "203.0.113.9/32" })
    }

    @Test
    fun proxyChainArmanFirstThenPersonalConfig() {
        // Combined mode: sing-box personal servers detour through Arman, Arman alone is NOT a
        // selector choice (exit must be the personal server), there is no Auto, the chosen
        // chain config is the default, and Xray dials its server through Arman (dialerProxy).
        val xray = "x" to ShareLink.parse("vless://$uuid@x.example.com:444?type=xhttp&security=reality&pbk=AAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAA&sni=www.google.com&path=%2Fsignin#X")
        val input = BoxInput(
            listOf(server(0), xray), "x", listOf("id0", "x"), false, null, null,
            LocalAccess(9090, "", "secret"), LocalAccess(2080, "user", "pass"),
            xrayPorts = mapOf("x" to 20000), xrayAuth = LocalAccess(0, "xu", "xs"),
            chainPort = 10810, chainDefault = "x",
        )
        val built = BoxConfig.build(input)
        Configs.write("chain", built)
        val outbounds = JSONObject(built.json).getJSONArray("outbounds").objects().associateBy { it.getString("tag") }
        assertEquals("socks", outbounds.getValue(BoxConfig.CHAIN_TAG).getString("type"))
        assertEquals(10810, outbounds.getValue(BoxConfig.CHAIN_TAG).getInt("server_port"))
        assertEquals(BoxConfig.CHAIN_TAG, outbounds.getValue("s0").getString("detour"))
        assertFalse("Xray's local hop is not detoured in sing-box", outbounds.getValue(built.tags.getValue("x")).has("detour"))
        val choices = outbounds.getValue("proxy").getJSONArray("outbounds")
        assertFalse((0 until choices.length()).any { choices.getString(it) == BoxConfig.CHAIN_TAG })
        assertFalse(outbounds.containsKey(AUTO))
        assertEquals(built.tags.getValue("x"), outbounds.getValue("proxy").getString("default"))

        val xrayConfig = Xray.config(listOf(Xray.Entry(20000, xray.second.xray!!)), "xu", "xs", chainPort = 10810)
        val xOut = xrayConfig.getJSONArray("outbounds").objects().associateBy { it.getString("tag") }
        assertEquals("socks", xOut.getValue(Xray.CHAIN_TAG).getString("protocol"))
        assertEquals(
            Xray.CHAIN_TAG,
            xOut.getValue("out-0").getJSONObject("streamSettings").getJSONObject("sockopt").getString("dialerProxy"),
        )
    }

    @Test
    fun pattngProxyChainRoutingAndDns() {
        val first = server(0)
        val second = ShareLink.parse("socks5://203.0.113.70:1080#Second")
        val xrayFinal = "chain" to ShareLink.parse("vless://$uuid@final.example.com:443?type=xhttp&security=tls&path=%2Fx#Final")
        val wg = ShareLink.parse("wireguard://private%2Bkey%3D@wg.example.com:51820?publickey=public%2Bkey%3D&address=10.0.0.2%2F32#WG")
        val input = BoxInput(
            listOf(first, xrayFinal), "chain", listOf("id0"), false, null, null, null, null,
            xrayPorts = mapOf("chain" to 20000), xrayAuth = LocalAccess(0, "xu", "xs"),
            endpoints = listOf("wg" to JSONObject(wg.outbound.toString())),
            extraOutbounds = listOf("chain-step1" to JSONObject(second.outbound.toString()).put("detour", "id0")),
            selectableIds = setOf("id0", "wg", "chain"),
            xrayChainPrevious = mapOf("chain" to "chain-step1"),
            chainDialerPorts = mapOf("chain" to 20001),
            chainDialerAuth = LocalAccess(0, "xu", "xs"),
            directDomains = listOf("bank.example.ir"),
            proxyDomains = listOf("video.example.com"),
            remoteDns = "8.8.8.8",
        )
        val built = BoxConfig.build(input)
        Configs.write("pattng-chain", built)
        val c = JSONObject(built.json)
        val outbounds = c.getJSONArray("outbounds").objects().associateBy { it.getString("tag") }
        assertEquals(built.tags.getValue("id0"), outbounds.getValue(built.tags.getValue("chain-step1")).getString("detour"))
        val choices = outbounds.getValue("proxy").getJSONArray("outbounds")
        assertFalse((0 until choices.length()).any { choices.getString(it) == built.tags.getValue("chain-step1") })
        assertEquals(built.tags.getValue("chain"), outbounds.getValue("proxy").getString("default"))
        assertEquals("wireguard", c.getJSONArray("endpoints").getJSONObject(0).getString("type"))
        val inbounds = c.getJSONArray("inbounds").objects().associateBy { it.getString("tag") }
        assertEquals(20001, inbounds.getValue("chain-dialer-0").getInt("listen_port"))
        val rules = c.getJSONObject("route").getJSONArray("rules").objects()
        assertTrue(rules.any { it.optJSONArray("inbound")?.getString(0) == "chain-dialer-0" && it.optString("outbound") == built.tags.getValue("chain-step1") })
        assertTrue(rules.any { it.optJSONArray("domain_suffix")?.getString(0) == "bank.example.ir" && it.optString("outbound") == "direct" })
        assertTrue(rules.any { it.optJSONArray("domain_suffix")?.getString(0) == "video.example.com" && it.optString("outbound") == "proxy" })
        assertEquals("8.8.8.8", c.getJSONObject("dns").getJSONArray("servers").getJSONObject(0).getString("server"))

        val xrayConfig = Xray.config(
            listOf(Xray.Entry(20000, xrayFinal.second.xray!!, dialerPort = 20001)),
            "xu", "xs", dialerAuth = LocalAccess(0, "xu", "xs"),
        )
        val xOut = xrayConfig.getJSONArray("outbounds").objects().associateBy { it.getString("tag") }
        assertEquals(20001, xOut.getValue("dialer-0").getJSONObject("settings").getInt("port"))
        assertEquals("dialer-0", xOut.getValue("out-0").getJSONObject("streamSettings").getJSONObject("sockopt").getString("dialerProxy"))
    }

    @Test
    fun bridgesOwnProxyNeedsAPasswordAndUsesTheServer() {
        val c = JSONObject(Configs.build(listOf(server(0)), "id0").json)
        val inbound = c.getJSONArray("inbounds").objects().first { it.getString("tag") == "bridge-in" }
        assertEquals("127.0.0.1", inbound.getString("listen"))
        assertEquals("user", inbound.getJSONArray("users").getJSONObject(0).getString("username"))
        val rules = c.getJSONObject("route").getJSONArray("rules").objects()
        val viaProxy = rules.indexOfFirst { it.optJSONArray("inbound")?.getString(0) == "bridge-in" }
        val iran = rules.indexOfFirst { it.optJSONArray("domain_suffix") != null }
        assertTrue("Bridge's own requests skip the Iran rule", viaProxy in 0 until iran)
        assertEquals("secret", c.getJSONObject("experimental").getJSONObject("clash_api").getString("secret"))
    }

    @Test
    fun serverListRules() {
        val a = Server("a", "A", "vless://a")
        val s1 = Server("s1", "S1", "vless://1", "sub")
        val s2 = Server("s2", "S2", "vless://2", "sub")
        val b = Server("b", "B", "vless://b")
        val replaced = Servers.replace(listOf(a, s1, s2, b), "sub", listOf("vless://2", "vless://3"))
        assertEquals(listOf("a", "s2"), replaced.take(2).map { it.id })
        assertEquals("vless://3", replaced[2].link)
        assertEquals("b", replaced[3].id)
        assertNull(replaced.firstOrNull { it.id == "s1" })

        val fast = Server("f", "F", "vless://f", "public", 50)
        val slow = Server("o", "O", "vless://o", null, 900)
        val unknown = Server("u", "U", "vless://u")
        assertEquals(listOf("o", "u"), Servers.autoGroup(listOf(unknown, slow, fast), setOf("public"), 10).map { it.id })
        assertEquals(listOf("f"), Servers.autoGroup(listOf(fast), setOf("public"), 10).map { it.id })
    }
}
