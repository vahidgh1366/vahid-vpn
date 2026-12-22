package io.github.m4hdisa.bridge

import android.content.Context
import android.util.Log
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.IOException
import java.io.OutputStream
import java.net.HttpURLConnection
import java.net.InetSocketAddress
import java.net.DatagramSocket
import java.net.ServerSocket
import java.net.Socket
import java.net.URL
import java.net.URLEncoder
import java.time.Instant
import kotlin.math.ceil
import java.util.concurrent.atomic.AtomicReference

/** A Firefox VPN problem in the user's words: a string resource, and the details for the log. */
class FoxException(val res: Int, message: String) : IOException(message)

/**
 * Firefox VPN: Mozilla's free proxies (the VPN built into Firefox), reached through Arman VPN's
 * core (github.com/armanlife/arman-vpn-client, GPL-3.0), the way Bridge for Windows does. Bridge
 * ships the core's official Linux build unmodified, as libfox.so, runs it as a separate program,
 * drives it through its local control API (core/doc/DASHBOARD.md), and points sing-box at the
 * SOCKS5 port it opens. The user signs in with their own Mozilla account; the core keeps the
 * account in Bridge's folder. Not made, owned, sponsored or endorsed by Mozilla.
 */
object Fox {
    const val ID = "firefox"

    fun isFox(id: String) = id == ID

    /** Where people make a Mozilla account. */
    const val SIGNUP = "https://accounts.firefox.com/"

    /** The core's source, for its GPL credit. */
    const val SOURCE = "https://github.com/armanlife/arman-vpn-client"

    /** How many times an expired CAPTCHA starts the sign-in again by itself. */
    const val CAPTCHA_RETRIES = 3

    /** How often a sign-in in progress is asked for its step: a CAPTCHA has only about a minute. */
    const val SIGN_IN_POLL_MS = 700L

    data class Account(
        val id: String,
        val email: String,
        val status: String,
        val active: Boolean,
        val unlimited: Boolean,
        val limitBytes: Long?,
        val remainingBytes: Long?,
        val resetAt: String?,
    ) {
        val ready get() = status == "ready" || active
        val needsSignIn get() = status == "reauth_required"

        /** What is left this month, in percent, when there is a limit. */
        val share: Int? get() = if (unlimited || remainingBytes == null || limitBytes == null || limitBytes <= 0) null else (remainingBytes * 100 / limitBytes).toInt().coerceIn(0, 100)

        fun daysLeft(now: Long = System.currentTimeMillis()): Int? = resetAt?.let { at ->
            runCatching { ceil((Instant.parse(at).toEpochMilli() - now) / 86_400_000.0).toInt().coerceAtLeast(0) }.getOrNull()
        }
    }

    /** One of Mozilla's locations; pingMs -1 is one that didn't answer the last test. */
    data class Location(val code: String, val name: String, val city: String?, val pingMs: Int?)

    /** A sign-in in progress: `step` says what it needs from the user next. */
    data class SignIn(val id: String, val step: String, val message: String?, val error: String?, val errorCode: String?, val captcha: String?) {
        val finished get() = step == "done" || step == "failed" || step == "cancelled"

        /** The question this step asks, if it asks one. */
        val asks get() = step in QUESTIONS
    }

    val QUESTIONS = setOf("need_email_code", "need_totp", "need_unblock_code", "need_captcha")

    fun accounts(json: JSONObject): List<Account> {
        val list = json.optJSONArray("accounts") ?: return emptyList()
        return (0 until list.length()).map { i ->
            val a = list.getJSONObject(i)
            val usage = a.optJSONObject("usage") ?: JSONObject()
            Account(
                a.opt("id").toString(),
                a.optString("email").ifEmpty { a.optString("name") },
                a.optString("status"),
                a.optBoolean("active"),
                usage.optBoolean("unlimited"),
                usage.longOrNull("limit_bytes"),
                usage.longOrNull("remaining_bytes"),
                usage.optString("reset_at").ifEmpty { null },
            )
        }
    }

    /** Mozilla's locations, without the core's own "REC" entry: Bridge offers Recommended itself. */
    fun locations(text: String): List<Location> {
        val trimmed = text.trim()
        val list = if (trimmed.startsWith("[")) JSONArray(trimmed) else JSONObject(trimmed).optJSONArray("locations") ?: JSONArray()
        return (0 until list.length()).map { list.getJSONObject(it) }
            .filter { it.optString("code").uppercase() != "REC" && it.optString("code").isNotEmpty() }
            .map { l ->
                val ping = if (l.has("ping_ms") && !l.isNull("ping_ms")) l.optInt("ping_ms") else if (l.optString("ping_error").isNotEmpty()) -1 else null
                Location(l.optString("code").uppercase(), l.optString("name").ifEmpty { l.optString("code") }, l.optString("city").trim().ifEmpty { null }, ping)
            }
    }

    /**
     * Locations the core hasn't measured get the last ping Bridge saw (`saved`, by country code);
     * the ones it has measured replace what was saved. Returns what to show and what to keep.
     */
    fun withSavedPings(locations: List<Location>, saved: Map<String, Int>): Pair<List<Location>, Map<String, Int>> {
        val keep = saved.toMutableMap()
        val shown = locations.map { l ->
            if (l.pingMs != null) {
                keep[l.code] = l.pingMs
                l
            } else {
                saved[l.code]?.let { l.copy(pingMs = it) } ?: l
            }
        }
        return shown to keep
    }

    /** A location's city, unless it only repeats the country ("Argentina, Argentina"). */
    fun cityOf(location: Location, countryName: String): String? {
        val city = location.city ?: return null
        val names = listOf(location.name, countryName).map { it.lowercase() }
        return city.takeUnless { c -> names.any { it.contains(c.lowercase()) } }
    }

    fun signIn(json: JSONObject) = SignIn(
        json.opt("id").toString(),
        json.optString("step"),
        json.optString("message").ifEmpty { null },
        json.optString("error").ifEmpty { null },
        json.optString("error_code").ifEmpty { null },
        json.optString("captcha").takeIf { it.startsWith("data:image/") },
    )

    /** "127.0.0.1:10810" -> 10810. */
    fun portOf(listen: String?, fallback: Int): Int = listen?.substringAfterLast(':')?.toIntOrNull()?.takeIf { it in 1..65535 } ?: fallback

    /** A listen address with only its port replaced; the core API is loopback-only here. */
    fun listenWithPort(listen: String?, port: Int): String {
        val host = listen?.substringBeforeLast(':', "")?.takeIf { it.isNotBlank() } ?: "127.0.0.1"
        return "$host:$port"
    }

    /** The preferred port, or the first free one above it, never one already reserved. */
    fun freePortNear(preferred: Int, reserved: Set<Int> = emptySet(), isFree: (Int) -> Boolean): Int {
        val start = preferred.coerceIn(1024, 65535)
        for (port in start..minOf(65535, start + 500)) {
            if (port !in reserved && isFree(port)) return port
        }
        for (port in 20000..65535) {
            if (port !in reserved && isFree(port)) return port
        }
        throw IOException("No free local port for Firefox VPN")
    }

    /**
     * Gives this install dashboard/proxy ports that are actually free. The main and test apps
     * can be installed together, and another copy may already hold the core defaults
     * (10820/10810); only this app reads these internal ports, so moving them is safe.
     */
    fun configWithFreePorts(
        config: JSONObject,
        dashboardFree: (Int) -> Boolean,
        proxyFree: (Int) -> Boolean,
    ): Pair<JSONObject, Int> {
        val dashboard = config.optJSONObject("dashboard") ?: JSONObject().also { config.put("dashboard", it) }
        val proxy = config.optJSONObject("proxy") ?: JSONObject().also { config.put("proxy", it) }
        val dashboardPort = freePortNear(portOf(dashboard.optString("listen"), 10820), isFree = dashboardFree)
        val proxyPort = freePortNear(portOf(proxy.optString("listen"), 10810), reserved = setOf(dashboardPort), isFree = proxyFree)
        dashboard.put("listen", listenWithPort(dashboard.optString("listen"), dashboardPort))
        proxy.put("listen", listenWithPort(proxy.optString("listen"), proxyPort))
        return config to dashboardPort
    }

    private fun JSONObject.longOrNull(key: String): Long? = if (has(key) && !isNull(key)) optLong(key) else null
}

/**
 * Runs Arman VPN's core and talks to it. One per app process: the Servers page uses it for
 * accounts and locations, the VPN service to connect. With "-app" the core lives as long as its
 * standard input stays open, so it ends with Bridge's process.
 */
class FoxCore private constructor(context: Context) {
    private val appContext = context.applicationContext
    private val exe = File(context.applicationInfo.nativeLibraryDir, "libfox.so")
    private val dir = File(context.filesDir, "fox")
    private val log = File(context.filesDir, LOG_FILE)
    private var process: Process? = null
    private var stdin: OutputStream? = null
    private var token = ""
    private var panelPort = 10820

    val installed get() = exe.exists()

    @Synchronized
    private fun ensure() {
        val running = process?.let { p -> runCatching { p.exitValue() }.isFailure } == true
        if (running && token.isNotEmpty()) return
        // A core left by an earlier process of this same install can still serve its own
        // data folder. Reuse it instead of starting a second copy into its dashboard port.
        if (tryExistingCore()) return
        start()
    }

    /** True when the token/config in this install's folder reaches a live core. */
    private fun tryExistingCore(): Boolean {
        val tokenFile = File(dir, "local-api.token")
        if (!tokenFile.exists()) return false
        val savedToken = runCatching { tokenFile.readText().trim() }.getOrDefault("")
        if (savedToken.isEmpty()) return false
        val savedPort = runCatching {
            Fox.portOf(JSONObject(File(dir, "config.json").readText()).optJSONObject("dashboard")?.optString("listen"), 10820)
        }.getOrDefault(10820)
        token = savedToken
        panelPort = savedPort
        if (runCatching { call("GET", "/api/status", timeoutMs = 2_000) }.isSuccess) return true
        token = ""
        return false
    }

    private fun tcpFree(port: Int): Boolean = runCatching {
        ServerSocket().use { socket ->
            socket.reuseAddress = false
            socket.bind(InetSocketAddress("127.0.0.1", port))
        }
        true
    }.getOrDefault(false)

    private fun proxyFree(port: Int): Boolean = tcpFree(port) && runCatching {
        DatagramSocket(null).use { socket ->
            socket.reuseAddress = false
            socket.bind(InetSocketAddress("127.0.0.1", port))
        }
        true
    }.getOrDefault(false)

    /** Moves internal dashboard/proxy listeners off ports held by another app/copy. */
    private fun preparePorts() {
        dir.mkdirs()
        val configFile = File(dir, "config.json")
        val config = runCatching { JSONObject(configFile.readText()) }.getOrDefault(JSONObject())
        val oldDashboard = Fox.portOf(config.optJSONObject("dashboard")?.optString("listen"), 10820)
        val oldProxy = Fox.portOf(config.optJSONObject("proxy")?.optString("listen"), 10810)
        val (updated, dashboardPort) = Fox.configWithFreePorts(config, ::tcpFree, ::proxyFree)
        panelPort = dashboardPort
        val proxyPort = Fox.portOf(updated.optJSONObject("proxy")?.optString("listen"), 10810)
        if (!configFile.exists() || dashboardPort != oldDashboard || proxyPort != oldProxy) {
            configFile.writeText(updated.toString())
            if (dashboardPort != oldDashboard || proxyPort != oldProxy) {
                note("Firefox VPN local ports moved: dashboard $oldDashboard->$dashboardPort, proxy $oldProxy->$proxyPort")
            }
        }
    }

    private fun clearProcess(p: Process? = process) {
        if (process === p) {
            process = null
            stdin = null
            token = ""
        }
    }

    private fun stopOwnProcess(p: Process) {
        runCatching { p.outputStream.close() }
        runCatching { p.destroy() }
        clearProcess(p)
    }

    private fun start() {
        if (!installed) throw FoxException(R.string.fox_missing, "This build has no Firefox VPN core")
        dir.mkdirs()
        if (log.length() > MAX_LOG) log.delete()
        var lastFailure = ""
        // The preflight normally moves a taken port before launch. Retry only for the
        // small race where another process takes it between that check and core startup.
        for (attempt in 1..3) {
            preparePorts()
            val tokenFile = File(dir, "local-api.token")
            val before = if (tokenFile.exists()) tokenFile.lastModified() else 0L
            token = ""
            val builder = ProcessBuilder(exe.path, "-app", "-data-dir", dir.path).directory(dir).redirectErrorStream(true)
            // The same roots the Arman app gives its in-process core (core/mobile/roots.go): the
            // updatable APEX store Android itself uses, the system store, user-added roots, and
            // the GlobalSign roots older stores lack. The system store alone can fail verifying
            // Mozilla's relay chain while sign-in still works.
            val roots = File(dir, "extra-roots.pem")
            runCatching { appContext.assets.open("fox-extra-roots.pem").use { input -> roots.outputStream().use { input.copyTo(it) } } }
            builder.environment()["SSL_CERT_DIR"] = "/apex/com.android.conscrypt/cacerts:/system/etc/security/cacerts:/data/misc/keychain/certs-added"
            if (roots.exists()) builder.environment()["SSL_CERT_FILE"] = roots.path
            builder.environment()["HOME"] = dir.path
            builder.environment()["TMPDIR"] = appContext.cacheDir.path
            val p = builder.start()
            process = p
            stdin = p.outputStream
            val failure = AtomicReference("")
            Thread {
                runCatching {
                    p.inputStream.bufferedReader().useLines { lines ->
                        lines.forEach { line ->
                            val text = line.trim()
                            if (text.isEmpty()) return@forEach
                            if (text.startsWith("app-error:")) failure.set(text.removePrefix("app-error:").trim())
                            note(text)
                        }
                    }
                }
            }.apply { isDaemon = true }.start()
            val deadline = System.currentTimeMillis() + START_MS
            while (System.currentTimeMillis() < deadline) {
                val code = runCatching { p.exitValue() }.getOrNull()
                if (code != null) {
                    lastFailure = failure.get()
                    clearProcess(p)
                    // Exit code 3: another copy already serves this folder; reuse it if its API answers.
                    if (code == 3 && tryExistingCore()) return
                    if (code == 4 || lastFailure.startsWith("dashboard_port_in_use")) {
                        if (attempt < 3) {
                            Thread.sleep(300)
                            break
                        }
                    }
                    throw FoxException(
                        R.string.fox_could_not_start,
                        "The Firefox VPN core could not start${if (lastFailure.isNotEmpty()) ": $lastFailure" else ""} (exit code $code)",
                    )
                }
                if (tokenFile.exists() && tokenFile.lastModified() > before) {
                    token = tokenFile.readText().trim()
                    panelPort = runCatching {
                        Fox.portOf(JSONObject(File(dir, "config.json").readText()).optJSONObject("dashboard")?.optString("listen"), panelPort)
                    }.getOrDefault(panelPort)
                    if (runCatching { call("GET", "/api/status") }.isSuccess) return
                }
                Thread.sleep(300)
            }
            if (process === p) {
                // Do not leave a half-started core holding ports for the next retry.
                stopOwnProcess(p)
                throw FoxException(R.string.fox_could_not_start, "The Firefox VPN core did not answer in time")
            }
        }
        throw FoxException(
            R.string.fox_could_not_start,
            "The Firefox VPN core could not start${if (lastFailure.isNotEmpty()) ": $lastFailure" else ""}",
        )
    }

    private fun call(method: String, path: String, body: JSONObject? = null, timeoutMs: Int = 15_000): String {
        val c = URL("http://127.0.0.1:$panelPort$path").openConnection() as HttpURLConnection
        try {
            c.requestMethod = method
            c.connectTimeout = 5_000
            c.readTimeout = timeoutMs
            c.setRequestProperty("X-Local-Token", token)
            // The core refuses any change that isn't marked JSON, a DELETE with no body too.
            if (method != "GET") c.setRequestProperty("Content-Type", "application/json")
            if (body != null) {
                c.doOutput = true
                c.outputStream.use { it.write(body.toString().toByteArray()) }
            }
            val code = c.responseCode
            val text = (if (code >= 400) c.errorStream else c.inputStream)?.use { it.readBytes().toString(Charsets.UTF_8) } ?: ""
            if (code >= 400) {
                val error = runCatching { JSONObject(text).optString("error") }.getOrNull().orEmpty()
                throw IOException(error.ifEmpty { "Firefox VPN core: $code" })
            }
            return text
        } finally {
            c.disconnect()
        }
    }

    private fun api(method: String, path: String, body: JSONObject? = null, timeoutMs: Int = 15_000): String {
        ensure()
        return call(method, path, body, timeoutMs)
    }

    private fun json(text: String) = if (text.isBlank()) JSONObject() else JSONObject(text)

    fun accounts(): List<Fox.Account> = Fox.accounts(json(api("GET", "/api/accounts")))

    fun locations(): List<Fox.Location> = runCatching { withSavedPings(Fox.locations(api("GET", "/api/locations"))) }.getOrDefault(emptyList())

    private val pingsFile get() = File(dir, PINGS_FILE)

    /**
     * The core forgets its pings when it restarts: a location it hasn't measured since shows the
     * last one Bridge saw, kept in Firefox VPN's folder. As on Windows (withSavedPings in firefox.ts).
     */
    @Synchronized
    private fun withSavedPings(locations: List<Fox.Location>): List<Fox.Location> {
        val saved = runCatching {
            val o = JSONObject(pingsFile.readText())
            o.keys().asSequence().associateWith { o.getInt(it) }
        }.getOrDefault(emptyMap())
        val (shown, keep) = Fox.withSavedPings(locations, saved)
        if (keep != saved) runCatching { dir.mkdirs(); pingsFile.writeText(JSONObject(keep).toString()) }
        return shown
    }

    /**
     * Measures each location, up to two minutes. Connected, through the tunnel; not connected, the
     * core takes a pass of its own from the accounts. `fresh` measures the slow ones again too.
     */
    fun pingLocations(fresh: Boolean): List<Fox.Location> {
        // The measurement needs the same core settings a connect does: WARP may carry it to
        // Mozilla on a filtered network, and a stale upstream proxy left by an earlier tunnel
        // would both block that and send the measurement to a dead port. Without this the
        // locations showed no ping at all on a filtered line.
        prepareCore()
        var proxyOff = true
        runCatching {
            val state = json(api("GET", "/api/status")).optJSONObject("state")?.optString("phase").orEmpty()
            proxyOff = state == "off" || state.isEmpty()
            if (proxyOff) setThrough(null)
        }
        api("POST", "/api/locations/ping", JSONObject().put("fresh", fresh), 300_000)
        val direct = locations()
        if (!proxyOff || direct.any { (it.pingMs ?: -1) > 0 }) return direct
        // No location answered directly and the core's own WARP engine is not beside it in
        // this app, so measure again with the core dialing through Bridge's Free WARP.
        val runner = WarpRunner(appContext, File(appContext.filesDir, BridgeVpnService.WARP_LOG_FILE))
        if (!runner.available) return direct
        note("Firefox VPN: no location answered directly; measuring through Free WARP")
        val opened = runCatching { runner.openApart { false } }.getOrNull() ?: return direct
        return try {
            setThrough(opened.port)
            api("POST", "/api/locations/ping", JSONObject().put("fresh", true), 300_000)
            locations()
        } catch (e: Exception) {
            note("Firefox VPN: measuring through Free WARP failed (${e.message})")
            direct
        } finally {
            runCatching { setThrough(null) }
            opened.stop()
        }
    }

    fun signIn(email: String, password: String): Fox.SignIn = Fox.signIn(json(api("POST", "/api/signin", JSONObject().put("email", email).put("password", password))))

    fun signInStep(id: String): Fox.SignIn = Fox.signIn(json(api("GET", "/api/signin/${enc(id)}")))

    fun signInAnswer(id: String, value: String): Fox.SignIn = Fox.signIn(json(api("POST", "/api/signin/${enc(id)}", JSONObject().put("value", value))))

    fun signInCancel(id: String) {
        runCatching { api("DELETE", "/api/signin/${enc(id)}") }
    }

    /** Makes `id` the account in use; a running proxy moves to it. */
    fun activateAccount(id: String) {
        api("POST", "/api/accounts/${enc(id)}/activate", JSONObject())
    }

    fun removeAccount(id: String) {
        api("DELETE", "/api/accounts/${enc(id)}")
    }

    /**
     * Turns the proxy on in `country` (empty: Mozilla's recommended one) and returns its local
     * SOCKS port once a request gets through it.
     */
    fun connect(country: String, through: Int? = null, cancelled: () -> Boolean, timeoutMs: Long = CONNECT_MS): Int {
        val ready = accounts().filter { it.ready }
        if (ready.isEmpty()) throw FoxException(R.string.fox_sign_in_first, "Sign in to Firefox VPN first")
        // A signed-in account that was never made active leaves the core with no usable account.
        if (ready.none { it.active }) runCatching { activateAccount(ready.first().id) }
        prepareCore()
        setThrough(through)
        api("POST", "/api/location", JSONObject().put("country", country))
        api("POST", "/api/power", JSONObject().put("on", true))
        val started = System.currentTimeMillis()
        val deadline = started + timeoutMs
        while (System.currentTimeMillis() < deadline) {
            if (cancelled()) throw IOException("cancelled")
            val s = json(api("GET", "/api/status"))
            val failure = s.opt("connect_failure")
            // A failure left by the previous attempt is cleared as this connect starts; reading
            // it in the first seconds would fail this attempt for the last one's reason.
            if (System.currentTimeMillis() - started > 20_000 && failure != null && failure != JSONObject.NULL && failure.toString().isNotEmpty()) {
                val why = (failure as? JSONObject)?.let { it.optString("message").ifEmpty { it.optString("code") } } ?: failure.toString()
                throw FoxException(R.string.fox_could_not_connect, "Firefox VPN could not connect: $why")
            }
            val port = Fox.portOf(s.optJSONObject("proxy")?.optString("listen"), 10810)
            if (works(port)) {
                note("Firefox VPN connected${if (country.isNotEmpty()) " in $country" else ""} (local SOCKS $port)")
                return port
            }
            Thread.sleep(1_500)
        }
        throw FoxException(R.string.fox_could_not_connect, "Firefox VPN did not connect in time")
    }

    /**
     * The core settings Mozilla needs on a filtered network, as the Arman app leaves them:
     * its built-in WARP engine may carry the core to Mozilla when Mozilla is blocked directly
     * (warp_enabled, never warp_only, which would exit through WARP instead of Mozilla), and
     * ports Mozilla does not carry (a personal server on 444, say) go through that WARP engine
     * (warp_other_ports) instead of being refused. The engine itself is libaether.so beside
     * libfox.so; the patched core finds it there.
     */
    private fun prepareCore() {
        runCatching {
            val config = json(api("GET", "/api/settings")).optJSONObject("config") ?: return
            var changed = false
            config.optJSONObject("network")?.let { network ->
                if (!network.optBoolean("warp_enabled")) { network.put("warp_enabled", true); changed = true }
                if (network.optBoolean("warp_only")) { network.put("warp_only", false); changed = true }
            }
            // Like the Arman app on Android (neverSleep): the proxy keeps its connection to
            // Mozilla while it is on instead of sleeping after 15 idle minutes.
            config.optJSONObject("proxy")?.let { proxy ->
                if (proxy.optString("idle_sleep") != "0s") { proxy.put("idle_sleep", "0s"); changed = true }
            }
            config.optJSONObject("routing")?.let { routing ->
                if (!routing.optBoolean("warp_other_ports")) { routing.put("warp_other_ports", true); changed = true }
            }
            if (changed) api("PUT", "/api/settings", JSONObject().put("config", config))
        }
    }

    /** Sends everything the core dials through the local SOCKS proxy on `port` (another tunnel), or straight out again without one. As on Windows (setThrough in firefox.ts). */
    private fun setThrough(port: Int?) {
        val config = json(api("GET", "/api/settings")).optJSONObject("config")
        val network = config?.optJSONObject("network")
        if (network == null) {
            if (port != null) throw IOException("this Firefox VPN core can't run inside another tunnel")
            return
        }
        val address = port?.let { "127.0.0.1:$it" }.orEmpty()
        if (network.optBoolean("upstream_proxy_enabled") == (port != null) && (port == null || network.optString("upstream_proxy") == address)) return
        network.put("upstream_proxy_enabled", port != null).put("upstream_proxy", address)
        api("PUT", "/api/settings", JSONObject().put("config", config))
    }

    /** Turns the proxy off; the core keeps running for the Servers page. */
    fun disconnect() {
        if (token.isEmpty()) return
        runCatching { call("POST", "/api/power", JSONObject().put("on", false)) }
        // An upstream proxy set for a tunnel Firefox ran inside must not stay behind: it would
        // send the next connect and the location pings to a port nothing listens on any more.
        runCatching { setThrough(null) }
    }

    /** A real request through the core's SOCKS port: SOCKS5, then HTTP to Google's 204 check. */
    private fun works(port: Int): Boolean = runCatching {
        Socket().use { s ->
            s.connect(InetSocketAddress("127.0.0.1", port), 3_000)
            s.soTimeout = 10_000
            val out = s.getOutputStream()
            val input = s.getInputStream()
            out.write(byteArrayOf(5, 1, 0))
            if (input.read() != 5 || input.read() != 0) return false
            val host = "connectivitycheck.gstatic.com".toByteArray()
            out.write(byteArrayOf(5, 1, 0, 3, host.size.toByte()) + host + byteArrayOf(0, 80))
            val reply = ByteArray(10)
            var n = 0
            while (n < 4) n += input.read(reply, n, 4 - n).also { if (it < 0) return false }
            if (reply[1].toInt() != 0) return false
            // The rest of the reply: the bound address, by its type.
            val skip = when (reply[3].toInt()) {
                1 -> 6
                4 -> 18
                else -> input.read() + 2
            }
            repeat(skip) { input.read() }
            out.write("GET /generate_204 HTTP/1.1\r\nHost: connectivitycheck.gstatic.com\r\nConnection: close\r\n\r\n".toByteArray())
            input.bufferedReader().readLine()?.contains(" 204") == true
        }
    }.getOrDefault(false)

    private fun enc(s: String) = URLEncoder.encode(s, "UTF-8")

    @Volatile private var lastNote = ""
    @Volatile private var lastNoteAt = 0L

    private fun note(text: String) {
        // The core repeats "connected" on every status poll; log it once a minute.
        val now = System.currentTimeMillis()
        if (text == lastNote && now - lastNoteAt < 60_000) return
        lastNote = text; lastNoteAt = now
        runCatching { log.appendText("[firefox] $text\n") }
        Log.i(TAG, text)
    }

    companion object {
        const val LOG_FILE = "fox.log"
        private const val PINGS_FILE = "bridge-pings.json"
        private const val TAG = "Bridge"
        private const val START_MS = 20_000L
        // On a filtered network the core first searches for a WARP gateway to reach Mozilla
        // through, which alone can take two minutes; 60 s gave up before it ever got there.
        private const val CONNECT_MS = 200_000L
        private const val MAX_LOG = 256 * 1024L

        @Volatile
        private var instance: FoxCore? = null

        fun get(context: Context): FoxCore = instance ?: synchronized(this) {
            instance ?: FoxCore(context.applicationContext).also { instance = it }
        }

        fun isAvailable(context: Context) = File(context.applicationInfo.nativeLibraryDir, "libfox.so").exists()
    }
}
