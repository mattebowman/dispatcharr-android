package com.dispatcharr.android.ui.guide

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.dispatcharr.android.data.model.Channel
import com.dispatcharr.android.data.model.EpgData
import com.dispatcharr.android.data.model.GridProgram
import com.dispatcharr.android.data.remote.DispatcharrClient
import com.dispatcharr.android.data.remote.DispatcharrException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import java.time.Duration
import java.time.Instant
import java.time.OffsetDateTime
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter

/**
 * Guide state: programs for one selected day, grouped per channel via the
 * tvg_id ↔ epg_data mapping (grid rows carry tvg_id, not channel ids).
 */
data class GuideUiState(
    val day: LocalDate = LocalDate.now(),
    val loading: Boolean = false,
    val error: String? = null,
    val rows: List<GuideRow> = emptyList(),
    val channelsWithoutEpg: List<Channel> = emptyList(),
)

data class GuideRow(
    val channel: Channel,
    val programs: List<GridProgram>,
)

class GuideViewModel(
    private val clientProvider: suspend () -> DispatcharrClient?,
) : ViewModel() {

    private val _state = MutableStateFlow(GuideUiState())
    val state: StateFlow<GuideUiState> = _state.asStateFlow()

    private val isoFormatter = DateTimeFormatter.ISO_INSTANT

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

                // Channels with an EPG assignment, in channel_number order.
                val programs = client.epgGrid(isoFormatter.format(start), isoFormatter.format(end))
                val byTvg: Map<String, List<GridProgram>> = programs
                    .mapNotNull { p -> p.tvg_id?.takeIf { it.isNotBlank() }?.let { it to p } }
                    .groupBy(keySelector = { it.first }, valueTransform = { it.second })
                    .mapValues { (_, v) -> v.sortedBy { it.start_time } }

                // Pull the channel list once (pagination disabled server-side when
                // no page params are sent, but we page to be safe).
                val channels = mutableListOf<Channel>()
                var page = 1
                while (true) {
                    val result = client.channels(page = page, pageSize = 1000)
                    channels += result.results
                    if (result.results.size < 1000) break
                    page++
                    if (page > 50) break // safety valve
                }

                val rows = channels
                    .filter { it.epgDataId != null }
                    .mapNotNull { channel ->
                        val epg = channel.epgDataId?.let { id -> tvgToEpg.entries.firstOrNull { it.value.id == id } }
                        val tvgId = epg?.key
                        val list = tvgId?.let { byTvg[it] }.orEmpty()
                        if (list.isNotEmpty()) GuideRow(channel = channel, programs = list) else null
                    }
                    .sortedBy { it.channel.channel_number ?: Double.MAX_VALUE }

                val withoutEpg = channels.filter { it.epgDataId == null }
                    .sortedBy { it.channel_number ?: Double.MAX_VALUE }

                _state.value = _state.value.copy(
                    rows = rows,
                    channelsWithoutEpg = withoutEpg,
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

    fun shiftDay(days: Long) {
        load(_state.value.day.plusDays(days))
    }

    /** Human-readable "now" marker for a program, or null when outside today. */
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
        return if (minutes in 1..60*24) "${minutes} min" else ""
    }

    /** Parses server timestamps in either 'Z' (UTC) or ±HH:MM offset form. */
    private fun parseInstant(value: String): Instant? = runCatching {
        OffsetDateTime.parse(value).toInstant()
    }.recoverCatching { Instant.parse(value) }.getOrNull()
}
