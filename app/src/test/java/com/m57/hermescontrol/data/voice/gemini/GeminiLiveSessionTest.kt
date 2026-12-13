package com.m57.hermescontrol.data.voice.gemini

import com.m57.hermescontrol.data.model.VoiceLiveHistoryTurn
import com.m57.hermescontrol.data.model.VoiceLiveSessionError
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.boolean
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import okhttp3.Authenticator
import okhttp3.CookieJar
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class GeminiLiveSessionTest {
    private class FakeSocket(
        val url: String,
        val listener: LiveSocketListener,
    ) : LiveSocket {
        val sent = mutableListOf<String>()
        var closedWith: Int? = null

        override fun send(text: String): Boolean {
            if (closedWith != null) return false
            sent += text
            return true
        }

        override fun close(
            code: Int,
            reason: String,
        ) {
            closedWith = code
        }

        fun frames(): List<JsonObject> = sent.map { Json.parseToJsonElement(it).jsonObject }
    }

    private class FakeFactory : LiveSocketFactory {
        val sockets = mutableListOf<FakeSocket>()
        val lastSocket: FakeSocket
            get() = sockets.last()
        val lastListener: LiveSocketListener
            get() = sockets.last().listener
        val onlyListener: LiveSocketListener
            get() = sockets.single().listener

        override fun open(
            url: String,
            listener: LiveSocketListener,
        ): LiveSocket = FakeSocket(url, listener).also { sockets += it }
    }

    private class FakeMinter : GeminiSessionMinter {
        val requests = mutableListOf<GeminiMintRequest>()
        val failures = ArrayDeque<Exception>()

        override suspend fun mint(request: GeminiMintRequest): GeminiMinted {
            requests += request
            failures.removeFirstOrNull()?.let { throw it }
            return GeminiMinted(
                token = "token-${requests.size}",
                wsUrl = "wss://gemini.test/ws/Constrained",
                model = "gemini-live-test",
                voice = "Kore",
                resumed = request.resumeHandle != null,
                greeting = null,
            )
        }
    }

    private class Recorder : GeminiLiveListener {
        val phases = mutableListOf<GeminiPhase>()
        var audioChunks = 0
        var interrupts = 0
        val utterances = mutableListOf<String>()
        val delegations = mutableListOf<GeminiDelegation>()
        val log = mutableListOf<String>()
        var closed: Pair<GeminiCloseReason, GeminiCallError?>? = null

        override fun onPhase(phase: GeminiPhase) {
            phases += phase
        }

        override fun onAudio(pcm: ByteArray) {
            audioChunks++
        }

        override fun onInterrupted() {
            interrupts++
        }

        override fun onTranscript(
            speaker: VoiceSpeaker,
            fragment: String,
        ) = Unit

        override fun onUserUtterance(text: String) {
            utterances += text
            log += "utterance:$text"
        }

        override fun onDelegation(delegation: GeminiDelegation) {
            delegations += delegation
            log += "delegation:${delegation.callId}"
        }

        override fun onClosed(
            reason: GeminiCloseReason,
            error: GeminiCallError?,
        ) {
            closed = reason to error
        }
    }

    private val factory = FakeFactory()
    private val minter = FakeMinter()
    private val recorder = Recorder()
    private var playing = false

    private fun TestScope.session(history: List<VoiceLiveHistoryTurn>? = null) =
        GeminiLiveSession(
            scope = backgroundScope,
            minter = minter,
            socketFactory = factory,
            listener = recorder,
            model = "gemini-live-test",
            history = history,
            isPlaying = { playing },
        )

    /** Opens the newest socket and answers its setup. */
    private fun TestScope.handshake() {
        runCurrent()
        val socket = factory.sockets.last()
        socket.listener.onOpen()
        runCurrent()
        socket.listener.onText("""{"setupComplete":{}}""")
        runCurrent()
    }

    private fun TestScope.server(frame: String) {
        factory.lastListener.onText(frame)
        runCurrent()
    }

    private fun TestScope.liveSession(history: List<VoiceLiveHistoryTurn>? = null): GeminiLiveSession {
        val session = session(history)
        session.start()
        handshake()
        assertEquals(GeminiPhase.LIVE, session.phase)
        return session
    }

    @Test
    fun startMintsOpensWithTokenAndSendsSetupFirst() =
        runTest {
            val history = listOf(VoiceLiveHistoryTurn.of("user", "earlier"))
            val session = session(history)
            session.start()
            runCurrent()
            assertEquals(GeminiPhase.CONNECTING, session.phase)
            assertEquals(history, minter.requests.single().history)
            assertNull(minter.requests.single().resumeHandle)
            val socket = factory.sockets.single()
            assertEquals("wss://gemini.test/ws/Constrained?access_token=token-1", socket.url)
            socket.listener.onOpen()
            runCurrent()
            val setup = socket.frames().single()["setup"]!!.jsonObject
            assertEquals("models/gemini-live-test", setup["model"]!!.jsonPrimitive.content)
            socket.listener.onText("""{"setupComplete":{}}""")
            runCurrent()
            assertEquals(GeminiPhase.LIVE, session.phase)
        }

    @Test
    fun setupWithoutAnswerTimesOutAfterFifteenSeconds() =
        runTest {
            val session = session()
            session.start()
            runCurrent()
            factory.onlyListener.onOpen()
            advanceTimeBy(GeminiLiveSession.SETUP_TIMEOUT_MS - 1)
            runCurrent()
            assertNull(recorder.closed)
            advanceTimeBy(2)
            runCurrent()
            assertEquals(GeminiCloseReason.FAILED to GeminiCallError.SetupTimeout, recorder.closed)
            assertEquals(1000, factory.sockets.single().closedWith)
            assertEquals(GeminiPhase.CLOSED, session.phase)
        }

    @Test
    fun noServerKeyEndsTheCallWithoutOpeningASocket() =
        runTest {
            minter.failures += GeminiMintException(VoiceLiveSessionError.NoServerKey)
            session().start()
            runCurrent()
            assertTrue(factory.sockets.isEmpty())
            assertEquals(
                GeminiCloseReason.FAILED to GeminiCallError.Mint(VoiceLiveSessionError.NoServerKey),
                recorder.closed,
            )
        }

    @Test
    fun audioIsDroppedUntilLiveAndWhileMuted() =
        runTest {
            val session = session()
            session.start()
            runCurrent()
            session.sendAudio(byteArrayOf(1, 2))
            handshake()
            val socket = factory.sockets.single()
            assertEquals(listOf("setup"), socket.frames().map { it.keys.single() })
            session.sendAudio(byteArrayOf(1, 2))
            session.setMuted(true)
            session.sendAudio(byteArrayOf(3, 4))
            val sent = socket.frames().drop(1).map { it["realtimeInput"]!!.jsonObject }
            assertEquals(2, sent.size)
            assertNotNull(sent[0]["audio"])
            assertTrue(sent[1]["audioStreamEnd"]!!.jsonPrimitive.boolean)
        }

    @Test
    fun goAwayWhileIdleRotatesOntoFreshTokenWithLatestHandle() =
        runTest {
            val session = liveSession()
            server("""{"sessionResumptionUpdate":{"resumable":true,"newHandle":"handle-1"}}""")
            server("""{"sessionResumptionUpdate":{"resumable":true,"newHandle":"handle-2"}}""")
            val first = factory.sockets.single()
            server("""{"goAway":{"timeLeft":"10s"}}""")
            assertEquals(GeminiPhase.RECONNECTING, session.phase)
            assertEquals("handle-2", minter.requests.last().resumeHandle)
            assertNull("a resume sends no history", minter.requests.last().history)
            assertEquals("each connect spends a new single-use token", 2, factory.sockets.size)
            assertTrue(factory.lastSocket.url.endsWith("access_token=token-2"))
            handshake()
            assertEquals(GeminiPhase.LIVE, session.phase)
            assertEquals(1000, first.closedWith)
            assertTrue("playback flushed on rotation", recorder.interrupts >= 1)
            // Frames of the replaced socket no longer reach the call.
            first.listener.onText("""{"toolCall":{"functionCalls":[{"id":"x","name":"ask_hermes"}]}}""")
            runCurrent()
            assertTrue(recorder.delegations.isEmpty())
        }

    @Test
    fun goAwayDuringModelTurnWaitsForTurnComplete() =
        runTest {
            liveSession()
            server("""{"serverContent":{"modelTurn":{"parts":[]}}}""")
            server("""{"goAway":{}}""")
            assertEquals(1, minter.requests.size)
            server("""{"serverContent":{"turnComplete":true}}""")
            assertEquals(2, minter.requests.size)
        }

    @Test
    fun goAwayFallsBackToRotatingWhenTheTurnNeverEnds() =
        runTest {
            liveSession()
            server("""{"serverContent":{"modelTurn":{"parts":[]}}}""")
            server("""{"goAway":{}}""")
            advanceTimeBy(GeminiLiveSession.GO_AWAY_FALLBACK_MS - 1)
            runCurrent()
            assertEquals(1, minter.requests.size)
            advanceTimeBy(2)
            runCurrent()
            assertEquals(2, minter.requests.size)
        }

    @Test
    fun refusedResumeFallsBackToFreshSessionCarryingTheTranscript() =
        runTest {
            val session = liveSession()
            server("""{"serverContent":{"inputTranscription":{"text":"book a table"}}}""")
            server("""{"serverContent":{"outputTranscription":{"text":"On it."},"turnComplete":true}}""")
            server("""{"sessionResumptionUpdate":{"resumable":true,"newHandle":"stale-handle"}}""")
            server("""{"goAway":{}}""")
            runCurrent()
            assertEquals("stale-handle", minter.requests[1].resumeHandle)
            factory.lastListener.onClosed(1011, "session not found")
            runCurrent()
            advanceTimeBy(GeminiLiveSession.RECONNECT_BACKOFF_MS)
            runCurrent()
            val retry = minter.requests[2]
            assertNull(retry.resumeHandle)
            assertEquals(
                listOf("user" to "book a table", "assistant" to "On it."),
                retry.history!!.map { it.role to it.content.single().text },
            )
            handshake()
            assertEquals(GeminiPhase.LIVE, session.phase)
            assertNull(recorder.closed)
        }

    @Test
    fun reconnectGivesUpAfterFourAttempts() =
        runTest {
            val session = liveSession()
            factory.lastListener.onClosed(1011, "internal")
            runCurrent()
            repeat(GeminiLiveSession.RECONNECT_ATTEMPTS) { attempt ->
                factory.lastListener.onClosed(1011, "still down")
                runCurrent()
                advanceTimeBy(GeminiLiveSession.RECONNECT_BACKOFF_MS * (attempt + 1))
                runCurrent()
            }
            assertEquals(1 + GeminiLiveSession.RECONNECT_ATTEMPTS, minter.requests.size)
            assertEquals(GeminiCloseReason.CONNECTION_LOST to null, recorder.closed)
            assertEquals(GeminiPhase.CLOSED, session.phase)
        }

    @Test
    fun rejectedKeyDuringRotationStopsRetrying() =
        runTest {
            liveSession()
            minter.failures += GeminiMintException(VoiceLiveSessionError.KeyRejected("nope"))
            server("""{"goAway":{}}""")
            advanceTimeBy(10_000)
            runCurrent()
            assertEquals(2, minter.requests.size)
            assertEquals(
                GeminiCloseReason.FAILED to GeminiCallError.Mint(VoiceLiveSessionError.KeyRejected("nope")),
                recorder.closed,
            )
        }

    @Test
    fun quotaCloseIsFinalNotRetried() =
        runTest {
            liveSession()
            factory.lastListener.onClosed(1011, "RESOURCE_EXHAUSTED: quota exceeded")
            runCurrent()
            assertEquals(1, minter.requests.size)
            val error = recorder.closed!!.second as GeminiCallError.Closed
            assertTrue(error.quota)
        }

    @Test
    fun toolCallsAnswerSilentlyAndDelegate() =
        runTest {
            liveSession()
            val socket = factory.sockets.last()
            server(
                """{"toolCall":{"functionCalls":[{"id":"a","name":"ask_hermes","args":{"request":"Check mail"}},""" +
                    """{"id":"s","name":"steer_hermes","args":{"message":"only unread"}},""" +
                    """{"id":"c","name":"cancel_hermes"},{"id":"u","name":"run_shell"}]}}""",
            )
            assertEquals(
                listOf(
                    GeminiDelegation.Ask("a", "Check mail"),
                    GeminiDelegation.Steer("s", "only unread"),
                    GeminiDelegation.Cancel("c"),
                ),
                recorder.delegations,
            )
            val responses =
                socket.frames().drop(1).map {
                    it["toolResponse"]!!
                        .jsonObject["functionResponses"]!!
                        .jsonArray
                        .single()
                        .jsonObject
                }
            assertEquals(listOf("a", "s", "c", "u"), responses.map { it["id"]!!.jsonPrimitive.content })
            val ask = responses[0]["response"]!!.jsonObject
            assertEquals("working", ask["status"]!!.jsonPrimitive.content)
            assertEquals("SILENT", ask["scheduling"]!!.jsonPrimitive.content)
            assertNotNull(responses[3]["response"]!!.jsonObject["error"])
        }

    @Test
    fun cancelledToolCallIsNeitherAnsweredNorDelegated() =
        runTest {
            liveSession()
            server("""{"toolCallCancellation":{"ids":["a"]}}""")
            server("""{"toolCall":{"functionCalls":[{"id":"a","name":"ask_hermes","args":{"request":"x"}}]}}""")
            assertTrue(recorder.delegations.isEmpty())
            assertEquals(1, factory.lastSocket.sent.size) // setup only
        }

    @Test
    fun utteranceEndsWhenTheModelAnswersOrAfterAGap() =
        runTest {
            liveSession()
            server("""{"serverContent":{"inputTranscription":{"text":"hang"}}}""")
            server("""{"serverContent":{"inputTranscription":{"text":" up"}}}""")
            assertTrue(recorder.utterances.isEmpty())
            server("""{"serverContent":{"modelTurn":{"parts":[]}}}""")
            assertEquals(listOf("hang up"), recorder.utterances)
            server("""{"serverContent":{"inputTranscription":{"text":"stop the timer"}}}""")
            advanceTimeBy(GeminiLiveSession.UTTERANCE_GAP_MS + 1)
            runCurrent()
            assertEquals(listOf("hang up", "stop the timer"), recorder.utterances)
        }

    @Test
    fun utteranceIsReportedBeforeTheToolCallThatEndsIt() =
        runTest {
            liveSession()
            server("""{"serverContent":{"inputTranscription":{"text":"hang up"}}}""")
            server("""{"toolCall":{"functionCalls":[{"id":"a","name":"ask_hermes","args":{"request":"hang up"}}]}}""")
            // The stop phrase is judged before the delegation reaches the chat.
            assertEquals(listOf("utterance:hang up", "delegation:a"), recorder.log)
        }

    @Test
    fun resultIsRelayedInChunksAtAQuietMoment() =
        runTest {
            val session = liveSession()
            val socket = factory.sockets.last()
            server("""{"serverContent":{"modelTurn":{"parts":[]}}}""")
            val answer = "The quarterly numbers are in and they look fine. ".repeat(80)
            session.relayResult(answer)
            advanceTimeBy(5_000)
            runCurrent()
            assertEquals("nothing while the model talks", 1, socket.sent.size)
            server("""{"serverContent":{"turnComplete":true}}""")
            playing = true
            advanceTimeBy(1_000)
            runCurrent()
            assertEquals("nothing while its audio still plays", 1, socket.sent.size)
            playing = false
            session.onPlaybackIdle()
            runCurrent()
            val frames = socket.frames().drop(1)
            val context = frames.dropLast(1).map { it["clientContent"]!!.jsonObject }
            assertTrue(context.size > 1)
            context.forEach { content ->
                assertFalse(content["turnComplete"]!!.jsonPrimitive.boolean)
                val text =
                    content["turns"]!!
                        .jsonArray
                        .single()
                        .jsonObject["parts"]!!
                        .jsonArray
                        .single()
                        .jsonObject["text"]!!
                        .jsonPrimitive.content
                assertTrue(text.length <= GEMINI_APPEND_CHAR_LIMIT)
                assertTrue(text.startsWith(GeminiLiveSession.RESULT_PREFIX))
            }
            val input = frames.last()["realtimeInput"]!!.jsonObject
            val instruction = input["text"]!!.jsonPrimitive.content
            assertEquals(GeminiLiveSession.RESULT_INSTRUCTION, instruction)
        }

    @Test
    fun hangUpClosesTheSocketAndNeverReconnects() =
        runTest {
            val session = liveSession()
            session.hangUp()
            runCurrent()
            assertEquals(GeminiCloseReason.HANGUP to null, recorder.closed)
            assertEquals(1000, factory.sockets.single().closedWith)
            factory.onlyListener.onClosed(1000, "closed")
            advanceTimeBy(10_000)
            runCurrent()
            assertEquals(1, minter.requests.size)
            assertEquals(GeminiPhase.CLOSED, session.phase)
        }

    @Test
    fun geminiSocketsUseAClientWithoutGatewayCredentials() {
        val client = OkHttpLiveSocketFactory.defaultClient
        assertTrue(client.interceptors.isEmpty())
        assertTrue(client.networkInterceptors.isEmpty())
        assertSame(CookieJar.NO_COOKIES, client.cookieJar)
        assertSame(Authenticator.NONE, client.authenticator)
        assertFalse(client.followRedirects)
    }

    @Test
    fun socketUrlAddsEncodedTokenAndRejectsNonWebSocketUrls() {
        assertEquals(
            "wss://g.test/ws/Constrained?access_token=auth_tokens%2Fa%20b",
            OkHttpLiveSocketFactory.socketUrl("wss://g.test/ws/Constrained", "auth_tokens/a b"),
        )
        assertEquals(
            "wss://g.test/ws?x=1&access_token=new",
            OkHttpLiveSocketFactory.socketUrl("wss://g.test/ws?access_token=old&x=1", "new"),
        )
        assertNull(OkHttpLiveSocketFactory.socketUrl("https://g.test/ws", "t"))
        assertNull(OkHttpLiveSocketFactory.socketUrl("not a url", "t"))
    }
}
