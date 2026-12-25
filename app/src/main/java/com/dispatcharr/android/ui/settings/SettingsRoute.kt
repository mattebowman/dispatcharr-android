package com.dispatcharr.android.ui.settings

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.dispatcharr.android.ui.servers.ServerForm
import com.dispatcharr.android.ui.servers.ServerListCard
import com.dispatcharr.android.ui.servers.ServersViewModel

@Composable
fun SettingsRoute(viewModel: ServersViewModel, onConnected: () -> Unit) {
    val state by viewModel.state.collectAsStateWithLifecycle()

    Scaffold { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .verticalScroll(rememberScrollState()),
        ) {
            Text(
                "Servers",
                style = MaterialTheme.typography.headlineSmall,
                modifier = Modifier.padding(16.dp),
            )
            state.servers.forEach { profile ->
                ServerListCard(
                    profile = profile,
                    isActive = profile.id == state.activeServerId,
                    onSelect = { viewModel.select(profile.id) },
                    onRemove = { viewModel.remove(profile.id) },
                )
            }
            HorizontalDivider(modifier = Modifier.padding(vertical = 8.dp))
            ServerForm(
                onConnect = { name, baseUrl, authMode, apiKey, username, password ->
                    viewModel.connect(name, baseUrl, authMode, apiKey, username, password, onDone = onConnected)
                },
                connecting = state.connecting,
                error = state.error,
            )
            Text(
                "Dispatcharr Android — an open-source client for self-hosted Dispatcharr servers.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(16.dp),
            )
        }
    }
}
