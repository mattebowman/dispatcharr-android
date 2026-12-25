package com.dispatcharr.android.ui.favorites

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.dispatcharr.android.ui.components.ChannelRow
import com.dispatcharr.android.ui.components.ErrorState
import com.dispatcharr.android.ui.components.LoadingState

@Composable
fun FavoritesRoute(viewModel: FavoritesViewModel) {
    val state by viewModel.state.collectAsStateWithLifecycle()

    LaunchedEffect(Unit) { viewModel.load() }

    Scaffold { padding ->
        Box(modifier = Modifier.fillMaxSize().padding(padding)) {
            when {
                state.loading -> LoadingState()
                state.error != null -> ErrorState(state.error ?: "Error", onRetry = viewModel::load)
                state.favoriteChannels.isEmpty() -> Column(modifier = Modifier.fillMaxSize().padding(24.dp)) {
                    Text("No favorites yet.", style = androidx.compose.material3.MaterialTheme.typography.bodyLarge)
                    Text(
                        "Tap the star next to a channel to keep it here. Favorites are stored on this device.",
                        style = androidx.compose.material3.MaterialTheme.typography.bodySmall,
                        color = androidx.compose.material3.MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(top = 8.dp),
                    )
                }
                else -> LazyColumn(modifier = Modifier.fillMaxSize()) {
                    items(state.favoriteChannels, key = { it.id }) { channel ->
                        ChannelRow(
                            channel = channel,
                            isFavorite = true,
                            onClick = { /* deep-link into channels comes with a later increment */ },
                            onToggleFavorite = { viewModel.toggleFavorite(channel.id) },
                        )
                        HorizontalDivider()
                    }
                }
            }
        }
    }
}
