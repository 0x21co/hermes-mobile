package com.m57.hermescontrol.data.remote

import com.m57.hermescontrol.data.model.VoiceLiveHistoryTurn
import com.m57.hermescontrol.data.model.VoiceLiveSessionError
import com.m57.hermescontrol.data.voice.gemini.GeminiMintException
import com.m57.hermescontrol.data.voice.gemini.GeminiMintRequest
import com.m57.hermescontrol.data.voice.gemini.RestGeminiSessionMinter
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Before
import org.junit.Test
import retrofit2.Retrofit
import retrofit2.converter.kotlinx.serialization.asConverterFactory

/** The voice-live REST routes through the real Retrofit/Json stack and the session minter's error mapping. */
class VoiceLiveApiMockWebServerTest {
    private lateinit var server: MockWebServer
    private lateinit var api: HermesApiService

    @Before
    fun setUp() {
        server = MockWebServer()
        server.start()
        api =
            Retrofit
                .Builder()
                .baseUrl(server.url("/"))
                .addConverterFactory(OkHttpProvider.json.asConverterFactory("application/json".toMediaType()))
                .build()
                .create(HermesApiService::class.java)
    }

    @After
    fun tearDown() {
        server.shutdown()
    }

    private fun enqueue(
        code: Int,
        body: String,
    ) = server.enqueue(MockResponse().setResponseCode(code).setBody(body))

    private val minter get() = RestGeminiSessionMinter { api }

    private fun mintError(): VoiceLiveSessionError =
        runBlocking {
            try {
                minter.mint(GeminiMintRequest(null, null, null, null))
                fail("expected the mint to be refused")
                error("unreachable")
            } catch (e: GeminiMintException) {
                e.error
            }
        }

    @Test
    fun statusReadsGeminiEngineRowWithoutSecrets() =
        runBlocking {
            enqueue(
                200,
                """
                {"ok":true,"selected":"auto","mode":"gpt-live","available":true,"greeting":true,
                 "engines":{"gemini-live":{"available":false,"reason":"no Gemini API key","source":null,
                 "auth":"api_key","credentials":{"subscription":false,"api_key":false},
                 "model":"gemini-3.8-live","voice":"Kore"}}}
                """.trimIndent(),
            )
            val status = api.getVoiceLiveStatus().body()!!
            assertEquals("/api/audio/voice-live/status", server.takeRequest().path)
            assertEquals("gpt-live", status.mode)
            assertFalse(status.gemini!!.available)
            assertEquals("gemini-3.8-live", status.gemini!!.model)
        }

    @Test
    fun modelsListKeepsDefaultAndConversationalFlag() =
        runBlocking {
            enqueue(
                200,
                """
                {"ok":true,"available":true,"default":"gemini-3.8-live","models":[
                 {"id":"gemini-3.8-live","label":"Gemini Live","description":"","conversational":true},
                 {"id":"gemini-live-transcribe","label":"T","description":"","conversational":false}]}
                """.trimIndent(),
            )
            val models = api.getGeminiLiveModels().body()!!
            assertEquals("/api/audio/voice-live/gemini/models", server.takeRequest().path)
            assertEquals("gemini-3.8-live", models.default)
            assertEquals(listOf(true, false), models.models.map { it.conversational })
        }

    @Test
    fun sessionRequestNamesGeminiEngineAndCarriesResumeHandle() =
        runBlocking {
            enqueue(
                200,
                """
                {"ok":true,"token":"auth_tokens/abc","ws_url":"wss://example.test/ws","model":"gemini-3.8-live",
                 "voice":"Kore","expires_at":"2026-12-13T10:00:00Z","resumed":true,"greeting":"Hi",
                 "engine":"gemini-live"}
                """.trimIndent(),
            )
            val minted = minter.mint(GeminiMintRequest("gemini-3.8-live", "Puck", "handle-123456", null))
            val request = server.takeRequest()
            assertEquals("POST", request.method)
            assertEquals("/api/audio/voice-live/session", request.path)
            val body = Json.parseToJsonElement(request.body.readUtf8()).jsonObject
            assertEquals("gemini-live", body["engine"]!!.jsonPrimitive.content)
            assertEquals("handle-123456", body["resume_handle"]!!.jsonPrimitive.content)
            assertEquals("Puck", body["voice"]!!.jsonPrimitive.content)
            assertNull("unset fields are omitted", body["history"])
            assertEquals("auth_tokens/abc", minted.token)
            assertTrue(minted.resumed)
            assertEquals("Hi", minted.greeting)
        }

    @Test
    fun freshSessionSendsHistoryInDesktopShape() =
        runBlocking {
            enqueue(200, """{"ok":true,"token":"t","ws_url":"wss://x.test/ws","model":"m","voice":"Kore"}""")
            minter.mint(GeminiMintRequest(null, null, null, listOf(VoiceLiveHistoryTurn.of("assistant", "Done."))))
            val body = Json.parseToJsonElement(server.takeRequest().body.readUtf8()).jsonObject
            assertNull(body["resume_handle"])
            val turn = body["history"]!!.jsonArray.single().jsonObject
            assertEquals("message", turn["type"]!!.jsonPrimitive.content)
            val part = turn["content"]!!.jsonArray.single() as JsonObject
            assertEquals("output_text", part["type"]!!.jsonPrimitive.content)
        }

    @Test
    fun serviceUnavailableMeansNoGeminiKeyOnServer() {
        enqueue(503, """{"detail":"Gemini Live needs a Gemini API key (GEMINI_API_KEY, ...)"}""")
        assertEquals(VoiceLiveSessionError.NoServerKey, mintError())
    }

    @Test
    fun badGatewayWithApiKeyRejectedKindIsKeyRejected() {
        enqueue(
            502,
            """{"detail":{"kind":"api_key_rejected","message":"Gemini rejected the API key","key":"GEMINI_API_KEY"}}""",
        )
        assertEquals(VoiceLiveSessionError.KeyRejected("Gemini rejected the API key"), mintError())
    }

    @Test
    fun plainBadGatewayIsAGenericFailureWithServerMessage() {
        enqueue(502, """{"detail":"Gemini did not return an ephemeral session token."}""")
        assertEquals(
            VoiceLiveSessionError.Failed(502, "Gemini did not return an ephemeral session token."),
            mintError(),
        )
    }

    @Test
    fun successWithoutTokenIsRefusedRatherThanOpeningASocket() {
        enqueue(200, """{"ok":true,"ws_url":"wss://x.test/ws","model":"m"}""")
        assertTrue(mintError() is VoiceLiveSessionError.Failed)
    }

    @Test
    fun nonJsonErrorBodyStillMaps() {
        enqueue(502, "<html>Bad gateway</html>")
        assertEquals(VoiceLiveSessionError.Failed(502, null), mintError())
    }
}
