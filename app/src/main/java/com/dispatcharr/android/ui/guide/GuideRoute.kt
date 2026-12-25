package com.dispatcharr.android.ui.guide

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.dispatcharr.android.data.model.GridProgram
import com.dispatcharr.android.ui.components.ErrorState
import com.dispatcharr.android.ui.components.LoadingState
import com.dispatcharr.android.ui.components.formatChannelNumber
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.time.Instant

private val timeFmt = DateTimeFormatter.ofPattern("HH:mm")
private val dayFmt = DateTimeFormatter.ofPattern("EEE, MMM d")

@Composable
fun GuideRoute(viewModel: GuideViewModel) {
    val state by viewModel.state.collectAsStateWithLifecycle()

    LaunchedEffect(Unit) { viewModel.load(LocalDate.now()) }

    Scaffold { padding ->
        Column(modifier = Modifier.fillMaxSize().padding(padding)) {
            Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                IconButton(onClick = { viewModel.shiftDay(-1) }) {
                    Icon(Icons.AutoMirrored.Filled.KeyboardArrowLeft, contentDescription = "Previous day")
                }
                Text(
                    text = state.day.format(dayFmt),
                    style = MaterialTheme.typography.titleMedium,
                )
                IconButton(onClick = { viewModel.shiftDay(1) }) {
                    Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = "Next day")
                }
            }
            HorizontalDivider()
            when {
                state.loading -> LoadingState()
                state.error != null -> ErrorState(state.error ?: "Error", onRetry = { viewModel.load(state.day) })
                state.rows.isEmpty() && state.channelsWithoutEpg.isEmpty() ->
                    ErrorState("No EPG data found for this day.", onRetry = { viewModel.load(state.day) })
                else -> LazyColumn(modifier = Modifier.fillMaxSize()) {
                    items(state.rows, key = { it.channel.id }) { row ->
                        GuideChannelBlock(viewModel, row.channel.name, row.channel.channel_number, row.programs)
                    }
                    if (state.channelsWithoutEpg.isNotEmpty()) {
                        item {
                            Text(
                                text = "${state.channelsWithoutEpg.size} channels have no EPG assigned " +
                                    "(they won't appear in the guide).",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(16.dp),
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun GuideChannelBlock(
    viewModel: GuideViewModel,
    channelName: String,
    channelNumber: Double?,
    programs: List<GridProgram>,
) {
    Column(modifier = Modifier.fillMaxWidth()) {
        Text(
            text = buildString {
                channelNumber?.let { append(formatChannelNumber(it)).append("  ") }
                append(channelName)
            },
            style = MaterialTheme.typography.titleSmall,
            color = MaterialTheme.colorScheme.primary,
            modifier = Modifier.padding(start = 16.dp, top = 12.dp, end = 16.dp, bottom = 4.dp),
        )
        programs.forEach { program ->
            ProgramRow(viewModel, program)
        }
        HorizontalDivider()
    }
}

@Composable
private fun ProgramRow(viewModel: GuideViewModel, program: GridProgram) {
    val nowAiring = viewModel.isAiringNow(program)
    val startText = runCatching {
        Instant.parse(program.start_time).atZone(java.time.ZoneId.systemDefault()).toLocalTime().format(timeFmt)
    }.getOrDefault("?")
    val endText = runCatching {
        Instant.parse(program.end_time).atZone(java.time.ZoneId.systemDefault()).toLocalTime().format(timeFmt)
    }.getOrDefault("")

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 4.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text(
            text = "$startText–$endText",
            style = MaterialTheme.typography.bodySmall,
            color = if (nowAiring) MaterialTheme.colorScheme.secondary
            else MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(top = 2.dp),
        )
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = program.title ?: "(untitled)",
                style = MaterialTheme.typography.bodyMedium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                color = if (nowAiring) MaterialTheme.colorScheme.secondary
                else MaterialTheme.colorScheme.onSurface,
            )
            program.description?.takeIf { it.isNotBlank() }?.let {
                Text(
                    text = it,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}
