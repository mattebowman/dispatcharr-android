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

/** One horizontally-scrollable row of channel tiles on the home screen. */
data class HomeSection(
    val group: ChannelGroup,
    val channels: List<Channel>,
    val loading: Boolean = true,
)

data class ChannelsUiState(
    val groups: List<ChannelGroup> = emptyList(),
    val homeSections: List<HomeSection> = emptyList(),
    val loadingHome: Boolean = false,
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
        loadGroups() // loads home sections after groups land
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
                // Hide groups the server reports as empty (channel_count == 0).
                // Groups without a count are kept — we can't judge them.
                val groups = client.channelGroups()
                    .filter { (it.channel_count ?: 1) > 0 }
                    .sortedBy { it.sort_order ?: Int.MAX_VALUE }
                _state.value = _state.value.copy(groups = groups, loadingGroups = false)
                loadHome(client, groups)
            } catch (e: Exception) {
                _state.value = _state.value.copy(loadingGroups = false, error = e.friendlyMessage())
            }
        }
    }

    fun selectGroup(groupId: Int?) {
        _state.value = _state.value.copy(selectedGroupId = groupId)
        if (groupId == null) loadHome() else loadChannels()
    }

    /** Home screen: first few channels of each group, row by row. */
    private suspend fun loadHome(client: DispatcharrClient, groups: List<ChannelGroup>) {
        _state.value = _state.value.copy(loadingHome = true)
        val sections = mutableListOf<HomeSection>()
        for (group in groups) {
            sections += HomeSection(group = group, channels = emptyList(), loading = true)
            _state.value = _state.value.copy(homeSections = sections.toList())
            val channels = runCatching {
                client.channels(page = 1, pageSize = 12, groupId = group.id).results
            }.getOrDefault(emptyList())
            val idx = sections.indexOfLast { it.group.id == group.id }
            if (idx >= 0) sections[idx] = HomeSection(group = group, channels = channels, loading = false)
            _state.value = _state.value.copy(homeSections = sections.toList())
        }
        _state.value = _state.value.copy(loadingHome = false)
    }

    fun loadHome() {
        viewModelScope.launch {
            _state.value = _state.value.copy(loadingHome = true, error = null)
            try {
                val client = clientProvider()
                    ?: throw DispatcharrException("No server configured")
                val groups = _state.value.groups.sortedBy { it.sort_order ?: Int.MAX_VALUE }
                loadHome(client, groups)
            } catch (e: Exception) {
                _state.value = _state.value.copy(loadingHome = false, error = e.friendlyMessage())
            }
        }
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
