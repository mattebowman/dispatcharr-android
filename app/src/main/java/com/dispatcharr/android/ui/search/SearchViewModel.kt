package com.dispatcharr.android.ui.search

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.dispatcharr.android.data.local.FavoritesStore
import com.dispatcharr.android.data.model.Channel
import com.dispatcharr.android.data.remote.DispatcharrClient
import com.dispatcharr.android.data.remote.DispatcharrException
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

data class SearchUiState(
    val query: String = "",
    val results: List<Channel> = emptyList(),
    val searching: Boolean = false,
    val error: String? = null,
    val favoriteIds: Set<Int> = emptySet(),
)

/**
 * Channel search. Uses the server's effective-name filter
 * (GET /channels/channels/?name=…), debounced client-side.
 */
class SearchViewModel(
    private val clientProvider: suspend () -> DispatcharrClient?,
    private val favoritesStore: FavoritesStore,
    private val serverIdProvider: suspend () -> String?,
) : ViewModel() {

    private val _state = MutableStateFlow(SearchUiState())
    val state: StateFlow<SearchUiState> = _state.asStateFlow()

    private var searchJob: Job? = null

    init {
        viewModelScope.launch {
            serverIdProvider()?.let { id ->
                favoritesStore.favorites(id).collect { ids ->
                    _state.value = _state.value.copy(favoriteIds = ids)
                }
            }
        }
    }

    fun onQueryChange(query: String) {
        _state.value = _state.value.copy(query = query)
        searchJob?.cancel()
        if (query.isBlank()) {
            _state.value = _state.value.copy(results = emptyList(), error = null)
            return
        }
        searchJob = viewModelScope.launch {
            delay(350) // debounce
            runSearch(query)
        }
    }

    private fun runSearch(query: String) {
        viewModelScope.launch {
            _state.value = _state.value.copy(searching = true, error = null)
            try {
                val client = clientProvider()
                    ?: throw DispatcharrException("No server configured")
                val page = client.channels(page = 1, pageSize = 200, nameSearch = query)
                // Ignore stale results from a superseded query.
                if (_state.value.query == query) {
                    _state.value = _state.value.copy(results = page.results, searching = false)
                }
            } catch (e: Exception) {
                _state.value = _state.value.copy(
                    searching = false,
                    error = if (e is DispatcharrException) e.message ?: "Search failed"
                    else "Error: ${e.message}",
                )
            }
        }
    }

    fun toggleFavorite(channelId: Int) {
        viewModelScope.launch {
            serverIdProvider()?.let { id ->
                val updated = favoritesStore.toggle(id, channelId)
                _state.value = _state.value.copy(favoriteIds = updated)
            }
        }
    }
}
