package com.dispatcharr.android.data.model

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

/**
 * Wire models for the Dispatcharr REST API.
 *
 * Field sets verified against dispatcharr v0.35.x serializers
 * (apps/channels/serializers.py, apps/epg/serializers.py). Unknown fields
 * are ignored by the shared Json config, so server upgrades do not break
 * parsing.
 */

// ---- Auth ----------------------------------------------------------------

@Serializable
data class TokenRequest(val username: String, val password: String)

@Serializable
data class TokenResponse(
    val access: String,
    @SerialName("refresh") val refresh: String? = null,
)

// ---- Server profiles ------------------------------------------------------

enum class AuthMode { API_KEY, PASSWORD }

/**
 * A configured Dispatcharr server. Stored locally (DataStore). Password logins
 * exchange credentials for a JWT at login time; only the resulting tokens are
 * persisted (never the password).
 */
@Serializable
data class ServerProfile(
    val id: String,
    val name: String,
    val baseUrl: String,
    val authMode: AuthMode,
    val apiKey: String? = null,
    val username: String? = null,
    val accessToken: String? = null,
    val refreshToken: String? = null,
) {
    fun normalizedBaseUrl(): String = baseUrl.trim().trimEnd('/')
}

// ---- Channels ------------------------------------------------------------

@Serializable
data class ChannelGroup(
    val id: Int,
    val name: String,
    val sort_order: Int? = null,
    val channel_count: Int? = null,
)

@Serializable
data class Channel(
    val id: Int,
    val name: String,
    val channel_number: Double? = null,
    @SerialName("channel_group") val channelGroup: Int? = null,
    @SerialName("channel_group_name") val channelGroupName: String? = null,
    @SerialName("epg_data_id") val epgDataId: Int? = null,
    val uuid: String? = null,
    @SerialName("logo_id") val logoId: Int? = null,
    @SerialName("logo_url") val logoUrl: String? = null,
)

/** One page of the paginated channels endpoint. */
@Serializable
data class Page<T>(
    val count: Int,
    val next: String? = null,
    val previous: String? = null,
    val results: List<T> = emptyList(),
)

@Serializable
data class Stream(
    val id: Int,
    val name: String? = null,
    val url: String? = null,
    @SerialName("is_stale") val isStale: Boolean? = null,
    @SerialName("current_viewers") val currentViewers: Int? = null,
    @SerialName("is_radio") val isRadio: Boolean? = null,
)

// ---- EPG -----------------------------------------------------------------

/** Program row from GET /api/epg/grid/. Rows carry tvg_id, not channel id. */
@Serializable
data class GridProgram(
    // Server sends integer ids; tolerate both number and string forms.
    @Serializable(with = NumberOrStringSerializer::class)
    val id: String,
    val start_time: String,
    val end_time: String,
    val title: String? = null,
    val sub_title: String? = null,
    val description: String? = null,
    val tvg_id: String? = null,
    val season: Int? = null,
    val episode: Int? = null,
    val is_new: Boolean = false,
    val is_live: Boolean = false,
    val is_premiere: Boolean = false,
    val is_finale: Boolean = false,
)

@Serializable
data class GridResponse(val data: List<GridProgram> = emptyList())

@Serializable
data class EpgData(
    val id: Int,
    val tvg_id: String? = null,
    val name: String? = null,
    val icon_url: String? = null,
)
