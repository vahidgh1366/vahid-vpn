package io.github.m4hdisa.bridge

import org.json.JSONObject
import java.io.File
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL

/**
 * Crash/bug reports. Nothing is ever sent by itself: a crash only leaves a
 * sanitized note on the phone, and the user reviews the exact text and taps
 * Send. The payload is the panel's POST /api/reports JSON.
 */
object LogSanitizer {
    private const val MAX_CHARS = 24 * 1024 // panel log_excerpt limit is 30000 chars; body cap 64KB
    private const val MAX_LINES = 800

    private val replacements: List<Pair<Regex, String>> = listOf(
        // Share links carry credentials in full.
        Regex("""(?i)\b(vless|vmess|trojan|ss|hysteria2|hy2|tuic|socks4|socks5|https?|wireguard|masque|aether|custom)://\S+""") to "[link]",
        // URLs with a query (subscription links, tokens).
        Regex("""(?i)https?://[^\s"']+\?[^\s"']*""") to "[url]",
        Regex("""(?i)\b(bearer|token|password|passwd|secret|private[_-]?key|presharedkey|publickey|authorization|api[_-]?key|uuid|psk)\b\s*[:=]\s*\S+""") to "$1=[redacted]",
        Regex("""(?i)\b(bearer)\s+[A-Za-z0-9._\-+/=]+""") to "$1 [redacted]",
        // UUIDs, emails, IPs (exit and server addresses are the user's business).
        Regex("""(?i)\b[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}\b""") to "[uuid]",
        Regex("""(?i)\b[A-Za-z0-9._%+\-]+@[A-Za-z0-9.\-]+\.[A-Za-z]{2,}\b""") to "[email]",
        Regex("""\b(?:\d{1,3}\.){3}\d{1,3}(?::\d{1,5})?\b""") to "[ip]",
        Regex("""(?i)\b(?:[0-9a-f]{0,4}:){2,7}[0-9a-f]{0,4}\b""") to "[ipv6]",
        // Long base64/base64url blobs: keys, tokens, encoded configs.
        Regex("""\b[A-Za-z0-9+/]{40,}={0,2}\b""") to "[redacted]",
        Regex("""\b[A-Za-z0-9_\-]{48,}\b""") to "[redacted]",
        // Home paths with the package/user in them.
        Regex("""/(?:data|storage|home)/\S+""") to "[path]",
    )

    /** The tail of [text] with anything credential-shaped removed. */
    fun sanitize(text: String): String {
        var out = text.lines().takeLast(MAX_LINES).joinToString("\n")
        for ((regex, replacement) in replacements) out = regex.replace(out, replacement)
        if (out.length > MAX_CHARS) out = out.takeLast(MAX_CHARS).substringAfter('\n')
        return out.trim()
    }
}

/** One report, exactly as the panel receives it. */
data class BugReport(
    val description: String,
    val appVersion: String,
    val platform: String = "android",
    val device: String,
    val osVersion: String,
    val log: String,
    val crash: Boolean,
) {
    fun toJson(): JSONObject = JSONObject()
        .put("description", description)
        .put("app_version", appVersion)
        .put("platform", platform)
        .put("device", device)
        .put("os_version", osVersion)
        .put("log_excerpt", log)
        .put("log", log)
        .put("crash", crash)

    companion object {
        /** Builds a report, sanitizing the log here so no caller can forget. */
        fun of(
            description: String,
            appVersion: String,
            device: String,
            osVersion: String,
            rawLog: String,
            crash: Boolean,
        ) = BugReport(
            description = description.trim().take(4_000),
            appVersion = appVersion,
            device = device,
            osVersion = osVersion,
            log = LogSanitizer.sanitize(rawLog),
            crash = crash,
        )
    }
}

/** Sends one report the user explicitly approved. [token] is the panel session, when signed in. */
object ReportSender {
    const val PATH = "/api/reports"

    fun send(report: BugReport, token: String?) {
        val connection = URL(PanelAccount.BASE + PATH).openConnection() as HttpURLConnection
        try {
            connection.requestMethod = "POST"
            connection.connectTimeout = 15_000
            connection.readTimeout = 20_000
            connection.doOutput = true
            connection.setRequestProperty("Content-Type", "application/json; charset=utf-8")
            connection.setRequestProperty("Accept", "application/json")
            connection.setRequestProperty("User-Agent", Net.USER_AGENT)
            if (!token.isNullOrEmpty()) connection.setRequestProperty("Authorization", "Bearer $token")
            connection.outputStream.use { it.write(report.toJson().toString().toByteArray(Charsets.UTF_8)) }
            val code = connection.responseCode
            if (code !in 200..299) {
                val body = runCatching { connection.errorStream?.readBytes()?.toString(Charsets.UTF_8) }.getOrNull().orEmpty()
                val message = runCatching {
                    val o = JSONObject(body)
                    listOf("error", "message", "detail").firstNotNullOfOrNull { o.optString(it).trim().ifEmpty { null } }
                }.getOrNull()
                throw IOException(message ?: "HTTP $code")
            }
        } finally {
            connection.disconnect()
        }
    }
}

/**
 * The crash note left on the phone. Written by the uncaught-exception handler,
 * read on next launch, and only ever sent when the user taps Send in the prompt.
 */
object CrashNote {
    const val FILE = "crash-note.txt"

    fun write(dir: File, throwable: Throwable) {
        val text = buildString {
            append(throwable.javaClass.name)
            throwable.message?.let { append(": ").append(it) }
            append('\n')
            append(throwable.stackTraceToString())
        }
        runCatching { File(dir, FILE).writeText(LogSanitizer.sanitize(text)) }
    }

    fun read(dir: File): String? =
        runCatching { File(dir, FILE).takeIf { it.exists() && it.length() > 0 }?.readText() }.getOrNull()

    fun clear(dir: File) {
        runCatching { File(dir, FILE).delete() }
    }

    /** Installs the handler once, chaining to whatever was there before. */
    fun install(dir: File) {
        val previous = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { thread, throwable ->
            write(dir, throwable)
            if (previous != null) previous.uncaughtException(thread, throwable)
            else {
                android.os.Process.killProcess(android.os.Process.myPid())
                kotlin.system.exitProcess(10)
            }
        }
    }
}
