package com.gehihi.tracker.data

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import okhttp3.OkHttpClient
import okhttp3.Request
import java.time.Instant
import java.util.concurrent.TimeUnit
import kotlin.math.max
import kotlin.math.roundToInt

class QuotaRepository(
    private val prefs: TrackerPrefs,
    private val client: OkHttpClient = defaultClient(),
) {
    private val json = Json { ignoreUnknownKeys = true }

    @Serializable
    private data class OpenRouterCreditsEnvelope(val data: OpenRouterCreditsData? = null)

    @Serializable
    private data class OpenRouterCreditsData(
        val total_credits: Double? = null,
        val total_usage: Double? = null,
    )

    @Serializable
    private data class OpenRouterKeyEnvelope(val data: OpenRouterKeyData? = null)

    @Serializable
    private data class OpenRouterKeyData(
        val limit: Double? = null,
        val limit_remaining: Double? = null,
        val usage: Double? = null,
    )

    suspend fun syncNow(forceOpenRouterRefresh: Boolean = false): Result<StatusResponse> =
        withContext(Dispatchers.IO) {
            val config = prefs.loadConfig()
            if (config.workerUrl.isBlank()) {
                val err = "Set Cloudflare Worker URL in Gehihi Tracker"
                prefs.saveError(err)
                return@withContext Result.failure(IllegalStateException(err))
            }

            try {
                val askWorkerForOpenRouter = config.openRouterEnabled && config.openRouterDirectKey.isBlank()
                val query = buildString {
                    if (askWorkerForOpenRouter) {
                        append("?include_openrouter=1")
                        if (forceOpenRouterRefresh) append("&force=1")
                    }
                }
                val url = "${config.workerUrl.trimEnd('/')}/api/status$query"
                val request = Request.Builder()
                    .url(url)
                    .header("Accept", "application/json")
                    .apply {
                        if (config.readToken.isNotBlank()) {
                            header("Authorization", "Bearer ${config.readToken}")
                        }
                    }
                    .get()
                    .build()

                val baseStatus = client.newCall(request).execute().use { res ->
                    if (!res.isSuccessful) {
                        val msg = "Worker HTTP ${res.code}"
                        prefs.saveError(msg)
                        return@withContext Result.failure(IllegalStateException(msg))
                    }
                    val bodyStr = res.body?.string().orEmpty()
                    json.decodeFromString<StatusResponse>(bodyStr)
                }

                val finalStatus = if (config.openRouterEnabled && config.openRouterDirectKey.isNotBlank()) {
                    val directOr = fetchOpenRouterDirect(config.openRouterDirectKey)
                    baseStatus.copy(openRouter = directOr)
                } else {
                    baseStatus
                }

                prefs.saveSnapshot(finalStatus)
                Result.success(finalStatus)
            } catch (e: Exception) {
                val msg = e.message ?: "Network error"
                prefs.saveError(msg)
                Result.failure(e)
            }
        }

    private fun fetchOpenRouterDirect(apiKey: String): OpenRouterCredits {
        val nowIso = Instant.now().toString()
        val authHeader = "Bearer ${apiKey.trim()}"

        // Primary: GET /api/v1/credits (account-wide total_credits & total_usage)
        runCatching {
            val req = Request.Builder()
                .url("https://openrouter.ai/api/v1/credits")
                .header("Authorization", authHeader)
                .header("Accept", "application/json")
                .get()
                .build()
            client.newCall(req).execute().use { res ->
                if (res.isSuccessful) {
                    val parsed = json.decodeFromString<OpenRouterCreditsEnvelope>(res.body?.string().orEmpty())
                    val total = parsed.data?.total_credits
                    val used = parsed.data?.total_usage
                    if (total != null && used != null) {
                        val remaining = max(0.0, total - used)
                        val pct = if (total > 0.0) ((remaining / total) * 1000.0).roundToInt() / 10.0 else 0.0
                        return OpenRouterCredits(
                            enabled = true,
                            available = true,
                            totalCreditsUsd = round2(total),
                            totalUsageUsd = round2(used),
                            remainingUsd = round2(remaining),
                            remainingPct = pct.coerceIn(0.0, 100.0),
                            fetchedAt = nowIso,
                        )
                    }
                }
            }
        }

        // Fallback: GET /api/v1/auth/key (scoped key limit/usage)
        return runCatching {
            val req = Request.Builder()
                .url("https://openrouter.ai/api/v1/auth/key")
                .header("Authorization", authHeader)
                .header("Accept", "application/json")
                .get()
                .build()
            client.newCall(req).execute().use { res ->
                if (!res.isSuccessful) {
                    return OpenRouterCredits(
                        enabled = true,
                        available = false,
                        fetchedAt = nowIso,
                        error = "OpenRouter HTTP ${res.code}",
                    )
                }
                val parsed = json.decodeFromString<OpenRouterKeyEnvelope>(res.body?.string().orEmpty())
                val limit = parsed.data?.limit
                val remaining = parsed.data?.limit_remaining
                val usage = parsed.data?.usage
                val pct = if (limit != null && limit > 0 && remaining != null) {
                    ((remaining / limit) * 1000.0).roundToInt() / 10.0
                } else {
                    null
                }
                OpenRouterCredits(
                    enabled = true,
                    available = remaining != null || usage != null,
                    totalCreditsUsd = limit?.let(::round2),
                    totalUsageUsd = usage?.let(::round2),
                    remainingUsd = remaining?.let { round2(max(0.0, it)) },
                    remainingPct = pct?.coerceIn(0.0, 100.0),
                    limitUsd = limit?.let(::round2),
                    fetchedAt = nowIso,
                )
            }
        }.getOrElse {
            OpenRouterCredits(
                enabled = true,
                available = false,
                fetchedAt = nowIso,
                error = it.message ?: "OpenRouter error",
            )
        }
    }

    private fun round2(v: Double): Double = (v * 100.0).roundToInt() / 100.0

    companion object {
        fun defaultClient(): OkHttpClient = OkHttpClient.Builder()
            .connectTimeout(12, TimeUnit.SECONDS)
            .readTimeout(15, TimeUnit.SECONDS)
            .callTimeout(20, TimeUnit.SECONDS)
            .build()
    }
}
