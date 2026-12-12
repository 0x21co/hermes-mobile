package com.m57.hermescontrol.ui.grok

import com.m57.hermescontrol.data.model.CanonicalSessionInfo
import com.m57.hermescontrol.data.model.LiveSessionSnapshot
import com.m57.hermescontrol.data.model.ProfileInfo
import com.m57.hermescontrol.data.model.ProfileSessionSummary
import com.m57.hermescontrol.data.model.SessionInfo
import com.m57.hermescontrol.data.model.SessionLiveStatus
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class HomeBotWorkStatusTest {
    @Test
    fun marksMultipleWorkingProfilesIndependently() =
        runTest {
            val working =
                fetchWorkingHomeBots(listOf("alfred", "cody", "licht", "offline")) { profile ->
                    profile == "alfred" || profile == "licht"
                }

            assertEquals(setOf("alfred", "licht"), working)
        }

    @Test
    fun processWideSnapshotMarksOnlyBotsWithMatchingStoredSessionIds() {
        val profiles =
            listOf(
                ProfileInfo("alfred", canonical_session = CanonicalSessionInfo("root", resolved_id = "tip")),
                ProfileInfo("cody", last_session = ProfileSessionSummary("waiting-chat")),
                ProfileInfo("licht", last_session = ProfileSessionSummary("idle-chat")),
            )
        val snapshot =
            snapshot(
                "tip" to SessionLiveStatus.WORKING,
                "waiting-chat" to SessionLiveStatus.WAITING,
                "unknown-chat" to SessionLiveStatus.WORKING,
            )

        assertEquals(setOf("alfred"), workingHomeBotsFromUnscopedSnapshot(profiles, snapshot))
        assertEquals(emptySet<String>(), workingHomeBotsFromUnscopedSnapshot(profiles, LiveSessionSnapshot()))
    }

    @Test
    fun freshSharedActivitySurfacesWhenMissingFromTheLocalSocket() {
        val session = SessionInfo("other-surface", last_activity_at = 990.0, last_activity_description = "Working")
        val unrelatedSnapshot = snapshot("foreground" to SessionLiveStatus.WAITING)
        assertTrue(hasSharedBotWork(listOf(session), unrelatedSnapshot, nowSeconds = 1_000.0))
        assertFalse(hasSharedBotWork(listOf(session), unrelatedSnapshot, nowSeconds = 1_180.0))
        assertFalse(
            hasSharedBotWork(listOf(session.copy(last_activity_description = null)), null, nowSeconds = 1_000.0),
        )
        assertFalse(
            hasSharedBotWork(
                listOf(session),
                snapshot("other-surface" to SessionLiveStatus.WAITING),
                nowSeconds = 1_000.0,
            ),
        )
    }

    private fun snapshot(vararg statuses: Pair<String, SessionLiveStatus>) =
        LiveSessionSnapshot(statusByStoredId = mapOf(*statuses))
}
