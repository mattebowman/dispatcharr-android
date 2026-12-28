package com.dispatcharr.android.ui.channels

import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.dispatcharr.android.data.model.Channel
import com.dispatcharr.android.data.model.Stream
import com.dispatcharr.android.ui.components.ChannelRow
import com.dispatcharr.android.ui.components.ErrorState
import com.dispatcharr.android.ui.components.LoadingState
import com.dispatcharr.android.ui.components.PlayerHandoff
import com.dispatcharr.android.ui.components.ChannelTile

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ChannelsRoute(
    viewModel: ChannelsViewModel,
    /** Opens the in-app player for a chosen stream; provided by navigation. */
    onPlayStream: (Channel, Stream) -> Unit = { _, _ -> },
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val context = LocalContext.current

    Scaffold { padding ->
        Box(modifier = Modifier.fillMaxSize().padding(padding)) {
            when {
                state.error != null && state.groups.isEmpty() -> ErrorState(
                    message = noServerOrError(state.error!!),
                    onRetry = viewModel::loadGroups,
                )
                state.loadingGroups -> LoadingState()
                state.selectedGroupId == null -> HomeRows(
                    state = state,
                    onSeeAll = { viewModel.selectGroup(it) },
                    onOpenChannel = { viewModel.openChannel(it) },
                )
                else -> Column(modifier = Modifier.fillMaxSize()) {
                    // Category detail header with back navigation.
                    val group = state.groups.firstOrNull { it.id == state.selectedGroupId }
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 4.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        IconButton(onClick = { viewModel.selectGroup(null) }) {
                            Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back to categories")
                        }
                        Text(
                            text = group?.name ?: "Channels",
                            style = MaterialTheme.typography.titleMedium,
                            modifier = Modifier.padding(start = 4.dp),
                        )
                    }
                    HorizontalDivider()
                    when {
                        state.loadingChannels -> LoadingState()
                        state.error != null -> ErrorState(state.error ?: "Error", onRetry = viewModel::loadChannels)
                        state.channels.isEmpty() -> Text(
                            text = "No channels in this category.",
                            modifier = Modifier.padding(16.dp),
                        )
                        else -> LazyColumn(modifier = Modifier.fillMaxSize()) {
                            items(state.channels, key = { it.id }) { channel ->
                                ChannelRow(
                                    channel = channel,
                                    isFavorite = state.favoriteIds.contains(channel.id),
                                    onClick = { viewModel.openChannel(channel) },
                                    onToggleFavorite = { viewModel.toggleFavorite(channel.id) },
                                )
                                HorizontalDivider()
                            }
                        }
                    }
                }
            }
        }
    }

    state.detailChannel?.let { channel ->
        ChannelDetailSheet(
            channel = channel,
            streams = state.detailStreams,
            loading = state.loadingDetail,
            error = state.detailError,
            isFavorite = state.favoriteIds.contains(channel.id),
            onToggleFavorite = { viewModel.toggleFavorite(channel.id) },
            onPlay = { stream ->
                // In-app player (ExoPlayer with client-side buffering).
                onPlayStream(channel, stream)
            },
            onPlayExternal = { stream -> PlayerHandoff.openStream(context, stream) },
            onDismiss = viewModel::closeChannel,
        )
    }
}

/** Friendlier message when the failure is simply "no server configured yet". */
private fun noServerOrError(error: String): String =
    if (error.contains("No server", ignoreCase = true)) {
        "No server configured yet. Add one in the Settings tab."
    } else {
        error
    }

@Composable
private fun GroupRow(name: String, count: Int?, onClick: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(text = name, style = MaterialTheme.typography.titleMedium)
            count?.let {
                Text(
                    text = "$it channels",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ChannelDetailSheet(
    channel: Channel,
    streams: List<Stream>,
    loading: Boolean,
    error: String?,
    isFavorite: Boolean,
    onToggleFavorite: () -> Unit,
    onPlay: (Stream) -> Unit,
    onPlayExternal: (Stream) -> Unit,
    onDismiss: () -> Unit,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = sheetState) {
        Column(modifier = Modifier.fillMaxWidth().padding(bottom = 32.dp)) {
            Text(
                text = channel.name,
                style = MaterialTheme.typography.headlineSmall,
                modifier = Modifier.padding(horizontal = 16.dp),
            )
            Text(
                text = "Choose a stream to open in your player",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 12.dp),
            )
            when {
                loading -> Row(modifier = Modifier.fillMaxWidth().padding(24.dp)) {
                    CircularProgressIndicator()
                }
                error != null -> Text(
                    text = error,
                    color = MaterialTheme.colorScheme.error,
                    modifier = Modifier.padding(16.dp),
                )
                streams.isEmpty() -> Text(
                    text = "No streams attached to this channel.",
                    modifier = Modifier.padding(16.dp),
                )
                else -> streams.forEach { stream ->
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(stream.name ?: "Stream #${stream.id}")
                            stream.url?.let {
                                Text(
                                    text = it,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Button(onClick = { onPlay(stream) }) { Text("Play") }
                            OutlinedButton(onClick = { onPlayExternal(stream) }) {
                                Text("External")
                            }
                        }
                    }
                }
            }
            OutlinedButton(
                onClick = onToggleFavorite,
                modifier = Modifier.fillMaxWidth().padding(16.dp),
            ) {
                Text(if (isFavorite) "Remove from favorites" else "Add to favorites")
            }
        }
    }
}

/**
 * Home screen: one horizontally-scrollable row of channel tiles per category,
 * each headed with the category name and count, plus a "See all" card opening
 * the full category list (iMPlayer browsing style).
 */
@Composable
private fun HomeRows(
    state: com.dispatcharr.android.ui.channels.ChannelsUiState,
    onSeeAll: (Int) -> Unit,
    onOpenChannel: (Channel) -> Unit,
) {
    if (state.loadingHome && state.homeSections.isEmpty()) {
        LoadingState()
        return
    }
    LazyColumn(modifier = Modifier.fillMaxSize()) {
        items(state.homeSections, key = { it.group.id }) { section ->
            Column(modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp)) {
                Text(
                    text = buildString {
                        append(section.group.name)
                        section.group.channel_count?.let { append(" ($it)") }
                    },
                    style = MaterialTheme.typography.titleMedium,
                    modifier = Modifier.padding(horizontal = 16.dp),
                )
                Spacer(modifier = Modifier.height(8.dp))
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState())
                        .padding(horizontal = 16.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    if (section.loading) {
                        CircularProgressIndicator(
                            modifier = Modifier.height(140.dp).width(48.dp).padding(16.dp),
                        )
                    }
                    section.channels.forEach { channel ->
                        ChannelTile(channel = channel, onClick = { onOpenChannel(channel) })
                    }
                    val total = section.group.channel_count ?: 0
                    if (total > section.channels.size) {
                        SeeAllCard(count = total, onClick = { onSeeAll(section.group.id) })
                    }
                }
                Spacer(modifier = Modifier.height(4.dp))
            }
        }
    }
}

@Composable
private fun SeeAllCard(count: Int, onClick: () -> Unit) {
    Column(
        modifier = Modifier
            .width(112.dp)
            .clickable(onClick = onClick),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(1f)
                .clip(RoundedCornerShape(10.dp))
                .background(MaterialTheme.colorScheme.surfaceVariant),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text = "See all ($count)",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = androidx.compose.ui.text.style.TextAlign.Center,
            )
        }
    }
}
