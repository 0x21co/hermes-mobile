package com.m57.hermescontrol.ui.grok

import com.m57.hermescontrol.data.model.SessionSearchResult
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class HomeChatSearchTest {
    @Test
    fun `limits parallel work and never links results from a different agent`() =
        runTest {
            var active = 0
            var peak = 0
            val profiles = linkedSetOf("alpha", "beta", "gamma", "delta", "epsilon")
            val replies =
                searchHomeChats(profiles) { profile ->
                    active++
                    peak = maxOf(peak, active)
                    delay(if (profile == "alpha") 200 else 100)
                    active--
                    when (profile) {
                        "gamma" -> listOf(SessionSearchResult("belongs-to-beta", profile = "beta"))
                        "delta" -> null
                        else -> List(12) { SessionSearchResult("chat-${it / 2}", profile = profile) }
                    }
                }.toList()

            assertEquals(3, peak)
            assertEquals("beta", replies.first().profile)
            val byProfile = replies.associateBy { it.profile }
            assertEquals(profiles, byProfile.keys)
            assertEquals(
                listOf("chat-0", "chat-1", "chat-2", "chat-3", "chat-4"),
                byProfile.getValue("alpha").matches?.map {
                    it.session_id
                },
            )
            assertNull(byProfile.getValue("gamma").matches)
            assertNull(byProfile.getValue("delta").matches)
        }

    @Test
    fun `cancelling the previous query stops active calls and skips queued agents`() =
        runTest {
            val started = mutableSetOf<String>()
            val cancelled = mutableSetOf<String>()
            val search =
                launch {
                    searchHomeChats(linkedSetOf("alpha", "beta", "gamma", "delta")) { profile ->
                        started += profile
                        try {
                            awaitCancellation()
                        } finally {
                            cancelled += profile
                        }
                    }.collect {}
                }

            runCurrent()
            assertEquals(setOf("alpha", "beta", "gamma"), started)
            search.cancelAndJoin()
            assertEquals(started, cancelled)
        }
}
