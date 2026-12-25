package com.dispatcharr.android.ui.channels

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.dispatcharr.android.data.local.FavoritesStore
import com.dispatcharr.android.data.model.Channel
import com.dispatcharr.android.data.model.ChannelGroup
import com.dispatcharr.android.data.model.Stream
import com.dispatcharr.android.data.remote.DispatcharrClient
import com.dispatcharr.android.data.remote.DispatcharrException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

data class ChannelsUiState(
    val groups: List<ChannelGroup> = emptyList(),
    val selectedGroupId: Int? = null,
    val channels: List<Channel> = emptyList(),
    val loadingGroups: Boolean = false,
    val loadingChannels: Boolean = false,
    val error: String? = null,
    val favoriteIds: Set<Int> = emptySet(),
    // Channel detail
    val detailChannel: Channel? = null,
    val detailStreams: List<Stream> = emptyList(),
    val loadingDetail: Boolean = false,
    val detailError: String? = null,
)

class ChannelsViewModel(
    private val clientProvider: suspend () -> DispatcharrClient?,
    private val favoritesStore: FavoritesStore,
    private val serverIdProvider: suspend () -> String?,
) : ViewModel() {

    private val _state = MutableStateFlow(ChannelsUiState())
    val state: StateFlow<ChannelsUiState> = _state.asStateFlow()

    init {
        loadGroups()
        viewModelScope.launch {
            serverIdProvider()?.let { id ->
                favoritesStore.favorites(id).collect { ids ->
                    _state.value = _state.value.copy(favoriteIds = ids)
                }
            }
        }
    }

    fun loadGroups() {
        viewModelScope.launch {
            _state.value = _state.value.copy(loadingGroups = true, error = null)
            try {
                val client = clientProvider()
                    ?: throw DispatcharrException("No server configured")
                val groups = client.channelGroups().sortedBy { it.sort_order ?: Int.MAX_VALUE }
                _state.value = _state.value.copy(groups = groups, loadingGroups = false)
            } catch (e: Exception) {
                _state.value = _state.value.copy(loadingGroups = false, error = e.friendlyMessage())
            }
        }
    }

    fun selectGroup(groupId: Int?) {
        _state.value = _state.value.copy(selectedGroupId = groupId)
        loadChannels()
    }

    fun loadChannels() {
        val groupId = _state.value.selectedGroupId
        viewModelScope.launch {
            _state.value = _state.value.copy(loadingChannels = true, error = null)
            try {
                val client = clientProvider()
                    ?: throw DispatcharrException("No server configured")
                val page = client.channels(page = 1, pageSize = 500, groupId = groupId)
                _state.value = _state.value.copy(channels = page.results, loadingChannels = false)
            } catch (e: Exception) {
                _state.value = _state.value.copy(loadingChannels = false, error = e.friendlyMessage())
            }
        }
    }

    fun openChannel(channel: Channel) {
        viewModelScope.launch {
            _state.value = _state.value.copy(
                detailChannel = channel,
                loadingDetail = true,
                detailError = null,
                detailStreams = emptyList(),
            )
            try {
                val client = clientProvider()
                    ?: throw DispatcharrException("No server configured")
                val streams = client.channelStreams(channel.id)
                _state.value = _state.value.copy(detailStreams = streams, loadingDetail = false)
            } catch (e: Exception) {
                _state.value = _state.value.copy(loadingDetail = false, detailError = e.friendlyMessage())
            }
        }
    }

    fun closeChannel() {
        _state.value = _state.value.copy(detailChannel = null, detailStreams = emptyList())
    }

    fun toggleFavorite(channelId: Int) {
        viewModelScope.launch {
            serverIdProvider()?.let { id ->
                val updated = favoritesStore.toggle(id, channelId)
                _state.value = _state.value.copy(favoriteIds = updated)
            }
        }
    }

    companion object {
        fun Throwable.friendlyMessage(): String = when (this) {
            is DispatcharrException -> when (statusCode) {
                401, 403 -> "Not authorized. Check the server's API key."
                else -> message ?: "Request failed."
            }
            else -> "Error: ${message ?: this.javaClass.simpleName}"
        }
    }
}
