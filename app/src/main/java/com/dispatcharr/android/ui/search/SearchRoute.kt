package com.dispatcharr.android.ui.search

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.dispatcharr.android.ui.components.ChannelRow
import com.dispatcharr.android.ui.components.ErrorState

@Composable
fun SearchRoute(viewModel: SearchViewModel) {
    val state by viewModel.state.collectAsStateWithLifecycle()

    Scaffold { padding ->
        Column(modifier = Modifier.fillMaxSize().padding(padding)) {
            OutlinedTextField(
                value = state.query,
                onValueChange = viewModel::onQueryChange,
                label = { Text("Search channels") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth().padding(16.dp),
            )
            when {
                state.error != null -> ErrorState(state.error ?: "Error")
                state.query.isBlank() -> Box(modifier = Modifier.fillMaxSize())
                state.searching -> Box(
                    modifier = Modifier.fillMaxSize(),
                ) {
                    CircularProgressIndicator(modifier = Modifier.padding(16.dp))
                }
                state.results.isEmpty() -> Text(
                    text = "No channels match \"${state.query}\".",
                    modifier = Modifier.padding(16.dp),
                )
                else -> LazyColumn(modifier = Modifier.fillMaxSize()) {
                    items(state.results, key = { it.id }) { channel ->
                        ChannelRow(
                            channel = channel,
                            isFavorite = state.favoriteIds.contains(channel.id),
                            onClick = { /* detail hand-off arrives with the channels increment */ },
                            onToggleFavorite = { viewModel.toggleFavorite(channel.id) },
                        )
                        HorizontalDivider()
                    }
                }
            }
        }
    }
}
