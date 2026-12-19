package com.m57.hermescontrol.notification.push

import android.content.Context
import com.m57.hermescontrol.R
import com.m57.hermescontrol.data.local.DataScope
import com.m57.hermescontrol.data.remote.ApiClient
import com.m57.hermescontrol.data.remote.OkHttpProvider
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.util.concurrent.TimeUnit

/** Fork: push relay of the 0x21 deployment, prefilled while nothing is paired yet. */
const val HOMIE_DEFAULT_RELAY_URL = "https://push.0x21.sh"

data class PairAllResult(
    val total: Int,
    val paired: List<String>,
    val failed: Map<String, String>,
)

/**
 * Fork: pairs every profile of the gateway in one go, so one tap covers all agents.
 * Each profile keeps its own enrollment and keys (see [ConnectorPushManager.pair]); the
 * UnifiedPush distributor only asks once per app, not once per profile.
 */
object HomiePushPairing {
    private val client: OkHttpClient by lazy {
        OkHttpProvider.external
            .newBuilder()
            .followRedirects(false)
            .followSslRedirects(false)
            .connectTimeout(5, TimeUnit.SECONDS)
            .readTimeout(5, TimeUnit.SECONDS)
            .build()
    }

    /**
     * True when [relayUrl] is an ntfy server rather than a push relay, a frequent mix-up
     * because both URLs are set up together. ntfy answers `/v1/health` with `{"healthy":…}`,
     * a relay does not serve that path.
     */
    suspend fun looksLikeNtfyServer(relayUrl: String): Boolean =
        withContext(Dispatchers.IO) {
            val base = ConnectorPreviewCrypto.normalizeRelayUrl(relayUrl) ?: return@withContext false
            val request =
                Request
                    .Builder()
                    .url("$base/v1/health")
                    .get()
                    .build()
            try {
                client.newCall(request).execute().use { response ->
                    response.isSuccessful && response.body.string().contains("\"healthy\"")
                }
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                false
            }
        }

    /** Profiles the connector serves on this gateway, as reported by its `/setup` endpoint. */
    suspend fun gatewayProfiles(fallback: String): Result<List<String>> =
        try {
            val response = ApiClient.hermesApi.getMobileConnectorSetup()
            if (response.isSuccessful) {
                val profiles =
                    response
                        .body()
                        ?.profiles
                        .orEmpty()
                        .filter { it.isNotBlank() }
                        .distinct()
                Result.success(profiles.ifEmpty { listOf(fallback) })
            } else {
                Result.failure(IllegalStateException("HTTP ${response.code()}"))
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }

    suspend fun pairAll(
        context: Context,
        base: DataScope,
        relayUrl: String,
    ): Result<PairAllResult> {
        val profiles = gatewayProfiles(base.activeProfileId).getOrElse { return Result.failure(it) }
        val paired = mutableListOf<String>()
        val failed = linkedMapOf<String, String>()
        for (profile in profiles) {
            ConnectorPushManager
                .pair(context, base.copy(activeProfileId = profile), relayUrl)
                .onSuccess { paired += profile }
                .onFailure { failed[profile] = it.message ?: it.javaClass.simpleName }
        }
        return Result.success(PairAllResult(total = profiles.size, paired = paired, failed = failed))
    }

    /** Number of [profiles] that already have a local enrollment for [base]'s connection. */
    fun pairedCount(
        context: Context,
        base: DataScope,
        profiles: List<String>,
    ): Int {
        val store = ConnectorPushStore.getInstance(context) ?: return 0
        return profiles.count { store.get(base.copy(activeProfileId = it)) != null }
    }

    /** "x of y agents paired" for the connection of [base], or null when the gateway is unreachable. */
    suspend fun pairedSummary(
        context: Context,
        base: DataScope,
    ): String? {
        val profiles = gatewayProfiles(base.activeProfileId).getOrNull() ?: return null
        return context.getString(
            R.string.homie_push_paired_count,
            pairedCount(context, base, profiles),
            profiles.size,
        )
    }

    /** User-facing error when [relayUrl] cannot be the push relay, else null. */
    suspend fun relayInputError(
        context: Context,
        relayUrl: String,
    ): String? =
        if (looksLikeNtfyServer(relayUrl)) {
            context.getString(R.string.homie_push_relay_is_ntfy, HOMIE_DEFAULT_RELAY_URL)
        } else {
            null
        }

    fun describe(
        context: Context,
        result: PairAllResult,
    ): String =
        if (result.failed.isEmpty()) {
            context.getString(R.string.homie_push_pair_all_done, result.paired.size, result.total)
        } else {
            context.getString(
                R.string.homie_push_pair_all_partial,
                result.paired.size,
                result.total,
                result.failed.entries.joinToString { "${it.key} (${it.value})" },
            )
        }
}
