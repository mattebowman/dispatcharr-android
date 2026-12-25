package com.dispatcharr.android.data.remote

import android.content.Context
import com.dispatcharr.android.data.local.ServerStore
import com.dispatcharr.android.data.model.AuthMode
import com.dispatcharr.android.data.model.ServerProfile
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.serialization.json.Json
import okhttp3.OkHttpClient
import java.util.UUID

/**
 * Owns the OkHttpClient and builds [DispatcharrClient] instances for the
 * active server profile. Callers must call [client] after a server has been
 * selected; [requireClient] throws a user-actionable error instead.
 */
class SessionManager(context: Context, private val serverStore: ServerStore) {

    private val appContext = context.applicationContext

    private val httpClient: OkHttpClient by lazy {
        OkHttpClient.Builder().build()
    }

    private val json = Json { ignoreUnknownKeys = true; coerceInputValues = true }

    /** Most recently built client, kept so token refreshes can persist. */
    @Volatile
    var activeProfile: ServerProfile? = null
        private set

    suspend fun activeServer(): ServerProfile? =
        serverStore.servers.first().firstOrNull { it.id == serverStore.currentActiveServerId() }

    suspend fun client(): DispatcharrClient? {
        val profile = activeServer() ?: return null
        return buildClient(profile)
    }

    suspend fun requireClient(): DispatcharrClient =
        client() ?: throw DispatcharrException("No active server configured")

    /**
     * Validate credentials and persist the profile. For PASSWORD mode this
     * performs the token exchange; API_KEY mode just verifies with a
     * version call. Returns the version string on success.
     */
    suspend fun connectAndSave(
        name: String,
        baseUrl: String,
        authMode: AuthMode,
        apiKey: String?,
        username: String?,
        password: String?,
    ): String {
        val normalized = normalizeBaseUrl(baseUrl)
        val candidate = ServerProfile(
            id = UUID.randomUUID().toString(),
            name = name.ifBlank { normalized },
            baseUrl = normalized,
            authMode = authMode,
            apiKey = apiKey?.takeIf { it.isNotBlank() },
            username = username,
        )
        val probe = buildClient(candidate)
        val version = when (authMode) {
            AuthMode.API_KEY -> probe.version()
            AuthMode.PASSWORD -> {
                requireNotNull(password) { "Password is required" }
                probe.login(username.orEmpty(), password).access
                probe.version()
            }
        }
        serverStore.upsert(candidate)
        serverStore.setActive(candidate.id)
        return version
    }

    fun buildClient(profile: ServerProfile): DispatcharrClient {
        activeProfile = profile
        return DispatcharrClient(
            profile = profile,
            tokenStore = { updated -> persist(updated) },
            okHttpClient = httpClient,
            json = json,
        )
    }

    private fun persist(profile: ServerProfile) {
        // Fire-and-forget: token refresh results should survive app restarts.
        CoroutineScope(Dispatchers.IO).launch {
            serverStore.upsert(profile)
        }
    }

    companion object {
        fun normalizeBaseUrl(input: String): String {
            var value = input.trim()
            if (value.isEmpty()) return value
            if (!value.startsWith("http://") && !value.startsWith("https://")) {
                value = "https://$value"
            }
            return value.trimEnd('/')
        }
    }
}
