package com.dispatcharr.android.ui.guide

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.outlined.StarOutline
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.rememberCoroutineScope
import kotlinx.coroutines.launch
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil.compose.AsyncImage
import com.dispatcharr.android.data.model.Channel
import com.dispatcharr.android.data.model.GridProgram
import com.dispatcharr.android.data.model.Stream
import com.dispatcharr.android.ui.components.ErrorState
import com.dispatcharr.android.ui.components.LoadingState
import com.dispatcharr.android.ui.components.formatChannelNumber
import com.dispatcharr.android.ui.theme.TiviBlue
import com.dispatcharr.android.ui.theme.TiviBlueBright
import com.dispatcharr.android.ui.theme.SurfaceHigh
import com.dispatcharr.android.ui.theme.SurfaceRow
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter

/** Grid geometry: 1 hour of timeline == 240 dp; rows are fixed height. */
private val HourWidth = 240.dp
private val RowHeight = 64.dp
private val ChannelCol = 132.dp
private val LiveRed = Color(0xFFE5484D)

private val timeFmt = DateTimeFormatter.ofPattern("h:mm a")
private val dayFmt = DateTimeFormatter.ofPattern("EEE, MMM d")

@Composable
fun GuideRoute(
    viewModel: GuideViewModel,
    onPlayStream: (Channel, Stream) -> Unit = { _, _ -> },
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val hScroll = rememberScrollState()

    LaunchedEffect(Unit) { viewModel.load(LocalDate.now()) }

    // Jump to "now" once today's data lands. Rows render lazily, so the
    // scroll container may not be laid out when the data arrives — an early
    // scrollTo() is silently clamped to 0. Wait for a laid-out container
    // (a row or the timeline), then position on the current time.
    val rows = state.rows
    LaunchedEffect(rows, state.day) {
        if (rows.isNotEmpty() && state.day == LocalDate.now()) {
            val nowHour = java.time.LocalTime.now().let { it.hour + it.minute / 60.0 }
            val target = (nowHour * HourWidth.value).toInt()
            repeat(240) {
                androidx.compose.runtime.withFrameNanos { }
                if (hScroll.maxValue > 0) {
                    hScroll.scrollTo(target)
                    // Re-assert on the next frame in case a late-attaching
                    // container re-clamps the shared scroll state to 0.
                    androidx.compose.runtime.withFrameNanos { }
                    hScroll.scrollTo(target)
                    return@LaunchedEffect
                }
            }
        }
    }

    Column(modifier = Modifier.fillMaxSize()) {
        DateHeader(state.day, onPrev = { viewModel.shiftDay(-1) }, onNext = { viewModel.shiftDay(1) })

        val selected = findSelected(rows, state.selectedChannelId, state.selectedProgramId)
        if (selected != null) {
            SelectedProgramHeader(
                channel = selected.channel,
                program = selected.program,
                viewModel = viewModel,
                onWatch = { stream -> onPlayStream(selected.channel, stream) },
            )
        }

        when {
            state.loading -> LoadingState()
            state.error != null -> ErrorState(state.error ?: "Error", onRetry = { viewModel.load(state.day) })
            rows.isEmpty() -> ErrorState(
                "No EPG data found for this day.",
                onRetry = { viewModel.load(state.day) },
            )
            else -> {
                TimelineHeader(hScroll)
                LazyColumn(modifier = Modifier.fillMaxSize()) {
                    items(rows, key = { it.channel.id }) { row ->
                        GuideGridRow(
                            row = row,
                            day = state.day,
                            hScroll = hScroll,
                            isSelectedChannel = row.channel.id == state.selectedChannelId,
                            selectedProgramId = state.selectedProgramId,
                            onSelectProgram = { program ->
                                if (state.selectedProgramId == program.id) {
                                    viewModel.selectProgram(null, row.channel.id)
                                } else {
                                    viewModel.selectProgram(program.id, row.channel.id)
                                }
                            },
                        )
                    }
                }
            }
        }
    }
}

private data class Selected(val channel: Channel, val program: GridProgram)

private fun findSelected(
    rows: List<GuideRow>,
    channelId: Int?,
    programId: String?,
): Selected? {
    if (channelId == null || programId == null) return null
    val row = rows.firstOrNull { it.channel.id == channelId } ?: return null
    val program = row.programs.firstOrNull { it.id == programId } ?: return null
    return Selected(row.channel, program)
}

@Composable
private fun DateHeader(day: LocalDate, onPrev: () -> Unit, onNext: () -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        IconButton(onClick = onPrev) {
            Icon(Icons.AutoMirrored.Filled.KeyboardArrowLeft, contentDescription = "Previous day")
        }
        Text(text = day.format(dayFmt), style = MaterialTheme.typography.titleMedium)
        IconButton(onClick = onNext) {
            Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = "Next day")
        }
    }
}

/** Hour ruler; shares the grid's horizontal scroll state so it stays in sync. */
@Composable
private fun TimelineHeader(hScroll: androidx.compose.foundation.ScrollState) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(28.dp)
            .background(MaterialTheme.colorScheme.surface)
            .horizontalScroll(hScroll),
    ) {
        Row(modifier = Modifier.width(HourWidth * 24)) {
            for (h in 0 until 24) {
                val label = when {
                    h == 0 -> "12 AM"
                    h < 12 -> "$h AM"
                    h == 12 -> "12 PM"
                    else -> "${h - 12} PM"
                }
                Text(
                    text = label,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.width(HourWidth).padding(start = 4.dp, top = 6.dp),
                )
            }
        }
    }
}

/** One channel: fixed logo/name cell + horizontally scrollable program track. */
@Composable
private fun GuideGridRow(
    row: GuideRow,
    day: LocalDate,
    hScroll: androidx.compose.foundation.ScrollState,
    isSelectedChannel: Boolean,
    selectedProgramId: String?,
    onSelectProgram: (GridProgram) -> Unit,
) {
    val zone = ZoneId.systemDefault()
    var cursor = day.atStartOfDay(zone).toInstant()
    Row(modifier = Modifier.fillMaxWidth().height(RowHeight)) {
        ChannelCell(row.channel, isSelectedChannel)
        Box(modifier = Modifier.fillMaxSize().horizontalScroll(hScroll)) {
            Row {
                for (p in row.programs) {
                    val start = parseInstant(p.start_time)
                    val end = parseInstant(p.end_time)
                    if (start != null) {
                        val gap = java.time.Duration.between(cursor, start).toMinutes()
                        if (gap > 0) {
                            Spacer(modifier = Modifier.width((gap / 60.0 * HourWidth.value).dp))
                        }
                        val minutes = if (end != null) {
                            java.time.Duration.between(start, end).toMinutes().coerceIn(15, 60 * 24).toLong()
                        } else 60L
                        ProgramBlock(
                            program = p,
                            widthDp = (minutes / 60.0 * HourWidth.value).dp,
                            airing = airingBetween(start, end),
                            selected = p.id == selectedProgramId,
                            onClick = { onSelectProgram(p) },
                        )
                        cursor = end ?: start
                    }
                }
            }
        }
    }
}

private fun airingBetween(start: Instant?, end: Instant?): Boolean {
    if (start == null || end == null) return false
    val now = Instant.now()
    return now >= start && now < end
}

/** Fixed left cell: channel number + logo + name (iMPlayer/TiviMate style). */
@Composable
private fun ChannelCell(channel: Channel, selected: Boolean) {
    Row(
        modifier = Modifier
            .width(ChannelCol)
            .fillMaxSize()
            .background(if (selected) SurfaceHigh else SurfaceRow)
            .padding(horizontal = 8.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (!channel.logoUrl.isNullOrBlank()) {
            AsyncImage(
                model = channel.logoUrl,
                contentDescription = null,
                contentScale = ContentScale.Fit,
                modifier = Modifier.width(40.dp).height(32.dp),
            )
            Spacer(modifier = Modifier.width(8.dp))
        }
        Column {
            channel.channel_number?.let {
                Text(
                    text = formatChannelNumber(it),
                    style = MaterialTheme.typography.labelSmall,
                    color = TiviBlueBright,
                )
            }
            Text(
                text = channel.name,
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

/** One program block; width proportional to duration, airing shows a LIVE tag. */
@Composable
private fun ProgramBlock(
    program: GridProgram,
    widthDp: androidx.compose.ui.unit.Dp,
    airing: Boolean,
    selected: Boolean,
    onClick: () -> Unit,
) {
    val bg = when {
        selected -> TiviBlue.copy(alpha = 0.35f)
        airing -> SurfaceHigh
        else -> SurfaceRow
    }
    Column(
        modifier = Modifier
            .width(widthDp)
            .fillMaxSize()
            .padding(2.dp)
            .clip(androidx.compose.foundation.shape.RoundedCornerShape(6.dp))
            .background(bg)
            .clickable(onClick = onClick)
            .padding(horizontal = 6.dp, vertical = 4.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            if (airing) {
                Box(
                    modifier = Modifier
                        .clip(androidx.compose.foundation.shape.RoundedCornerShape(3.dp))
                        .background(LiveRed)
                        .padding(horizontal = 4.dp, vertical = 1.dp),
                ) {
                    Text(
                        text = "LIVE",
                        style = MaterialTheme.typography.labelSmall,
                        color = Color.White,
                        fontWeight = FontWeight.Bold,
                    )
                }
                Spacer(modifier = Modifier.width(4.dp))
            }
            Text(
                text = program.title ?: "(no title)",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        Text(
            text = timeRangeText(program),
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
        )
    }
}

/** iMPlayer-style detail header for the selected program, above the grid. */
@Composable
private fun SelectedProgramHeader(
    channel: Channel,
    program: GridProgram,
    viewModel: GuideViewModel,
    onWatch: (Stream) -> Unit,
) {
    val favorite = viewModel.isFavorite(channel.id)
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(SurfaceHigh)
            .padding(horizontal = 16.dp, vertical = 10.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            if (!channel.logoUrl.isNullOrBlank()) {
                AsyncImage(
                    model = channel.logoUrl,
                    contentDescription = null,
                    contentScale = ContentScale.Fit,
                    modifier = Modifier.width(44.dp).height(34.dp),
                )
                Spacer(modifier = Modifier.width(10.dp))
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = channel.name,
                    style = MaterialTheme.typography.labelMedium,
                    color = TiviBlueBright,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = program.title ?: "(no title)",
                    style = MaterialTheme.typography.titleSmall,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = buildString {
                        append(timeRangeText(program))
                        viewModel.duration(program).let { if (it.isNotEmpty()) append("  •  $it") }
                    },
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            IconButton(onClick = { viewModel.toggleFavorite(channel.id) }) {
                Icon(
                    imageVector = if (favorite) Icons.Filled.Star else Icons.Outlined.StarOutline,
                    contentDescription = if (favorite) "Remove from favorites" else "Add to favorites",
                    tint = if (favorite) Color(0xFFF5A623) else MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        if (!program.description.isNullOrBlank()) {
            Text(
                text = program.description,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(top = 6.dp),
            )
        }
        val scope = androidx.compose.runtime.rememberCoroutineScope()
        Button(
            onClick = {
                // Fetch the channel's first playable stream, then hand off.
                scope.launch { viewModel.firstStream(channel.id).getOrNull()?.let(onWatch) }
            },
            modifier = Modifier.padding(top = 8.dp),
        ) {
            Icon(Icons.Filled.PlayArrow, contentDescription = null)
            Spacer(modifier = Modifier.width(6.dp))
            Text("Watch")
        }
    }
}

private fun timeRangeText(program: GridProgram): String {
    val zone = ZoneId.systemDefault()
    fun fmt(iso: String?): String = runCatching {
        parseInstant(iso ?: return "?")!!.atZone(zone).toLocalTime().format(timeFmt)
    }.getOrDefault("?")
    return "${fmt(program.start_time)} – ${fmt(program.end_time)}"
}

private fun parseInstant(value: String): Instant? = runCatching {
    java.time.OffsetDateTime.parse(value).toInstant()
}.recoverCatching { Instant.parse(value) }.getOrNull()
