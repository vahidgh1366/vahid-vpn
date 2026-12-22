package io.github.m4hdisa.bridge

import org.json.JSONObject
import java.net.URL
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale
import java.util.TimeZone

/** One remote startup announcement from the panel's public config. */
data class Announcement(
    val id: String,
    val version: String,
    val enabled: Boolean,
    val title: String,
    val body: String,
    val imageUrl: String?,
    val primaryText: String,
    val primaryUrl: String?,
    val secondaryText: String,
    val secondaryUrl: String?,
    val frequency: String,
    val targetPlatforms: List<String>,
    val minVersion: String,
    val maxVersion: String,
    val startsAt: Long?,
    val endsAt: Long?,
) {
    /** Dismiss state is kept per announcement and version, so a re-publish can show again. */
    val seenKey: String get() = "$id@$version"
}

data class RemoteConfig(val channelUrl: String?, val announcement: Announcement?)

/**
 * The panel's public startup config: parsing, targeting and show/dismiss rules, without
 * Android, so unit tests can check them. Anything malformed is ignored, never trusted.
 */
object RemotePopup {
    /** Only https links and Telegram's own scheme may be opened from a popup. */
    fun sanitizeUrl(value: String?): String? {
        val text = value?.trim().orEmpty()
        if (text.isEmpty() || text.any { it.isWhitespace() }) return null
        // java.net.URL doesn't know Telegram's scheme; check its shape by hand.
        if (text.lowercase().startsWith("tg://")) {
            val rest = text.substring(5)
            return text.takeIf { rest.isNotEmpty() && !rest.startsWith("/") && rest.none { it == '@' } }
        }
        return try {
            val url = URL(text)
            when (url.protocol.lowercase()) {
                "https" -> text.takeIf { url.userInfo == null && !url.host.isNullOrEmpty() }
                else -> null
            }
        } catch (_: Exception) {
            null
        }
    }

    fun parse(json: String): RemoteConfig? = runCatching {
        val root = JSONObject(json)
        val ann = if (root.isNull("announcement")) null else root.optJSONObject("announcement")
        RemoteConfig(
            channelUrl = sanitizeUrl(root.optString("channel_url").takeIf { !root.isNull("channel_url") }),
            announcement = ann?.let { parseAnnouncement(it) },
        )
    }.getOrNull()

    private fun parseAnnouncement(o: JSONObject): Announcement? {
        fun text(key: String) = if (o.isNull(key)) "" else o.optString(key).trim()
        val title = text("title")
        val body = text("body")
        if (title.isEmpty() && body.isEmpty()) return null
        val platforms = o.optJSONArray("target_platforms")?.let { array ->
            (0 until array.length()).map { array.optString(it).trim().lowercase() }.filter { it.isNotEmpty() }
        }.orEmpty()
        return Announcement(
            id = text("id").ifEmpty { "announcement" },
            version = text("version").ifEmpty { text("updated_at").ifEmpty { "1" } },
            enabled = if (o.has("enabled")) o.optBoolean("enabled", false) else true,
            title = title,
            body = body,
            imageUrl = sanitizeUrl(text("image_url"))?.takeIf { it.startsWith("https://") },
            primaryText = text("primary_text"),
            primaryUrl = sanitizeUrl(text("primary_url")),
            secondaryText = text("secondary_text"),
            secondaryUrl = sanitizeUrl(text("secondary_url")),
            frequency = text("frequency").lowercase().takeIf { it in setOf("once", "every_launch", "daily") } ?: "once",
            targetPlatforms = platforms,
            minVersion = text("min_version").removePrefix("v"),
            maxVersion = text("max_version").removePrefix("v"),
            startsAt = parseTime(text("starts_at")),
            endsAt = parseTime(text("ends_at")),
        )
    }

    /** ISO-8601 instants and plain dates; anything else means "no bound". */
    fun parseTime(value: String): Long? {
        val text = value.trim()
        if (text.isEmpty()) return null
        text.toLongOrNull()?.let { return if (it > 10_000_000_000L) it else it * 1000 }
        val patterns = listOf(
            "yyyy-MM-dd'T'HH:mm:ss.SSSXXX", "yyyy-MM-dd'T'HH:mm:ssXXX",
            "yyyy-MM-dd'T'HH:mm:ss.SSS'Z'", "yyyy-MM-dd'T'HH:mm:ss'Z'",
            "yyyy-MM-dd HH:mm:ss", "yyyy-MM-dd",
        )
        for (pattern in patterns) {
            val format = SimpleDateFormat(pattern, Locale.US)
            if (pattern.endsWith("'Z'")) format.timeZone = TimeZone.getTimeZone("UTC")
            runCatching { format.parse(text)?.time }.getOrNull()?.let { return it }
        }
        return null
    }

    /** Whether this announcement is meant for this app version, platform and moment. */
    fun targeted(ann: Announcement, currentVersion: String, now: Long, platform: String = "android"): Boolean {
        if (!ann.enabled) return false
        if (ann.targetPlatforms.isNotEmpty() && platform !in ann.targetPlatforms && "all" !in ann.targetPlatforms) return false
        if (ann.minVersion.isNotEmpty() && Updates.isNewer(ann.minVersion, currentVersion)) return false
        if (ann.maxVersion.isNotEmpty() && Updates.isNewer(currentVersion, ann.maxVersion)) return false
        if (ann.startsAt != null && now < ann.startsAt) return false
        if (ann.endsAt != null && now > ann.endsAt) return false
        return true
    }

    /** Local calendar day, for the daily frequency. */
    fun dayKey(now: Long): String {
        val cal = Calendar.getInstance().apply { timeInMillis = now }
        return "%04d-%02d-%02d".format(cal.get(Calendar.YEAR), cal.get(Calendar.MONTH) + 1, cal.get(Calendar.DAY_OF_MONTH))
    }

    /**
     * Whether to show now, given what was dismissed before: once per id+version, daily once
     * per local day (per id+version), or every launch.
     */
    fun shouldShow(ann: Announcement, seenKey: String, lastShownDay: String, now: Long): Boolean = when (ann.frequency) {
        "every_launch" -> true
        "daily" -> seenKey != ann.seenKey || lastShownDay != dayKey(now)
        else -> seenKey != ann.seenKey
    }
}
