package com.dispatcharr.android.ui.guide

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.dispatcharr.android.data.local.FavoritesStore
import com.dispatcharr.android.data.model.Channel
import com.dispatcharr.android.data.model.EpgData
import com.dispatcharr.android.data.model.GridProgram
import com.dispatcharr.android.data.model.Stream
import com.dispatcharr.android.data.remote.DispatcharrClient
import com.dispatcharr.android.data.remote.DispatcharrException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.OffsetDateTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter

/**
 * Guide state: one day of programs grouped per channel via the tvg_id <->
 * epg_data mapping, plus grid-selection state (selected channel/program)
 * used by the TiviMate-style layout's detail header.
 */
data class GuideUiState(
    val day: LocalDate = LocalDate.now(),
    val loading: Boolean = false,
    val error: String? = null,
    val rows: List<GuideRow> = emptyList(),
    val channelsWithoutEpg: Int = 0,
    val selectedChannelId: Int? = null,
    val selectedProgramId: String? = null,
    val favoriteIds: Set<Int> = emptySet(),
)

data class GuideRow(
    val channel: Channel,
    val programs: List<GridProgram>,
)

class GuideViewModel(
    private val clientProvider: suspend () -> DispatcharrClient?,
    private val favoritesStore: FavoritesStore,
    private val serverIdProvider: suspend () -> String?,
) : ViewModel() {

    private val _state = MutableStateFlow(GuideUiState())
    val state: StateFlow<GuideUiState> = _state.asStateFlow()

    private val isoFormatter = DateTimeFormatter.ISO_INSTANT

    init {
        viewModelScope.launch {
            serverIdProvider()?.let { id ->
                favoritesStore.favorites(id).collect { ids ->
                    _state.value = _state.value.copy(favoriteIds = ids)
                }
            }
        }
    }

    fun load(day: LocalDate) {
        _state.value = _state.value.copy(day = day, loading = true, error = null)
        viewModelScope.launch {
            try {
                val client = clientProvider()
                    ?: throw DispatcharrException("No server configured")
                val zone = ZoneId.systemDefault()
                val start = day.atStartOfDay(zone).toInstant()
                val end = day.plusDays(1).atStartOfDay(zone).toInstant()

                val epgRows = client.epgData()
                val tvgToEpg: Map<String, EpgData> = epgRows
                    .mapNotNull { e -> e.tvg_id?.takeIf { it.isNotBlank() }?.let { it to e } }
                    .toMap()

                val programs = client.epgGrid(isoFormatter.format(start), isoFormatter.format(end))
                val byTvg: Map<String, List<GridProgram>> = programs
                    .mapNotNull { p -> p.tvg_id?.takeIf { it.isNotBlank() }?.let { it to p } }
                    .groupBy(keySelector = { it.first }, valueTransform = { it.second })
                    .mapValues { (_, v) -> v.sortedBy { it.start_time } }

                val channels = mutableListOf<Channel>()
                var page = 1
                while (true) {
                    val result = client.channels(page = page, pageSize = 1000)
                    channels += result.results
                    if (result.results.size < 1000) break
                    page++
                    if (page > 50) break
                }

                val rows = channels
                    .filter { it.epgDataId != null }
                    .mapNotNull { channel ->
                        val epg = channel.epgDataId?.let { id -> tvgToEpg.entries.firstOrNull { it.value.id == id } }
                        val list = epg?.key?.let { byTvg[it] }.orEmpty()
                        if (list.isNotEmpty()) GuideRow(channel = channel, programs = list) else null
                    }
                    .sortedBy { it.channel.channel_number ?: Double.MAX_VALUE }

                _state.value = _state.value.copy(
                    rows = rows,
                    channelsWithoutEpg = channels.count { it.epgDataId == null },
                    loading = false,
                )
            } catch (e: Exception) {
                _state.value = _state.value.copy(
                    loading = false,
                    error = when (e) {
                        is DispatcharrException -> e.message ?: "Request failed"
                        else -> "Error: ${e.message}"
                    },
                )
            }
        }
    }

    fun shiftDay(days: Long) = load(_state.value.day.plusDays(days))

    fun selectChannel(channelId: Int?) {
        _state.value = _state.value.copy(selectedChannelId = channelId, selectedProgramId = null)
    }

    fun selectProgram(programId: String?, channelId: Int?) {
        _state.value = _state.value.copy(
            selectedProgramId = programId,
            selectedChannelId = channelId,
        )
    }

    fun toggleFavorite(channelId: Int) {
        viewModelScope.launch {
            serverIdProvider()?.let { id ->
                val updated = favoritesStore.toggle(id, channelId)
                _state.value = _state.value.copy(favoriteIds = updated)
            }
        }
    }

    fun isFavorite(channelId: Int) = _state.value.favoriteIds.contains(channelId)

    /** First playable stream for a channel, or an error message. */
    suspend fun firstStream(channelId: Int): Result<Stream> {
        val client = clientProvider() ?: return Result.failure(DispatcharrException("No server configured"))
        return runCatching {
            client.channelStreams(channelId).firstOrNull { !it.url.isNullOrBlank() }
                ?: throw DispatcharrException("No playable stream for this channel")
        }
    }

    fun isAiringNow(program: GridProgram): Boolean {
        val now = Instant.now()
        val start = parseInstant(program.start_time) ?: return false
        val end = parseInstant(program.end_time) ?: return false
        return now >= start && now < end
    }

    fun duration(program: GridProgram): String {
        val start = parseInstant(program.start_time) ?: return ""
        val end = parseInstant(program.end_time) ?: return ""
        val minutes = Duration.between(start, end).toMinutes()
        return if (minutes in 1..60 * 24) "${minutes} min" else ""
    }

    /** Program start as local time, or null. */
    fun localStart(program: GridProgram): Instant? = parseInstant(program.start_time)

    private fun parseInstant(value: String): Instant? = runCatching {
        OffsetDateTime.parse(value).toInstant()
    }.recoverCatching { Instant.parse(value) }.getOrNull()
}
