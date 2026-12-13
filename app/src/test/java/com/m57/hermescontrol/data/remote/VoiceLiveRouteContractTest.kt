package com.m57.hermescontrol.data.remote

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.Test
import retrofit2.http.GET
import retrofit2.http.POST

/**
 * The app's `/api/audio/voice-live/` Retrofit routes against the REST route snapshot vendored with
 * the gateway contract (`scripts/sync-gateway-contract.sh` → `rest-routes.json`). A route renamed or
 * dropped upstream fails here when the nightly snapshot refresh lands, not on a user's call.
 */
class VoiceLiveRouteContractTest {
    private val snapshot: Set<String> by lazy {
        val stream =
            requireNotNull(javaClass.getResourceAsStream("/gateway-contract/rest-routes.json")) {
                "gateway-contract/rest-routes.json missing from test resources"
            }
        val text = stream.bufferedReader().use { it.readText() }
        Json
            .parseToJsonElement(text)
            .jsonObject
            .getValue("routes")
            .jsonArray
            .map { it.jsonObject }
            .filter { it.field("path").startsWith(PREFIX) }
            .map { "${it.field("method")} ${it.field("path")}" }
            .toSet()
    }

    private fun JsonObject.field(name: String): String = getValue(name).jsonPrimitive.content

    private val appRoutes: Set<String> by lazy {
        HermesApiService::class.java.methods
            .mapNotNull { method ->
                method.getAnnotation(GET::class.java)?.let { "GET /${it.value}" }
                    ?: method.getAnnotation(POST::class.java)?.let { "POST /${it.value}" }
            }.filter { it.substringAfter(' ').startsWith(PREFIX) }
            .toSet()
    }

    @Test
    fun everyVoiceLiveRouteTheAppCallsExistsUpstream() {
        assertEquals(
            setOf(
                "GET /api/audio/voice-live/status",
                "GET /api/audio/voice-live/gemini/models",
                "POST /api/audio/voice-live/session",
            ),
            appRoutes,
        )
        val missing = appRoutes - snapshot
        assertTrue("routes the server no longer serves: $missing", missing.isEmpty())
    }

    @Test
    fun snapshotLinesAreMethodAndPath() {
        assertTrue(snapshot.isNotEmpty())
        snapshot.forEach { line ->
            assertTrue(line, Regex("""^(GET|POST|PUT|PATCH|DELETE) /api/audio/voice-live/\S+$""").matches(line))
        }
    }

    private companion object {
        const val PREFIX = "/api/audio/voice-live/"
    }
}
