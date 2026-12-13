package com.m57.hermescontrol.data.voice.gemini

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.boolean
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Base64

class GeminiLiveFramesTest {
    private fun b64(vararg bytes: Int): String =
        Base64.getEncoder().encodeToString(ByteArray(bytes.size) { bytes[it].toByte() })

    @Test
    fun parsesSetupComplete() {
        assertEquals(listOf(GeminiEvent.SetupComplete), GeminiFrameParser.parse("""{"setupComplete":{}}"""))
    }

    @Test
    fun interruptedComesBeforeAudioOfTheSameFrame() {
        val events =
            GeminiFrameParser.parse(
                """{"serverContent":{"modelTurn":{"parts":[{"inlineData":{"mimeType":"audio/pcm;rate=24000",""" +
                    """"data":"${b64(1, 2, 3, 4)}"}}]},"interrupted":true,"turnComplete":true}}""",
            )
        assertEquals(GeminiEvent.Interrupted, events.first())
        val audio = events.filterIsInstance<GeminiEvent.Audio>().single()
        assertArrayEquals(byteArrayOf(1, 2, 3, 4), audio.pcm)
        assertEquals(GeminiEvent.TurnComplete, events.last())
        assertTrue(GeminiEvent.ModelTurn in events)
    }

    @Test
    fun ignoresNonAudioPartsAndBrokenBase64() {
        val events =
            GeminiFrameParser.parse(
                """{"serverContent":{"modelTurn":{"parts":[{"text":"hi"},""" +
                    """{"inlineData":{"mimeType":"image/png","data":"${b64(1)}"}},""" +
                    """{"inlineData":{"mimeType":"audio/pcm","data":"!!not base64!!"}}]}}}""",
            )
        assertEquals(listOf(GeminiEvent.ModelTurn), events)
    }

    @Test
    fun parsesTranscriptionsAndStripsNoSpeechToken() {
        val events =
            GeminiFrameParser.parse(
                """{"serverContent":{"inputTranscription":{"text":"hello"},""" +
                    """"outputTranscription":{"text":"<no speech>{\"a\":1}Sure"}}}""",
            )
        assertEquals(
            listOf(GeminiEvent.InputTranscript("hello"), GeminiEvent.OutputTranscript("Sure")),
            events,
        )
        assertEquals(
            emptyList<GeminiEvent>(),
            GeminiFrameParser.parse("""{"serverContent":{"outputTranscription":{"text":"<no speech>"}}}"""),
        )
    }

    @Test
    fun parsesToolCallsDroppingNamelessOnes() {
        val events =
            GeminiFrameParser.parse(
                """{"toolCall":{"functionCalls":[{"id":"c1","name":"ask_hermes","args":{"request":"weather"}},""" +
                    """{"id":"c2"},{"name":"cancel_hermes"}]}}""",
            )
        val calls = (events.single() as GeminiEvent.ToolCalls).calls
        assertEquals(listOf("ask_hermes", "cancel_hermes"), calls.map { it.name })
        assertEquals("c1", calls[0].id)
        assertEquals(JsonPrimitive("weather"), calls[0].args["request"])
        assertEquals(null, calls[1].id)
        assertTrue(calls[1].args.isEmpty())
    }

    @Test
    fun parsesToolCallCancellationGoAwayAndResumption() {
        assertEquals(
            listOf(GeminiEvent.ToolCallCancellation(listOf("c1", "c2"))),
            GeminiFrameParser.parse("""{"toolCallCancellation":{"ids":["c1","c2"]}}"""),
        )
        assertEquals(
            listOf(GeminiEvent.GoAway("9s")),
            GeminiFrameParser.parse("""{"goAway":{"timeLeft":"9s"}}"""),
        )
        assertEquals(
            listOf(GeminiEvent.ResumptionHandle("h-1")),
            GeminiFrameParser.parse("""{"sessionResumptionUpdate":{"resumable":true,"newHandle":"h-1"}}"""),
        )
    }

    @Test
    fun nonResumableUpdateYieldsNoHandle() {
        assertEquals(
            emptyList<GeminiEvent>(),
            GeminiFrameParser.parse("""{"sessionResumptionUpdate":{"resumable":false,"newHandle":"h-1"}}"""),
        )
        assertEquals(
            emptyList<GeminiEvent>(),
            GeminiFrameParser.parse("""{"sessionResumptionUpdate":{"resumable":true}}"""),
        )
    }

    @Test
    fun malformedOrUnknownFramesYieldNothing() {
        listOf("", "not json", "[1,2]", "null", """{"usageMetadata":{}}""", """{"serverContent":"x"}""").forEach {
            assertEquals(it, emptyList<GeminiEvent>(), GeminiFrameParser.parse(it))
        }
    }

    @Test
    fun setupFrameCarriesOnlyTheModel() {
        val frame = Json.parseToJsonElement(GeminiClientFrames.setup("models/gemini-3.8-live")).jsonObject
        assertEquals(setOf("setup"), frame.keys)
        val setup = frame["setup"]!!.jsonObject
        assertEquals(setOf("model"), setup.keys)
        assertEquals("models/gemini-3.8-live", setup["model"]!!.jsonPrimitive.content)
    }

    @Test
    fun audioFrameIsBase64Pcm16At16k() {
        val audio =
            Json
                .parseToJsonElement(GeminiClientFrames.audio(byteArrayOf(9, 8)))
                .jsonObject["realtimeInput"]!!
                .jsonObject["audio"]!!
                .jsonObject
        assertEquals("audio/pcm;rate=16000", audio["mimeType"]!!.jsonPrimitive.content)
        assertArrayEquals(byteArrayOf(9, 8), Base64.getDecoder().decode(audio["data"]!!.jsonPrimitive.content))
    }

    @Test
    fun contextTextIsAClientContentTurnThatDoesNotCompleteTheTurn() {
        val content = Json.parseToJsonElement(GeminiClientFrames.contextText("note")).jsonObject["clientContent"]!!
        assertFalse(content.jsonObject["turnComplete"]!!.jsonPrimitive.boolean)
        val turns = content.jsonObject["turns"]!!.jsonArray
        val turn = turns.single().jsonObject
        assertEquals("user", turn["role"]!!.jsonPrimitive.content)
        assertEquals(
            "note",
            turn["parts"]!!
                .jsonArray
                .single()
                .jsonObject["text"]!!
                .jsonPrimitive.content,
        )
    }

    @Test
    fun chunksStayWithinLimitAndSplitOnSentences() {
        val sentence = "This sentence is exactly forty chars ok. "
        val text = sentence.repeat(100)
        val chunks = chunkForGemini(text, 200)
        assertTrue(chunks.all { it.length <= 200 })
        assertTrue("chunks end on a sentence", chunks.all { it.endsWith(".") })
        assertEquals(text.trim(), chunks.joinToString(" "))
    }

    @Test
    fun overlongSentenceIsHardSplitAndNothingIsLost() {
        val long = "x".repeat(3_000)
        val chunks = chunkForGemini("Short one. $long. Tail.", GEMINI_APPEND_CHAR_LIMIT)
        assertTrue(chunks.all { it.length <= GEMINI_APPEND_CHAR_LIMIT })
        assertEquals("Short one.", chunks.first())
        assertEquals("Tail.", chunks.last())
        assertEquals("Short one. $long. Tail.".replace(" ", ""), chunks.joinToString("").replace(" ", ""))
    }

    @Test
    fun chunkingCollapsesWhitespaceAndDropsEmptyInput() {
        assertEquals(listOf("a b c"), chunkForGemini("  a\n\n b\t c  "))
        assertEquals(emptyList<String>(), chunkForGemini(" \n\t "))
    }
}
