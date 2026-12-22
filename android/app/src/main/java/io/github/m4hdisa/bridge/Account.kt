package io.github.m4hdisa.bridge

import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import org.json.JSONObject
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/**
 * Account panel client (build-time VAHID_PANEL_BASE; open-source default https://panel.example.com). Register / login there, and the
 * panel hands back this user's own subscription, the Telegram channel to show and an
 * announcement. No VPN config is hardcoded anywhere: the subscription comes from the panel,
 * per account, after sign-in. Mirrors the desktop app (desktop/src/main/account.ts). The panel server itself is not in this repository.
 */
object PanelAccount {
    val BASE: String get() = BuildConfig.PANEL_BASE
    /** Vahid's channel until the panel says otherwise. The Bridge channel never changes. */
    const val FALLBACK_CHANNEL = "https://t.me/fcsignal_crypto"
    const val BRIDGE_CHANNEL = "https://t.me/Bridge_solution"
    /** The fixed subscription group the account's own subscription lives in. */
    const val SUBSCRIPTION_ID = "account-subscription"
    const val SUBSCRIPTION_NAME = "اشتراک من"

    data class Me(
        val username: String,
        val subscriptionUrl: String?,
        val channelUrl: String,
        val announcementTitle: String,
        val announcementBody: String,
        val announcementUpdated: String,
        val enabled: Boolean,
    )

    data class Session(val token: String, val username: String)

    /** The panel answered with an error status; [status] 401/403 means the session is over. */
    class Answer(message: String, val status: Int) : IOException(message)

    /** Only a plain https link may replace the channel; anything else keeps the fallback. */
    fun validChannelUrl(value: String?): String {
        val text = value?.trim().orEmpty()
        return try {
            val url = URL(text)
            if (url.protocol == "https" && url.userInfo == null && !url.host.isNullOrEmpty()) text else FALLBACK_CHANNEL
        } catch (_: Exception) {
            FALLBACK_CHANNEL
        }
    }

    /** Reads GET /api/me's answer, tolerating missing optional fields. */
    fun parseMe(body: String): Me {
        val m = JSONObject(body)
        val username = m.optString("username").trim()
        if (username.isEmpty()) throw IOException("The account server sent an answer Bridge could not read")
        val sub = if (m.isNull("subscription_url")) "" else m.optString("subscription_url").trim()
        val subscriptionUrl = sub.takeIf {
            try {
                val u = URL(it); (u.protocol == "https" || u.protocol == "http") && !u.host.isNullOrEmpty()
            } catch (_: Exception) {
                false
            }
        }
        val ann = if (m.isNull("announcement")) null else m.optJSONObject("announcement")
        return Me(
            username = username,
            subscriptionUrl = subscriptionUrl,
            channelUrl = validChannelUrl(if (m.isNull("channel_url")) null else m.optString("channel_url")),
            announcementTitle = ann?.optString("title")?.trim().orEmpty(),
            announcementBody = ann?.optString("body")?.trim().orEmpty(),
            announcementUpdated = ann?.optString("updated_at")?.trim().orEmpty(),
            enabled = if (m.has("enabled")) m.optBoolean("enabled", true) else true,
        )
    }

    private fun errorMessage(status: Int, body: String): String {
        val fromPanel = runCatching {
            val o = JSONObject(body)
            listOf("error", "message", "detail").firstNotNullOfOrNull { key ->
                o.optString(key).trim().ifEmpty { null }
            }
        }.getOrNull()
        if (fromPanel != null) return fromPanel
        return when (status) {
            401 -> "Wrong username or password, or the session has expired"
            403 -> "This account is disabled"
            409 -> "That username is already taken"
            429 -> "Too many tries; wait a little and try again"
            in 500..599 -> "The account server has a problem right now; try again later"
            else -> "The account server answered HTTP $status"
        }
    }

    private fun request(path: String, method: String, token: String? = null, json: JSONObject? = null): String {
        val connection = URL(BASE + path).openConnection() as HttpURLConnection
        try {
            connection.requestMethod = method
            connection.connectTimeout = 15_000
            connection.readTimeout = 20_000
            connection.instanceFollowRedirects = true
            connection.setRequestProperty("Accept", "application/json")
            connection.setRequestProperty("User-Agent", Net.USER_AGENT)
            if (token != null) connection.setRequestProperty("Authorization", "Bearer $token")
            if (json != null) {
                connection.doOutput = true
                connection.setRequestProperty("Content-Type", "application/json; charset=utf-8")
                connection.outputStream.use { it.write(json.toString().toByteArray(Charsets.UTF_8)) }
            }
            val code = connection.responseCode
            val stream = if (code >= 400) connection.errorStream else connection.inputStream
            val text = stream?.use { it.readBytes().toString(Charsets.UTF_8) } ?: ""
            if (code !in 200..299) throw Answer(errorMessage(code, text), code)
            return text
        } finally {
            connection.disconnect()
        }
    }

    private fun sessionOf(body: String): Session {
        val o = JSONObject(body)
        val token = o.optString("token")
        val username = o.optString("username").trim()
        if (token.isEmpty() || username.isEmpty()) throw IOException("The account server sent an answer Bridge could not read")
        return Session(token, username)
    }

    fun register(username: String, password: String): Session =
        sessionOf(request("/api/register", "POST", json = JSONObject().put("username", username).put("password", password)))

    fun login(username: String, password: String): Session =
        sessionOf(request("/api/login", "POST", json = JSONObject().put("username", username).put("password", password)))

    fun me(token: String): Me = parseMe(request("/api/me", "GET", token = token))

    fun logout(token: String) {
        request("/api/logout", "POST", token = token, json = JSONObject())
    }

    /** What the user typed, checked before it leaves the phone. The panel has the final word. */
    fun checkCredentials(username: String, password: String, registering: Boolean): Pair<String, String> {
        val u = username.trim()
        require(Regex("^[A-Za-z0-9_.\\-]{3,32}$").matches(u)) { "Username: 3 to 32 characters (English letters, digits, _ . -), no spaces" }
        require(password.isNotEmpty()) { "Enter your password" }
        if (registering) require(password.length >= 8) { "Password: at least 8 characters" }
        require(password.length <= 256) { "Password is too long" }
        return u to password
    }
}

/** The panel token, encrypted with a key that never leaves the Android Keystore. */
object TokenVault {
    private const val ALIAS = "vahid-vpn-panel-token"

    private fun key(): SecretKey {
        val store = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        (store.getEntry(ALIAS, null) as? KeyStore.SecretKeyEntry)?.let { return it.secretKey }
        val generator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore")
        generator.init(
            KeyGenParameterSpec.Builder(ALIAS, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .build(),
        )
        return generator.generateKey()
    }

    fun encrypt(plain: String): String {
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, key())
        val sealed = cipher.doFinal(plain.toByteArray(Charsets.UTF_8))
        return Base64.encodeToString(cipher.iv, Base64.NO_WRAP) + ":" + Base64.encodeToString(sealed, Base64.NO_WRAP)
    }

    fun decrypt(saved: String?): String? {
        if (saved.isNullOrEmpty()) return null
        return runCatching {
            val (iv, sealed) = saved.split(":", limit = 2)
            val cipher = Cipher.getInstance("AES/GCM/NoPadding")
            cipher.init(Cipher.DECRYPT_MODE, key(), GCMParameterSpec(128, Base64.decode(iv, Base64.NO_WRAP)))
            cipher.doFinal(Base64.decode(sealed, Base64.NO_WRAP)).toString(Charsets.UTF_8).ifEmpty { null }
        }.getOrNull()
    }
}
