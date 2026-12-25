package com.dispatcharr.android.data.local

import android.content.Context
import androidx.datastore.core.DataStore
import com.dispatcharr.android.data.model.ServerProfile
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.serialization.json.Json

private val Context.appDataStore: DataStore<Preferences> by preferencesDataStore(name = "dispatcharr")

/**
 * Multi-server profile storage. Profiles are kept as a JSON array in a single
 * DataStore key; the active-server key names the profile the UI targets.
 */
class ServerStore(context: Context) {

    private val store = context.appDataStore
    private val json = Json { ignoreUnknownKeys = true }

    val servers: Flow<List<ServerProfile>> =
        store.data.map { prefs -> decode(prefs[KEY_SERVERS]) }

    val activeServerId: Flow<String?> =
        store.data.map { it[KEY_ACTIVE]?.takeIf { value -> value.isNotEmpty() } }

    suspend fun currentActiveServerId(): String? = activeServerId.first()

    suspend fun upsert(profile: ServerProfile) {
        store.edit { prefs ->
            val current = decode(prefs[KEY_SERVERS])
            val updated = current.filterNot { it.id == profile.id } + profile
            prefs[KEY_SERVERS] = json.encodeToString(ListSerializer, updated)
        }
    }

    suspend fun remove(serverId: String) {
        store.edit { prefs ->
            val current = decode(prefs[KEY_SERVERS])
            prefs[KEY_SERVERS] = json.encodeToString(
                ListSerializer,
                current.filterNot { it.id == serverId },
            )
            if (prefs[KEY_ACTIVE] == serverId) prefs[KEY_ACTIVE] = ""
        }
    }

    suspend fun setActive(serverId: String) {
        store.edit { prefs -> prefs[KEY_ACTIVE] = serverId }
    }

    private fun decode(raw: String?): List<ServerProfile> =
        raw?.let { runCatching { json.decodeFromString(ListSerializer, it) }.getOrDefault(emptyList()) }
            .orEmpty()

    private companion object {
        val KEY_SERVERS = stringPreferencesKey("servers")
        val KEY_ACTIVE = stringPreferencesKey("active_server")
        val ListSerializer =
            kotlinx.serialization.builtins.ListSerializer(ServerProfile.serializer())
    }
}

/**
 * Favorited channels, stored locally as a set of "<serverId>:<channelId>"
 * keys so favorites are per-server and need no server-side state.
 */
class FavoritesStore(context: Context) {

    private val store = context.appDataStore

    fun favorites(serverId: String): Flow<Set<Int>> =
        store.data.map { prefs ->
            prefs[KEY_FAVORITES]
                .orEmpty()
                .filter { it.startsWith("$serverId:") }
                .mapNotNull { it.substringAfter(':').toIntOrNull() }
                .toSet()
        }

    /** Toggles membership; returns the resulting favorite ids for [serverId]. */
    suspend fun toggle(serverId: String, channelId: Int): Set<Int> {
        val key = "$serverId:$channelId"
        var result: Set<Int> = emptySet()
        store.edit { prefs ->
            val current = prefs[KEY_FAVORITES].orEmpty().toMutableSet()
            if (!current.add(key)) current.remove(key)
            prefs[KEY_FAVORITES] = current
            result = current
                .filter { it.startsWith("$serverId:") }
                .mapNotNull { it.substringAfter(':').toIntOrNull() }
                .toSet()
        }
        return result
    }

    private companion object {
        val KEY_FAVORITES = stringSetPreferencesKey("favorites")
    }
}
