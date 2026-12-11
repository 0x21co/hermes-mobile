package com.m57.hermescontrol.ui.grok

import com.m57.hermescontrol.data.model.CanonicalSessionInfo
import com.m57.hermescontrol.data.model.LiveSessionSnapshot
import com.m57.hermescontrol.data.model.ProfileInfo
import com.m57.hermescontrol.data.model.ProfileSessionSummary
import com.m57.hermescontrol.data.model.SessionLiveStatus
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Test

class HomeBotWorkStatusTest {
    @Test
    fun marksProfilesWithAnyRunningTurnEvenWhenAnotherProfileIsUnavailable() =
        runTest {
            val working =
                fetchWorkingHomeBots(listOf("alfred", "cody", "licht", "offline")) { profile ->
                    when (profile) {
                        "alfred" -> snapshot("older-chat" to SessionLiveStatus.WORKING)
                        "cody" -> snapshot("waiting-chat" to SessionLiveStatus.WAITING)
                        "licht" -> snapshot("other-chat" to SessionLiveStatus.WORKING)
                        else -> error("Gateway timed out")
                    }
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

    private fun snapshot(vararg statuses: Pair<String, SessionLiveStatus>) =
        LiveSessionSnapshot(statusByStoredId = mapOf(*statuses))
}
