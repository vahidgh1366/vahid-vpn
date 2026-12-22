package io.github.m4hdisa.bridge

import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Which release counts as an update, and what is shown about it. */
class UpdatesTest {
    private val arm = listOf("arm64-v8a", "armeabi-v7a")

    private fun asset(name: String, digest: String? = "sha256:ABC123") = JSONObject()
        .put("name", name)
        .put("size", 60_000_000L)
        .put("browser_download_url", "https://github.com/m4hdisa/Bridge-Android/releases/download/x/$name")
        .also { if (digest != null) it.put("digest", digest) }

    private fun release(tag: String, vararg assets: JSONObject, draft: Boolean = false, pre: Boolean = false) = JSONObject()
        .put("tag_name", tag)
        .put("draft", draft)
        .put("prerelease", pre)
        .put("body", "text")
        .put("assets", JSONArray(assets.toList()))
        .toString()

    @Test
    fun versionsCompareByNumberNotText() {
        assertTrue(Updates.isNewer("0.4.10", "0.4.9"))
        assertTrue(Updates.isNewer("0.5", "0.4.9"))
        assertTrue(Updates.isNewer("1.0.0", "0.9.9"))
        assertFalse(Updates.isNewer("0.4.4", "0.4.4"))
        assertFalse(Updates.isNewer("0.4", "0.4.0"))
        assertFalse(Updates.isNewer("0.4.3", "0.4.4"))
    }

    @Test
    fun theApkForThisPhonesProcessorIsChosen() {
        val json = release("v0.4.5", asset("VahidVPN-0.4.5-armeabi-v7a.apk"), asset("VahidVPN-0.4.5-arm64-v8a.apk"), asset("VahidVPN-0.4.5-x86_64.apk"))
        val info = Updates.parse(json, arm, "0.4.4")!!
        assertEquals("0.4.5", info.version)
        assertTrue(info.url.endsWith("/VahidVPN-0.4.5-arm64-v8a.apk"))
        assertEquals("abc123", info.sha256)
        assertEquals(60_000_000L, info.size)
        // A 32-bit phone gets its own file.
        assertTrue(Updates.parse(json, listOf("armeabi-v7a"), "0.4.4")!!.url.endsWith("/VahidVPN-0.4.5-armeabi-v7a.apk"))
    }

    @Test
    fun theUniversalFileIsAnUpdateForEveryPhone() {
        val json = release("v0.4.5", asset("VahidVPN-0.4.5-universal.apk"))
        assertTrue(Updates.parse(json, arm, "0.4.4")!!.url.endsWith("/VahidVPN-0.4.5-universal.apk"))
        assertTrue(Updates.parse(json, listOf("armeabi-v7a"), "0.4.4")!!.url.endsWith("/VahidVPN-0.4.5-universal.apk"))
    }

    @Test
    fun onlyAFinishedNewerReleaseWithAMatchingFileIsAnUpdate() {
        val apk = asset("VahidVPN-0.4.5-arm64-v8a.apk")
        assertNull(Updates.parse(release("v0.4.4", asset("VahidVPN-0.4.4-arm64-v8a.apk")), arm, "0.4.4"))
        assertNull(Updates.parse(release("v0.4.5", apk, draft = true), arm, "0.4.4"))
        assertNull(Updates.parse(release("v0.4.5", apk, pre = true), arm, "0.4.4"))
        assertNull(Updates.parse(release("v0.4.5", asset("VahidVPN-0.4.5-x86_64.apk")), arm, "0.4.4"))
        // Tags that aren't a version, such as android-v0.4.5, never count.
        assertNull(Updates.parse(release("android-v0.4.5", apk), arm, "0.4.4"))
    }

    @Test
    fun aReleaseWithoutAChecksumStillParses() {
        assertNull(Updates.parse(release("v0.4.5", asset("VahidVPN-0.4.5-arm64-v8a.apk", null)), arm, "0.4.4")!!.sha256)
    }

    @Test
    fun theNotesAreInTheAppsLanguage() {
        val body = """
            **English** · [فارسی](#فارسی)

            ## Bridge for Android 0.4.5

            **Which file?** `VahidVPN-0.4.5-arm64-v8a.apk` for almost every phone.

            - **Dashboard:** a new look.
            - Faster `WARP`.

            ---

            <div dir="rtl">

            ## فارسی

            - **داشبورد:** ظاهر تازه.

            </div>
        """.trimIndent()
        assertEquals(listOf("Dashboard: a new look.", "Faster WARP."), Updates.notes(body, persian = false))
        assertEquals(listOf("داشبورد: ظاهر تازه."), Updates.notes(body, persian = true))
    }

    @Test
    fun privateReleaseNamesAndSumsAreChosenByAbi() {
        val sums = JSONObject().put("name", "SHA256SUMS-android.txt").put("size", 300L)
            .put("browser_download_url", "https://github.com/vahidgh1366/vahid-vpn/releases/download/v0.12.2/SHA256SUMS-android.txt")
        val json = release(
            "v0.12.2",
            asset("Vahid-VPN-Bridge-Private-0.12.2-universal.apk", null),
            asset("Vahid-VPN-Bridge-Private-0.12.2-armeabi-v7a.apk", null),
            asset("Vahid-VPN-Bridge-Private-0.12.2-arm64-v8a.apk", null),
            sums,
        )
        val info = Updates.parse(json, arm, "0.12.1")!!
        assertEquals("Vahid-VPN-Bridge-Private-0.12.2-arm64-v8a.apk", info.assetName)
        assertTrue(info.sumsUrl!!.endsWith("/SHA256SUMS-android.txt"))
        // 32-bit phone gets v7; an unknown processor falls back to universal.
        assertEquals("Vahid-VPN-Bridge-Private-0.12.2-armeabi-v7a.apk",
            Updates.parse(json, listOf("armeabi-v7a"), "0.12.1")!!.assetName)
        assertEquals("Vahid-VPN-Bridge-Private-0.12.2-universal.apk",
            Updates.parse(json, listOf("riscv64"), "0.12.1")!!.assetName)
        // Same version is not an update, whatever the assets.
        assertNull(Updates.parse(json, arm, "0.12.2"))
    }

    @Test
    fun sumsFileGivesTheChosenAssetsChecksum() {
        val a = "a".repeat(64); val b = "B".repeat(64)
        val text = "$a  Vahid-VPN-Bridge-Private-0.12.2-arm64-v8a.apk\n$b *Vahid-VPN-Bridge-Private-0.12.2-universal.apk\n"
        assertEquals(a, Updates.shaFromSums(text, "Vahid-VPN-Bridge-Private-0.12.2-arm64-v8a.apk"))
        assertEquals(b.lowercase(), Updates.shaFromSums(text, "Vahid-VPN-Bridge-Private-0.12.2-universal.apk"))
        assertNull(Updates.shaFromSums(text, "missing.apk"))
        assertNull(Updates.shaFromSums(text, ""))
    }

    @Test
    fun laterSnoozesOnlyThatVersionForThreeDays() {
        val now = 1_000_000_000_000L
        assertTrue(Updates.snoozed("0.12.2", now - 60_000, "0.12.2", now))
        assertFalse(Updates.snoozed("0.12.2", now - Updates.SNOOZE_MS - 1, "0.12.2", now))
        assertFalse(Updates.snoozed("0.12.1", now - 60_000, "0.12.2", now))
        assertFalse(Updates.snoozed(null, 0, "0.12.2", now))
    }

    @Test
    fun versionTagsWithSuffixesStillCompare() {
        assertTrue(Updates.isNewer("0.12.2", "0.12.1"))
        assertFalse(Updates.isNewer("0.12.2", "0.12.2"))
        assertFalse(Updates.isNewer("0.12.2", "0.12.3-test")) // never offer a downgrade to a test build
        assertFalse(Updates.isNewer("0.12.3-test", "0.12.3-test"))
        assertTrue(Updates.isNewer("0.12.3", "0.12.3-test"))  // final beats its test build
        assertFalse(Updates.isNewer("0.12.3-test", "0.12.3"))
        assertTrue(Updates.isNewer("0.12.4-test", "0.12.3-test"))
        val json = release("v0.12.3-android", asset("Vahid-VPN-Bridge-Private-0.12.3-arm64-v8a.apk", null))
        assertEquals("0.12.3", Updates.parse(json, arm, "0.12.2")!!.version)
    }
}
