package com.dispatcharr.android.ui.player

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.dispatcharr.android.data.remote.DispatcharrClient
import com.dispatcharr.android.data.remote.DispatcharrException
import com.dispatcharr.android.data.remote.describeNetworkError
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.time.Duration
import java.time.Instant
import java.time.ZoneOffset
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter

/** One recording action result shown to the user. */
data class RecordMessage(val text: String, val isError: Boolean = false)

data class PlayerUiState(
    val channelId: Int? = null,
    val channelName: String = "",
    val streamUrl: String = "",
    val recordingStarting: Boolean = false,
    val message: RecordMessage? = null,
)

/**
 * Drives the in-app player screen: identity of what is playing plus the
 * record-to-server actions (start a DVR recording of a fixed duration, or
 * stop an in-progress one). Playback itself is owned by ExoPlayer inside
 * the composable — the ViewModel never touches the player instance.
 */
class PlayerViewModel(
    private val clientProvider: suspend () -> DispatcharrClient?,
) : ViewModel() {

    private val _state = MutableStateFlow(PlayerUiState())
    val state: StateFlow<PlayerUiState> = _state.asStateFlow()

    fun configure(channelId: Int?, channelName: String, streamUrl: String) {
        _state.update {
            it.copy(
                channelId = channelId,
                channelName = channelName,
                streamUrl = streamUrl,
                recordingStarting = false,
                message = null,
            )
        }
    }

    fun dismissMessage() = _state.update { it.copy(message = null) }

    /** Start a server-side recording of [minutes] length from now. */
    fun startRecording(minutes: Int) {
        val channelId = _state.value.channelId ?: return
        _state.update { it.copy(recordingStarting = true, message = null) }
        viewModelScope.launch {
            val client = clientProvider() ?: return@launch
            val now = ZonedDateTime.now(ZoneOffset.UTC)
            val end = now.plus(Duration.ofMinutes(minutes.toLong()))
            val fmt = DateTimeFormatter.ofPattern("yyyy-MM-dd'T'HH:mm:ss'Z'")
            try {
                client.createRecording(channelId, Instant.parse(now.format(fmt)), Instant.parse(end.format(fmt)))
                _state.update {
                    it.copy(
                        recordingStarting = false,
                        message = RecordMessage("Recording started — $minutes min. Stop it from the web UI or here."),
                    )
                }
            } catch (e: DispatcharrException) {
                val friendly = when (e.statusCode) {
                    404 -> "Your server doesn't support recordings (needs Dispatcharr 0.33+)."
                    403 -> "Not allowed to record on this server."
                    else -> e.message ?: "Recording failed."
                }
                _state.update { it.copy(recordingStarting = false, message = RecordMessage(friendly, isError = true)) }
            } catch (e: Exception) {
                _state.update {
                    it.copy(recordingStarting = false, message = RecordMessage(describeNetworkError(e), true))
                }
            }
        }
    }
}