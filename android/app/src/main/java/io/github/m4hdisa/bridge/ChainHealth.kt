package io.github.m4hdisa.bridge

import org.json.JSONObject
import java.io.DataInputStream
import java.net.DatagramPacket
import java.net.DatagramSocket
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.Socket

/**
 * Chain health checks, run through the live connection's local proxy so they
 * measure the path apps actually take: DNS, UDP, IPv6, exit IP, and whether
 * the setup can fall back to a direct connection (fail-closed).
 */
object ChainHealth {
    enum class Status { Ok, Warn, Fail, Unknown }

    data class Item(val key: String, val status: Status, val detail: String)

    data class Report(val items: List<Item>, val at: Long = System.currentTimeMillis()) {
        val worst: Status get() = when {
            items.any { it.status == Status.Fail } -> Status.Fail
            items.any { it.status == Status.Warn } -> Status.Warn
            items.any { it.status == Status.Unknown } -> Status.Unknown
            else -> Status.Ok
        }
    }

    /** What the fail-closed verdict is based on; pure, so tests can check it. */
    data class Setup(
        val connected: Boolean,
        val perApp: Boolean,
        val bypassIran: Boolean,
        val directDomains: Int,
        val ipv6Enabled: Boolean,
        val proxyOnly: Boolean,
    )

    fun failClosed(setup: Setup): Item {
        if (!setup.connected) return Item("failClosed", Status.Unknown, "not connected")
        val leaks = mutableListOf<String>()
        if (setup.proxyOnly) leaks += "proxy-only mode: apps that ignore the proxy go direct"
        if (setup.perApp) leaks += "per-app mode: apps outside the list go direct"
        if (setup.bypassIran) leaks += "Iran bypass sends Iranian sites direct"
        if (setup.directDomains > 0) leaks += "${setup.directDomains} direct domain rule(s)"
        return if (leaks.isEmpty()) {
            Item(
                "failClosed", Status.Ok,
                "route final is the proxy selector and no direct rules are on; " +
                    "a leak from outside the app cannot be proven from inside it",
            )
        } else {
            Item("failClosed", Status.Warn, leaks.joinToString("; "))
        }
    }

    fun ipv6Verdict(setup: Setup, exitIpv6: String?): Item = when {
        !setup.connected -> Item("ipv6", Status.Unknown, "not connected")
        exitIpv6 != null -> Item("ipv6", Status.Ok, "IPv6 exit $exitIpv6")
        !setup.ipv6Enabled -> Item("ipv6", Status.Ok, "IPv6 is rejected inside the VPN, so it cannot leak")
        else -> Item("ipv6", Status.Warn, "IPv6 is allowed but no IPv6 exit answered; check the server carries it")
    }

    /** Runs every probe through [proxy]. Blocking; call off the main thread. */
    fun run(proxy: LocalAccess?, setup: Setup): Report {
        if (proxy == null || !setup.connected) {
            return Report(
                listOf(
                    Item("dns", Status.Unknown, "not connected"),
                    Item("udp", Status.Unknown, "not connected"),
                    ipv6Verdict(setup, null),
                    Item("exit", Status.Unknown, "not connected"),
                    failClosed(setup),
                ),
            )
        }
        val dns = runCatching {
            val page = Net.through(proxy, "https://dns.google/resolve?name=example.com&type=A", 8_000)
            val answer = JSONObject(page.body).optJSONArray("Answer")
            val ip = answer?.optJSONObject(0)?.optString("data").orEmpty()
            if (page.ok && ip.isNotEmpty()) Item("dns", Status.Ok, "example.com -> $ip (DoH through the tunnel)")
            else Item("dns", Status.Fail, "DNS-over-HTTPS answered HTTP ${page.code} with no record")
        }.getOrElse { Item("dns", Status.Fail, "DNS check failed: ${it.message ?: it.javaClass.simpleName}") }

        val udp = if (udpThroughProxy(proxy)) {
            Item("udp", Status.Ok, "UDP DNS query answered through the tunnel")
        } else {
            Item("udp", Status.Warn, "UDP did not answer; QUIC and calls may fall back to TCP")
        }

        val exitIpv6 = runCatching {
            Net.through(proxy, "https://api6.ipify.org", 8_000).body.trim()
                .takeIf { it.contains(':') }
        }.getOrNull()

        val exit = runCatching {
            val body = Net.through(proxy, "https://www.cloudflare.com/cdn-cgi/trace", 8_000).body
            val fields = body.lines().associate { it.substringBefore('=') to it.substringAfter('=', "") }
            val ip = fields["ip"].orEmpty()
            val loc = fields["loc"].orEmpty()
            if (ip.isNotEmpty()) Item("exit", Status.Ok, "$ip${if (loc.isNotEmpty()) " ($loc)" else ""}")
            else Item("exit", Status.Fail, "exit check answered without an IP")
        }.getOrElse { Item("exit", Status.Fail, "exit check failed: ${it.message ?: it.javaClass.simpleName}") }

        return Report(listOf(dns, udp, ipv6Verdict(setup, exitIpv6), exit, failClosed(setup)))
    }

    /** SOCKS5 UDP ASSOCIATE (with the proxy's password) carrying one DNS question to 8.8.8.8. */
    fun udpThroughProxy(proxy: LocalAccess, timeoutMs: Int = 4_000): Boolean = try {
        Socket().use { socket ->
            socket.connect(InetSocketAddress("127.0.0.1", proxy.port), timeoutMs)
            socket.soTimeout = timeoutMs
            val out = socket.outputStream
            val input = DataInputStream(socket.inputStream)
            // Offer no-auth and user/pass; sing-box mixed inbound wants the password.
            out.write(byteArrayOf(5, 2, 0, 2)); out.flush()
            if (input.readUnsignedByte() != 5) return false
            when (input.readUnsignedByte()) {
                0 -> Unit
                2 -> {
                    val user = proxy.user.toByteArray(Charsets.UTF_8)
                    val pass = proxy.secret.toByteArray(Charsets.UTF_8)
                    out.write(byteArrayOf(1, user.size.toByte()) + user + byteArrayOf(pass.size.toByte()) + pass)
                    out.flush()
                    if (input.readUnsignedByte() != 1 || input.readUnsignedByte() != 0) return false
                }
                else -> return false
            }
            out.write(byteArrayOf(5, 3, 0, 1, 0, 0, 0, 0, 0, 0)); out.flush()
            input.readUnsignedByte()
            if (input.readUnsignedByte() != 0) return false
            input.readUnsignedByte()
            val type = input.readUnsignedByte()
            val address = when (type) {
                1 -> ByteArray(4).also { input.readFully(it) }.joinToString(".") { (it.toInt() and 0xFF).toString() }
                3 -> ByteArray(input.readUnsignedByte()).also { input.readFully(it) }.toString(Charsets.US_ASCII)
                4 -> ByteArray(16).also { input.readFully(it) }.let { InetAddress.getByAddress(it).hostAddress }
                else -> return false
            }
            val relayPort = input.readUnsignedShort()
            val name = byteArrayOf(7) + "example".toByteArray() + byteArrayOf(3) + "com".toByteArray() + byteArrayOf(0, 0, 1, 0, 1)
            val question = byteArrayOf(0, 0, 0, 1, 8, 8, 8, 8, 0, 53) +
                byteArrayOf(0x42, 0x52, 1, 0, 0, 1, 0, 0, 0, 0, 0, 0) + name
            DatagramSocket(0, InetAddress.getByName("127.0.0.1")).use { udp ->
                udp.soTimeout = timeoutMs / 2
                val answer = DatagramPacket(ByteArray(1500), 1500)
                val relay = InetSocketAddress(address, relayPort)
                (1..2).any {
                    udp.send(DatagramPacket(question, question.size, relay))
                    runCatching { udp.receive(answer) }.isSuccess &&
                        answer.length > 12 && answer.data[10] == 0x42.toByte() && answer.data[11] == 0x52.toByte()
                }
            }
        }
    } catch (_: Exception) {
        false
    }
}
