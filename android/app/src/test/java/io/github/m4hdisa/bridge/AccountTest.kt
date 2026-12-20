package io.github.m4hdisa.bridge

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Test

/** The private panel's answers, read into shape (no config is hardcoded). */
class AccountTest {
    @Test
    fun meWithSubscriptionChannelAndAnnouncement() {
        val me = PanelAccount.parseMe(
            """{"username":"vahid","subscription_url":"https://example.com/sub/abc",
               "channel_url":"https://t.me/example","enabled":true,
               "announcement":{"id":1,"title":"سلام","body":"متن","updated_at":"2026-12-20T00:00:00Z"}}""",
        )
        assertEquals("vahid", me.username)
        assertEquals("https://example.com/sub/abc", me.subscriptionUrl)
        assertEquals("https://t.me/example", me.channelUrl)
        assertEquals("سلام", me.announcementTitle)
        assertEquals("متن", me.announcementBody)
    }

    @Test
    fun meWithoutSubscriptionKeepsFallbackChannel() {
        val me = PanelAccount.parseMe("""{"username":"u1","subscription_url":null,"channel_url":"javascript:alert(1)","announcement":null}""")
        assertNull(me.subscriptionUrl)
        assertEquals(PanelAccount.FALLBACK_CHANNEL, me.channelUrl)
        assertEquals("", me.announcementTitle)
    }

    @Test
    fun credentialsAreCheckedBeforeLeavingThePhone() {
        assertEquals("vahid_1" to "secret123", PanelAccount.checkCredentials(" vahid_1 ", "secret123", registering = true))
        assertThrows(IllegalArgumentException::class.java) { PanelAccount.checkCredentials("ab", "secret123", registering = true) }
        assertThrows(IllegalArgumentException::class.java) { PanelAccount.checkCredentials("vahid", "short", registering = true) }
        // Signing in with an admin-made shorter password still works.
        assertEquals("vahid" to "short", PanelAccount.checkCredentials("vahid", "short", registering = false))
    }
}
