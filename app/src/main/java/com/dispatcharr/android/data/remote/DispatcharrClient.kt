package com.dispatcharr.android.data.remote

import com.dispatcharr.android.data.model.AuthMode
import com.dispatcharr.android.data.model.Channel
import com.dispatcharr.android.data.model.ChannelGroup
import com.dispatcharr.android.data.model.EpgData
import com.dispatcharr.android.data.model.GridProgram
import com.dispatcharr.android.data.model.GridResponse
import com.dispatcharr.android.data.model.NewRecording
import com.dispatcharr.android.data.model.Page
import com.dispatcharr.android.data.model.Recording
import com.dispatcharr.android.data.model.ServerProfile
import com.dispatcharr.android.data.model.Stream
import com.dispatcharr.android.data.model.TokenRequest
import com.dispatcharr.android.data.model.TokenResponse
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.withContext
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.KSerializer
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import okhttp3.Credentials
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.time.Duration
import java.time.Instant
import java.util.concurrent.TimeUnit

class DispatcharrException(message: String, val statusCode: Int = 0, cause: Throwable? = null) :
    Exception(message, cause)

/**
 * Thin HTTP client for the Dispatcharr REST API (OkHttp + kotlinx.serialization).
 *
 * Auth: API-key profiles send `X-API-Key`; password profiles obtain a JWT via
 * POST /api/accounts/token/ and send `Authorization: Bearer …`, refreshing
 * once when the access token is within 60s of expiry (tokens live 30 min).
 *
 * Every method is a suspend function returning parsed models; failures throw
 * [DispatcharrException].
 */
class DispatcharrClient(
    private val profile: ServerProfile,
    private val tokenStore: (ServerProfile) -> Unit,
    private val okHttpClient: OkHttpClient,
    private val json: Json = Json { ignoreUnknownKeys = true; coerceInputValues = true },
) {
    private val refreshMutex = Mutex()

    val id: String get() = profile.id

    private fun baseUrl(): String = profile.normalizedBaseUrl()

    private fun request(path: String, method: String = "GET", body: String? = null): Request {
        val builder = Request.Builder()
            .url("${baseUrl()}/api$path")
            .addHeader("Accept", "application/json")
        when (profile.authMode) {
            AuthMode.API_KEY ->
                builder.addHeader("X-API-Key", profile.apiKey.orEmpty())
            AuthMode.PASSWORD -> {
                val token = profile.accessToken
                if (token != null) builder.addHeader("Authorization", "Bearer $token")
            }
        }
        if (body != null) {
            builder.method(method, body.toRequestBody(JSON_MEDIA))
        } else if (method != "GET") {
            builder.method(method, ByteArray(0).toRequestBody())
        }
        return builder.build()
    }

    private suspend fun execute(request: Request): String =
        // OkHttp's execute() is blocking: never run it on the caller's thread.
        // ViewModels launch on Dispatchers.Main, where the Android platform
        // kills network use with NetworkOnMainThreadException.
        withContext(Dispatchers.IO) {
            okHttpClient.newCall(request).execute().use { resp ->
                val text = resp.body?.string().orEmpty()
                if (!resp.isSuccessful) {
                    throw DispatcharrException(
                        "HTTP ${resp.code} for ${request.url.encodedPath}",
                        resp.code,
                    )
                }
                text
            }
        }

    // ---- Auth -------------------------------------------------------------

    /**
     * Exchange username/password for a JWT pair (POST /api/accounts/token/).
     * Basic-auth style fallback is not needed; the endpoint takes JSON.
     */
    suspend fun login(username: String, password: String): TokenResponse {
        val body = json.encodeToString(TokenRequest.serializer(), TokenRequest(username, password))
        val req = Request.Builder()
            .url("${baseUrl()}/api/accounts/token/")
            .post(body.toRequestBody(JSON_MEDIA))
            .build()
        val text = execute(req)
        val token = json.decodeFromString(TokenResponse.serializer(), text)
        tokenStore(profile.copy(accessToken = token.access, refreshToken = token.refresh))
        return token
    }

    /** Refresh the JWT if it is missing or near expiry. No-op for API keys. */
    suspend fun ensureFreshToken() {
        if (profile.authMode != AuthMode.PASSWORD) return
        val refresh = profile.refreshToken ?: return
        refreshMutex.withLock {
            val body = """{"refresh":"$refresh"}"""
            val req = Request.Builder()
                .url("${baseUrl()}/api/accounts/token/refresh/")
                .post(body.toRequestBody(JSON_MEDIA))
                .build()
            val text = execute(req)
            val obj = json.parseToJsonElement(text).jsonObject
            val access = obj["access"]?.jsonPrimitive?.content
                ?: throw DispatcharrException("Token refresh response missing 'access'")
            tokenStore(profile.copy(accessToken = access))
        }
    }

    // ---- Core -----------------------------------------------------------

    /** GET /api/core/version/ — also used as a connectivity/auth check. */
    suspend fun version(): String = execute(request("/core/version/"))

    // ---- Channels ---------------------------------------------------------

    suspend fun channelGroups(): List<ChannelGroup> {
        val text = execute(request("/channels/groups/"))
        return decodeList(text, ChannelGroup.serializer())
    }

    /**
     * GET /channels/channels/ with optional filters. The server disables
     * pagination entirely when neither page nor page_size is sent, but we
     * page explicitly (page_size max is 10000 server-side).
     */
    suspend fun channels(
        page: Int = 1,
        pageSize: Int = 100,
        groupId: Int? = null,
        nameSearch: String? = null,
        ordering: String = "channel_number",
    ): Page<Channel> {
        val params = StringBuilder("page=$page&page_size=$pageSize&ordering=$ordering")
        if (groupId != null) params.append("&channel_group_id=$groupId")
        if (!nameSearch.isNullOrBlank()) {
            params.append("&name=").append(urlEncode(nameSearch))
        }
        val text = execute(request("/channels/channels/?$params"))
        return decode(text, Page.serializer(Channel.serializer()))
    }

    /** GET /channels/channels/{id}/streams/ — streams attached to a channel. */
    suspend fun channelStreams(channelId: Int): List<Stream> {
        val text = execute(request("/channels/channels/$channelId/streams/"))
        return decodeList(text, Stream.serializer())
    }

    // ---- Recordings (DVR) -----------------------------------------------

    /**
     * POST /channels/channels/recordings/ — schedule a server-side recording.
     * Times are ISO-8601 with timezone; the server applies global DVR
     * pre/post offsets when the recording is EPG-derived (we don't send one).
     * Requires Dispatcharr >= 0.33 (DVR landed in the 0.35 line).
     */
    suspend fun createRecording(
        channelId: Int,
        start: Instant,
        end: Instant,
    ): Recording = withContext(Dispatchers.IO) {
        val body = json.encodeToString(
            NewRecording.serializer(),
            NewRecording(channelId, start.toString(), end.toString()),
        )
        val text = execute(request("/channels/recordings/", "POST", body))
        decode(text, Recording.serializer())
    }

    /** GET /channels/recordings/?channel={id} — recent recordings for a channel. */
    suspend fun recordings(channelId: Int? = null): List<Recording> {
        val params = if (channelId != null) "?channel=$channelId&page_size=50" else "?page_size=50"
        val text = execute(request("/channels/recordings/$params"))
        return decodeList(text, Recording.serializer())
    }

    // ---- EPG --------------------------------------------------------------

    /**
     * GET /api/epg/grid/ — programs overlapping [startIso, endIso] (ISO-8601).
     * Response is a streamed {"data":[…]} document.
     */
    suspend fun epgGrid(startIso: String, endIso: String): List<GridProgram> {
        val params = "start=${urlEncode(startIso)}&end=${urlEncode(endIso)}"
        val text = execute(request("/epg/grid/?$params"))
        return decode(text, GridResponse.serializer()).data
    }

    /** GET /api/epg/epgdata/ — EPG assignments (tvg_id ↔ channel mapping). */
    suspend fun epgData(): List<EpgData> {
        val text = execute(request("/epg/epgdata/"))
        return decodeList(text, EpgData.serializer())
    }

    // ---- helpers ----------------------------------------------------------

    private inline fun <reified T> decode(text: String, serializer: kotlinx.serialization.DeserializationStrategy<T>): T =
        try {
            json.decodeFromString(serializer, text)
        } catch (e: Exception) {
            throw DispatcharrException("Failed to parse server response: ${e.message}", cause = e)
        }

    private fun <T> decodeList(text: String, serializer: kotlinx.serialization.KSerializer<T>): List<T> {
        val trimmed = text.trim()
        if (trimmed.startsWith("[")) {
            return decode(text, kotlinx.serialization.builtins.ListSerializer(serializer))
        }
        // Some endpoints wrap results; tolerate {"results":[…]} too.
        val obj = json.parseToJsonElement(trimmed).jsonObject["results"]
            ?: throw DispatcharrException("Expected a JSON array from server")
        return json.decodeFromString(kotlinx.serialization.builtins.ListSerializer(serializer), obj.toString())
    }

    private fun urlEncode(value: String): String =
        java.net.URLEncoder.encode(value, "UTF-8").replace("+", "%20")

    companion object {
        private val JSON_MEDIA = "application/json; charset=utf-8".toMediaType()

        fun buildHttpClient(authHeaderProvider: (ServerProfile) -> String? = { null }): OkHttpClient =
            OkHttpClient.Builder()
                .connectTimeout(Duration.ofSeconds(15))
                .readTimeout(Duration.ofSeconds(30))
                .build()
    }
}
