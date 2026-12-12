package com.m57.hermescontrol.data.ws

import com.m57.hermescontrol.data.model.ActiveSessionItem
import com.m57.hermescontrol.data.model.ActiveSessionsResponse
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class InboxAttentionTest {
    @Test
    fun `waiting chats are scoped by bot and the approval lookup uses the runtime id`() =
        runTest {
            val research = CronInboxProfile("research", "Research")
            val support = CronInboxProfile("support", "Support")
            val offline = CronInboxProfile("offline", "Offline")
            val queried = mutableListOf<Pair<String, String>>()
            val snapshot =
                loadInboxAttention(
                    profiles = listOf(research, offline, support),
                    list = { profile ->
                        when (profile) {
                            research.name -> {
                                ActiveSessionsResponse(
                                    listOf(
                                        ActiveSessionItem("r-live", "same-stored-id", "waiting", 30.0, "Report"),
                                        ActiveSessionItem("r-idle", "not-waiting", "working"),
                                    ),
                                )
                            }

                            support.name -> {
                                ActiveSessionsResponse(
                                    listOf(
                                        ActiveSessionItem("s-live", "same-stored-id", "waiting", 20.0),
                                        ActiveSessionItem("bad-runtime", null, "waiting"),
                                    ),
                                )
                            }

                            else -> {
                                null
                            }
                        }
                    },
                    firstApproval = { profile, runtime ->
                        queried += profile to runtime
                        "approval-1".takeIf { profile == research.name }
                    },
                )

            assertTrue(snapshot.incomplete)
            assertEquals(setOf("research" to "r-live", "support" to "s-live"), queried.toSet())
            assertEquals(
                listOf(
                    InboxAttentionItem(research, "same-stored-id", "Report", 30.0, "approval-1"),
                    InboxAttentionItem(support, "same-stored-id", null, 20.0, null),
                ),
                snapshot.items,
            )
        }

    @Test
    fun `malformed pending rows cannot direct navigation to another approval`() {
        val result =
            Json.parseToJsonElement(
                """
                {"approvals":[false,{"request_id":1},{"request_id":""},{"request_id":"first"},{"request_id":"later"}]}
                """.trimIndent(),
            )
        assertEquals("first", firstApprovalId(result))
        assertNull(firstApprovalId(Json.parseToJsonElement("""{"approvals":{"request_id":"not-in-a-list"}}""")))
    }
}
