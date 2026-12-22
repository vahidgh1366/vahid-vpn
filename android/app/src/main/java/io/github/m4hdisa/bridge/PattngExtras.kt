package io.github.m4hdisa.bridge

import android.content.Context
import android.util.Base64
import java.io.File
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL

/** WebDAV backup/restore, as in v2rayNG/PattNG. The file is the same local backup JSON. */
object WebDav {
    private fun connection(url: String, user: String, password: String, method: String): HttpURLConnection {
        val conn = URL(url).openConnection() as HttpURLConnection
        conn.requestMethod = method
        conn.connectTimeout = 20_000
        conn.readTimeout = 60_000
        conn.instanceFollowRedirects = true
        if (user.isNotEmpty() || password.isNotEmpty()) {
            val token = Base64.encodeToString("$user:$password".toByteArray(Charsets.UTF_8), Base64.NO_WRAP)
            conn.setRequestProperty("Authorization", "Basic $token")
        }
        return conn
    }

    fun put(url: String, user: String, password: String, text: String): String {
        val conn = connection(url, user, password, "PUT")
        conn.doOutput = true
        conn.setRequestProperty("Content-Type", "application/json; charset=utf-8")
        conn.outputStream.use { it.write(text.toByteArray(Charsets.UTF_8)) }
        val code = conn.responseCode
        if (code !in 200..299) throw IOException("WebDAV upload failed: HTTP $code")
        return text
    }

    fun get(url: String, user: String, password: String): String {
        val conn = connection(url, user, password, "GET")
        val code = conn.responseCode
        if (code !in 200..299) throw IOException("WebDAV download failed: HTTP $code")
        return conn.inputStream.use { it.readBytes().take(8 * 1024 * 1024).toByteArray().toString(Charsets.UTF_8) }
    }
}

/** GeoIP/GeoSite rule-set assets and user-imported .srs files for sing-box routing. */
object GeoAssets {
    private val URLS = mapOf(
        "geoip-ir.srs" to listOf(
            "https://raw.githubusercontent.com/Chocolate4U/Iran-sing-box-rules/rule-set/geoip-ir.srs",
            "https://cdn.jsdelivr.net/gh/chocolate4u/Iran-sing-box-rules@rule-set/geoip-ir.srs",
        ),
        "geosite-ir.srs" to listOf(
            "https://raw.githubusercontent.com/Chocolate4U/Iran-sing-box-rules/rule-set/geosite-ir.srs",
            "https://cdn.jsdelivr.net/gh/chocolate4u/Iran-sing-box-rules@rule-set/geosite-ir.srs",
        ),
    )

    fun update(context: Context) {
        val dir = File(context.filesDir, "rules").apply { mkdirs() }
        File(dir, "custom").mkdirs()
        for ((name, urls) in URLS) {
            var last: Exception? = null
            var done = false
            for (url in urls) {
                try {
                    val bytes = download(url)
                    if (bytes.size < 100) throw IOException("$name download was too small")
                    val tmp = File(dir, "$name.part")
                    tmp.writeBytes(bytes)
                    if (!tmp.renameTo(File(dir, name))) {
                        File(dir, name).writeBytes(bytes)
                        tmp.delete()
                    }
                    done = true
                    break
                } catch (e: Exception) {
                    last = e
                }
            }
            if (!done) throw IOException("Could not update $name: ${last?.message}")
        }
        File(dir, "geo-updated").writeText(System.currentTimeMillis().toString())
    }

    fun importRuleSet(context: Context, name: String, bytes: ByteArray): String {
        val safe = name.substringAfterLast('/').replace(Regex("[^A-Za-z0-9._-]"), "_")
        require(safe.endsWith(".srs", ignoreCase = true)) { "Rule-set file must end with .srs" }
        require(bytes.size in 100..32 * 1024 * 1024) { "Rule-set file size is not valid" }
        val dir = File(context.filesDir, "rules/custom").apply { mkdirs() }
        File(dir, safe).writeBytes(bytes)
        return safe
    }

    private fun download(url: String): ByteArray {
        val conn = URL(url).openConnection() as HttpURLConnection
        conn.connectTimeout = 20_000
        conn.readTimeout = 60_000
        conn.instanceFollowRedirects = true
        conn.setRequestProperty("User-Agent", "VahidVPNBridge")
        val code = conn.responseCode
        if (code !in 200..299) throw IOException("HTTP $code")
        return conn.inputStream.use { it.readBytes() }
    }
}
