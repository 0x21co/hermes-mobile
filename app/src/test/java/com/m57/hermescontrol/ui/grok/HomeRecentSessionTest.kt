package com.m57.hermescontrol.ui.grok

import com.m57.hermescontrol.data.model.CanonicalSessionInfo
import com.m57.hermescontrol.data.model.ProfileInfo
import com.m57.hermescontrol.data.model.ProfileSessionSummary
import com.m57.hermescontrol.ui.common.mostRecentBotSession
import com.m57.hermescontrol.ui.common.resolvedOpenSessionId
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class HomeRecentSessionTest {
    private val pinnedChat =
        CanonicalSessionInfo(id = "pinned", preview = "⚠️ This chat can't use the API key", last_active = 10.0)

    @Test
    fun newerSessionSuppliesBothPreviewAndOpenTarget() {
        val profile =
            ProfileInfo(
                name = "alfred",
                canonical_session = pinnedChat,
                last_session = ProfileSessionSummary(id = "new", preview = "Hallo", last_active = 15.0),
            )

        assertEquals("Hallo", profile.mostRecentBotSession()?.preview)
        assertEquals(15.0, profile.mostRecentBotSession()!!.lastActivity, 0.0)
        assertEquals("new", profile.resolvedOpenSessionId())
    }

    @Test
    fun newerEmptySessionDoesNotReuseOldWarning() {
        val profile =
            ProfileInfo(
                name = "alfred",
                canonical_session = pinnedChat,
                last_session = ProfileSessionSummary(id = "new", started_at = 15.0),
            )

        assertNull(profile.mostRecentBotSession()?.preview)
        assertEquals("new", profile.resolvedOpenSessionId())
    }

    @Test
    fun warningRemainsVisibleWhenPinnedChatIsStillTheNewest() {
        val profile =
            ProfileInfo(
                name = "alfred",
                canonical_session = pinnedChat.copy(resolved_id = "resolved"),
                last_session = ProfileSessionSummary(id = "earlier", last_active = 5.0),
            )

        assertEquals(pinnedChat.preview, profile.mostRecentBotSession()?.preview)
        assertEquals("resolved", profile.resolvedOpenSessionId())
    }
}
