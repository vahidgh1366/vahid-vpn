package io.github.m4hdisa.bridge

import android.content.Context
import android.os.Build
import java.io.File
import java.io.IOException
import java.util.concurrent.CopyOnWriteArraySet

/**
 * Runs one independent PattNG-style AETHER profile with the bundled Aether core.
 * Each profile identity lives in its own folder, so it never overwrites Free WARP's account.
 */
class AetherRunner(private val context: Context, private val log: File) {
    private val libs = context.applicationInfo.nativeLibraryDir
    private val aether = File(libs, "libaether.so")
    private val psiphon = File(libs, "libpsiphon.so")
    private val processes = CopyOnWriteArraySet<Process>()

    val available: Boolean get() = Build.VERSION.SDK_INT >= Warp.MIN_SDK && aether.exists()

    private fun identityDir(profile: AetherProfile): File {
        val raw = profile.fields["identity"].orEmpty().ifEmpty { profile.remarks }
        val safe = raw.replace(Regex("[^A-Za-z0-9._-]"), "_").take(80).ifEmpty { "profile" }
        return File(context.filesDir, "aether-profiles/$safe").apply { mkdirs() }
    }

    private fun configFile(profile: AetherProfile): File = File(identityDir(profile), "aether.toml")

    private fun note(text: String) {
        runCatching { log.appendText("[aether-profile] $text\n") }
    }

    private fun launch(args: List<String>, env: Map<String, String>, label: String): Process {
        if (!available) throw IOException("AETHER needs Android 10 or newer and the bundled Aether core")
        val builder = ProcessBuilder(listOf(aether.path) + args)
            .directory(context.filesDir)
            .redirectErrorStream(true)
        builder.environment().putAll(env)
        val process = builder.start()
        processes += process
        Thread {
            runCatching {
                process.inputStream.bufferedReader().useLines { lines ->
                    lines.forEach { line -> note("$label: $line") }
                }
            }
            processes -= process
        }.apply { isDaemon = true }.start()
        return process
    }

    /** Get new WARP keys for this profile only. [mode] is all/masque/wg/gool/gool-classic/mim. */
    fun register(profile: AetherProfile, mode: String, upstreamPort: Int? = null) {
        val cleanMode = mode.lowercase().ifEmpty { profile.registerMode() }
        require(cleanMode in setOf("all", "masque", "wg", "gool", "gool-classic", "mim")) { "Unknown WARP key mode" }
        val config = configFile(profile)
        val args = mutableListOf("--register", cleanMode)
        if (upstreamPort != null) args += listOf("--upstream", "socks5://127.0.0.1:$upstreamPort")
        args += listOf("--config", config.path)
        note("Getting new WARP keys ($cleanMode) for ${profile.remarks}")
        val process = launch(args, profile.environment(), "register")
        val deadline = System.currentTimeMillis() + REGISTER_TIMEOUT_MS
        while (process.isAlive && System.currentTimeMillis() < deadline) Thread.sleep(250)
        if (process.isAlive) {
            process.destroy()
            throw IOException("Getting WARP keys timed out")
        }
        val code = process.exitValue()
        if (code != 0) throw IOException("Getting WARP keys failed (exit $code); see the connection log")
        note("WARP keys ready for ${profile.remarks}")
    }

    fun hasIdentity(profile: AetherProfile): Boolean {
        val dir = identityDir(profile)
        return dir.listFiles()?.any { it.isFile && it.length() > 0 && it.name.contains("aether") } == true
    }

    /**
     * Starts the profile and returns its local SOCKS port only after a real request passes.
     * [upstreamPort] is the previous Proxy Chain member, exposed by sing-box as SOCKS.
     */
    fun start(profile: AetherProfile, localPort: Int, upstreamPort: Int? = null, timeoutMs: Long = START_TIMEOUT_MS): Int {
        if (!hasIdentity(profile)) register(profile, profile.registerMode(), upstreamPort)
        val psiphonMode = profile.fields["psiphon"].orEmpty().ifEmpty { "off" }
        val psiphonPort = if (psiphonMode == "inside") freeLocalPort() else null
        val args = profile.args(
            localPort = localPort,
            configFile = configFile(profile).path,
            psiphonBin = psiphon.path.takeIf { psiphon.exists() },
            psiphonPort = psiphonPort,
            upstreamPort = upstreamPort,
        )
        note("Starting ${profile.remarks}: ${profile.protocol} on 127.0.0.1:$localPort" +
            if (upstreamPort != null) " through previous chain member 127.0.0.1:$upstreamPort" else "")
        val process = launch(args, profile.environment(), profile.remarks)
        val deadline = System.currentTimeMillis() + timeoutMs
        while (System.currentTimeMillis() < deadline) {
            if (!process.isAlive) throw IOException("AETHER stopped while connecting (exit ${process.exitValue()}); see the connection log")
            if (Net.pingThroughSocks(localPort, 4_000)) {
                note("${profile.remarks} carries traffic on 127.0.0.1:$localPort")
                return localPort
            }
            Thread.sleep(700)
        }
        process.destroy()
        throw IOException("AETHER did not carry traffic in ${timeoutMs / 1000} seconds; see the connection log")
    }

    /** Editor scan/test: starts temporarily, proves traffic, then stops. Address blank means scan. */
    fun scan(profile: AetherProfile): Int {
        val port = freeLocalPort()
        try {
            start(profile, port, timeoutMs = SCAN_TIMEOUT_MS)
            return port
        } finally {
            stop()
        }
    }

    fun stop() {
        processes.toList().forEach { runCatching { it.destroy() } }
        processes.clear()
    }

    companion object {
        private const val REGISTER_TIMEOUT_MS = 120_000L
        private const val START_TIMEOUT_MS = 90_000L
        private const val SCAN_TIMEOUT_MS = 90_000L

        fun freeLocalPort(): Int = java.net.ServerSocket(0).use { it.localPort }
    }
}
