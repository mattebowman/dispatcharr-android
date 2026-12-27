package com.dispatcharr.android.ui.servers

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.dispatcharr.android.data.local.ServerStore
import com.dispatcharr.android.data.model.AuthMode
import com.dispatcharr.android.data.model.ServerProfile
import com.dispatcharr.android.data.remote.DispatcharrException
import com.dispatcharr.android.data.remote.SessionManager
import com.dispatcharr.android.data.remote.describeNetworkError
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

data class ServerUiState(
    val servers: List<ServerProfile> = emptyList(),
    val activeServerId: String? = null,
    val connecting: Boolean = false,
    val error: String? = null,
    val connectedVersion: String? = null,
)

class ServersViewModel(
    private val sessionManager: SessionManager,
    private val serverStore: ServerStore,
) : ViewModel() {

    private val _state = MutableStateFlow(ServerUiState())
    val state: StateFlow<ServerUiState> = _state.asStateFlow()

    init {
        refresh()
    }

    fun refresh() {
        viewModelScope.launch {
            kotlinx.coroutines.flow.combine(
                serverStore.servers,
                serverStore.activeServerId,
            ) { servers, active -> servers to active }
                .collect { (servers, active) ->
                    _state.value = _state.value.copy(
                        servers = servers,
                        activeServerId = active ?: servers.firstOrNull()?.id,
                    )
                }
        }
    }

    fun connect(
        name: String,
        baseUrl: String,
        authMode: AuthMode,
        apiKey: String?,
        username: String?,
        password: String?,
        onDone: () -> Unit = {},
    ) {
        viewModelScope.launch {
            _state.value = _state.value.copy(connecting = true, error = null, connectedVersion = null)
            try {
                val version = sessionManager.connectAndSave(
                    name = name,
                    baseUrl = baseUrl,
                    authMode = authMode,
                    apiKey = apiKey,
                    username = username,
                    password = password,
                )
                _state.value = _state.value.copy(connecting = false, connectedVersion = version.trim())
                onDone()
            } catch (e: DispatcharrException) {
                _state.value = _state.value.copy(
                    connecting = false,
                    error = when (e.statusCode) {
                        401, 403 -> "Authentication failed. Check your API key or password."
                        else -> e.message ?: "Could not connect to server."
                    },
                )
            } catch (e: Exception) {
                _state.value = _state.value.copy(
                    connecting = false,
                    error = describeNetworkError(e),
                )
            }
        }
    }

    fun select(serverId: String) {
        viewModelScope.launch { serverStore.setActive(serverId) }
    }

    fun remove(serverId: String) {
        viewModelScope.launch { serverStore.remove(serverId) }
    }
}
