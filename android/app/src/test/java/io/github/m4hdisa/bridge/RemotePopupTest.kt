package io.github.m4hdisa.bridge

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** The panel's startup popup: parsing, targeting, frequency and link safety. */
class RemotePopupTest {
    private fun config(announcement: String, channel: String = "https://t.me/fcsignal_crypto") =
        """{"channel_url":"$channel","announcement":$announcement}"""

    private fun ann(extra: String = "") = RemotePopup.parse(
        config("""{"id":"welcome","version":2,"enabled":true,"title":"سلام","body":"متن","frequency":"once"$extra}"""),
    )!!.announcement!!

    @Test
    fun parsesConfigAndAnnouncement() {
        val parsed = RemotePopup.parse(
            config(
                """{"id":"a1","version":"3","enabled":true,"title":"T","body":"B","image_url":"https://example.com/i.png","primary_text":"باز کردن","primary_url":"https://t.me/Bridge_solution","secondary_text":"بعداً","secondary_url":"tg://resolve?domain=Bridge_solution","frequency":"daily","target_platforms":["android"],"min_version":"0.12.0","max_version":"0.13.0","starts_at":"2026-12-01T00:00:00Z","ends_at":"2027-01-01","updated_at":"2026-12-21"}""",
            ),
        )!!
        assertEquals("https://t.me/fcsignal_crypto", parsed.channelUrl)
        val a = parsed.announcement!!
        assertEquals("a1@3", a.seenKey)
        assertEquals("daily", a.frequency)
        assertEquals("https://example.com/i.png", a.imageUrl)
        assertEquals("tg://resolve?domain=Bridge_solution", a.secondaryUrl)
        assertTrue(a.startsAt!! < a.endsAt!!)
    }

    @Test
    fun invalidJsonAndEmptyAnnouncementAreIgnored() {
        assertNull(RemotePopup.parse("not json"))
        assertNull(RemotePopup.parse(config("""{"id":"x","enabled":true,"title":"","body":""}"""))!!.announcement)
        assertNull(RemotePopup.parse("""{"channel_url":"https://t.me/x"}""")!!.announcement)
    }

    @Test
    fun onlyHttpsAndTelegramLinksSurvive() {
        assertEquals("https://t.me/x", RemotePopup.sanitizeUrl(" https://t.me/x "))
        assertEquals("tg://resolve?domain=x", RemotePopup.sanitizeUrl("tg://resolve?domain=x"))
        assertNull(RemotePopup.sanitizeUrl("http://t.me/x"))
        assertNull(RemotePopup.sanitizeUrl("javascript:alert(1)"))
        assertNull(RemotePopup.sanitizeUrl("https://user:pass@example.com/"))
        assertNull(RemotePopup.sanitizeUrl("intent://scan#Intent;scheme=zxing;end"))
        assertNull(RemotePopup.sanitizeUrl(""))
        assertNull(RemotePopup.sanitizeUrl(null))
        // A bad button link drops the button, not the whole popup.
        val a = RemotePopup.parse(
            config("""{"id":"x","enabled":true,"title":"T","primary_text":"Go","primary_url":"http://evil.example","image_url":"http://evil.example/i.png"}"""),
        )!!.announcement!!
        assertNull(a.primaryUrl)
        assertNull(a.imageUrl)
    }

    @Test
    fun targetingByPlatformVersionAndWindow() {
        val now = RemotePopup.parseTime("2026-12-21T12:00:00Z")!!
        assertTrue(RemotePopup.targeted(ann(), "0.12.2", now))
        assertFalse(RemotePopup.targeted(ann().copy(enabled = false), "0.12.2", now))
        assertTrue(RemotePopup.targeted(ann(""","target_platforms":["windows","android"]"""), "0.12.2", now))
        assertFalse(RemotePopup.targeted(ann(""","target_platforms":["windows"]"""), "0.12.2", now))
        assertTrue(RemotePopup.targeted(ann(""","target_platforms":[]"""), "0.12.2", now))
        assertFalse(RemotePopup.targeted(ann(""","min_version":"0.12.3""""), "0.12.2", now))
        assertTrue(RemotePopup.targeted(ann(""","min_version":"0.12.2""""), "0.12.2", now))
        assertFalse(RemotePopup.targeted(ann(""","max_version":"0.12.1""""), "0.12.2", now))
        assertTrue(RemotePopup.targeted(ann(""","max_version":"0.12.2""""), "0.12.2", now))
        assertFalse(RemotePopup.targeted(ann(""","starts_at":"2026-12-22T00:00:00Z""""), "0.12.2", now))
        assertFalse(RemotePopup.targeted(ann(""","ends_at":"2026-12-20T00:00:00Z""""), "0.12.2", now))
    }

    @Test
    fun frequencyAndDismissState() {
        val now = System.currentTimeMillis()
        val today = RemotePopup.dayKey(now)
        val once = ann()
        assertTrue(RemotePopup.shouldShow(once, "", "", now))
        assertFalse(RemotePopup.shouldShow(once, once.seenKey, today, now))
        // A new version of the same announcement shows again.
        assertTrue(RemotePopup.shouldShow(once.copy(version = "3"), once.seenKey, today, now))

        val daily = ann().copy(frequency = "daily")
        assertTrue(RemotePopup.shouldShow(daily, "", "", now))
        assertFalse(RemotePopup.shouldShow(daily, daily.seenKey, today, now))
        assertTrue(RemotePopup.shouldShow(daily, daily.seenKey, "2000-01-01", now))

        val every = ann().copy(frequency = "every_launch")
        assertTrue(RemotePopup.shouldShow(every, every.seenKey, today, now))
    }

    @Test
    fun unknownFrequencyFallsBackToOnce() {
        val a = RemotePopup.parse(
            config("""{"id":"x","enabled":true,"title":"T","frequency":"hourly"}"""),
        )!!.announcement!!
        assertEquals("once", a.frequency)
    }
}
