package com.m57.hermescontrol.data.remote

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import retrofit2.http.GET
import retrofit2.http.POST

/**
 * The app's `/api/audio/voice-live/` Retrofit routes against the REST route snapshot vendored with
 * the gateway contract (`scripts/sync-gateway-contract.sh` → `rest-routes.txt`). A route renamed or
 * dropped upstream fails here when the nightly snapshot refresh lands, not on a user's call.
 */
class VoiceLiveRouteContractTest {
    private val snapshot: Set<String> by lazy {
        val stream =
            requireNotNull(javaClass.getResourceAsStream("/gateway-contract/rest-routes.txt")) {
                "gateway-contract/rest-routes.txt missing from test resources"
            }
        val lines = stream.bufferedReader().use { it.readLines() }
        lines.mapNotNull { line -> line.trim().ifEmpty { null } }.toSet()
    }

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
