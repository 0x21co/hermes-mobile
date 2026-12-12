package com.m57.hermescontrol.ui.grok

import com.m57.hermescontrol.data.local.DataScope
import com.m57.hermescontrol.data.ws.CronInboxProfile
import com.m57.hermescontrol.data.ws.HomeCronInboxState
import org.junit.Assert.assertEquals
import org.junit.Test

class HomeCronInboxBadgeTest {
    private val owner = DataScope("local", "https://hermes.example", "default")
    private val state =
        HomeCronInboxState(
            owner,
            listOf(
                CronInboxProfile("default", "Default", unreadCount = 5),
                CronInboxProfile("alfred", "Alfred", unreadCount = 2),
                CronInboxProfile("licht", "Licht", unreadCount = 1),
            ),
        )

    @Test
    fun includesUnreadFromEveryOtherProfileWithoutCountingActiveProfileTwice() {
        assertEquals(3, state.otherProfilesUnread(owner, "default"))
        assertEquals(6, state.otherProfilesUnread(owner, "alfred"))
    }

    @Test
    fun doesNotExposeUnreadFromAnotherConnectionOrLogin() {
        assertEquals(0, state.otherProfilesUnread(owner.copy(connectionProfileId = "other"), "default"))
        assertEquals(0, state.otherProfilesUnread(owner.copy(inMemoryAuthGeneration = 3), "default"))
    }
}
