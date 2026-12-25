package com.dispatcharr.android.ui.favorites

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.dispatcharr.android.data.local.FavoritesStore
import com.dispatcharr.android.data.local.ServerStore
import com.dispatcharr.android.data.model.Channel
import com.dispatcharr.android.data.remote.DispatcharrClient
import com.dispatcharr.android.data.remote.DispatcharrException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

data class FavoritesUiState(
    val favoriteChannels: List<Channel> = emptyList(),
    val favoriteIds: Set<Int> = emptySet(),
    val loading: Boolean = false,
    val error: String? = null,
)

/**
 * Favorites are stored locally as channel ids. To render names/numbers the
 * VM fetches the channel list from the server and filters — the server has
 * no per-user favorites endpoint in the API surface we target.
 */
class FavoritesViewModel(
    private val clientProvider: suspend () -> DispatcharrClient?,
    private val favoritesStore: FavoritesStore,
    private val serverStore: ServerStore,
) : ViewModel() {

    private val _state = MutableStateFlow(FavoritesUiState())
    val state: StateFlow<FavoritesUiState> = _state.asStateFlow()

    fun load() {
        viewModelScope.launch {
            _state.value = _state.value.copy(loading = true, error = null)
            try {
                val serverId = serverStore.currentActiveServerId()
                    ?: throw DispatcharrException("No server configured")
                val ids = favoritesStore.favorites(serverId).first()
                val client = clientProvider()
                    ?: throw DispatcharrException("No server configured")

                val matched = mutableListOf<Channel>()
                var page = 1
                while (matched.size < ids.size && page <= 50) {
                    val result = client.channels(page = page, pageSize = 1000)
                    matched += result.results.filter { ids.contains(it.id) }
                    if (result.results.size < 1000) break
                    page++
                }
                _state.value = _state.value.copy(
                    favoriteChannels = matched.sortedBy { it.channel_number ?: Double.MAX_VALUE },
                    favoriteIds = ids,
                    loading = false,
                )
            } catch (e: Exception) {
                _state.value = _state.value.copy(
                    loading = false,
                    error = if (e is DispatcharrException) e.message ?: "Failed"
                    else "Error: ${e.message}",
                )
            }
        }
    }

    fun toggleFavorite(channelId: Int) {
        viewModelScope.launch {
            serverStore.currentActiveServerId()?.let { id ->
                favoritesStore.toggle(id, channelId)
                load()
            }
        }
    }
}
