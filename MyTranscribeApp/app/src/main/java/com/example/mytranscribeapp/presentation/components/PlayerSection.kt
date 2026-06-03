package com.example.mytranscribeapp.presentation.components

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material.icons.filled.SkipPrevious
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.mytranscribeapp.presentation.SharedPlayerCommand
import com.example.mytranscribeapp.presentation.SharedPlayerState
import com.example.mytranscribeapp.presentation.TextDisplayMode

@Composable
fun PlayerSection(
    sharedState: SharedPlayerState,
    onSharedCommand: (SharedPlayerCommand) -> Unit,
    modifier: Modifier = Modifier,
) {
    val audio = sharedState.currentTrack ?: return
    ElevatedCard(
        modifier = modifier
            .fillMaxWidth(),
        shape = RoundedCornerShape(20.dp),
        elevation = CardDefaults.cardElevation(3.dp),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                CoverImage(
                    coverUri = audio.coverUri,
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier.size(48.dp),
                )

                Spacer(Modifier.width(8.dp))

                Column(
                    modifier = Modifier
                        .weight(1f),
                ) {
                    Text(
                        text = audio.title,
                        style = MaterialTheme.typography.bodyMedium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        fontWeight = FontWeight.SemiBold,
                    )
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = audio.author,
                        style = MaterialTheme.typography.bodySmall,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    IconButton(
                        onClick = { onSharedCommand(SharedPlayerCommand.SkipToPrevious) },
                    ) {
                        Icon(
                            imageVector = Icons.Default.SkipPrevious,
                            contentDescription = "Предыдущий",
                            modifier = Modifier.size(24.dp),
                        )
                    }

                    IconButton(
                        onClick = { onSharedCommand(SharedPlayerCommand.TogglePlayPause) },
                    ) {
                        val playIcon = if (sharedState.isPlaying) {
                            Icons.Default.Pause
                        } else {
                            Icons.Default.PlayArrow
                        }
                        val playDescription = if (sharedState.isPlaying) {
                            "Пауза"
                        } else {
                            "Воспроизведение"
                        }
                        Icon(
                            imageVector = playIcon,
                            contentDescription = playDescription,
                            modifier = Modifier.size(24.dp),
                        )
                    }

                    IconButton(
                        onClick = { onSharedCommand(SharedPlayerCommand.SkipToNext) },
                    ) {
                        Icon(
                            imageVector = Icons.Default.SkipNext,
                            contentDescription = "Следующий",
                            modifier = Modifier.size(24.dp),
                        )
                    }
                }
            }

            Spacer(Modifier.height(8.dp))

            SeekBar(
                positionMs = sharedState.positionMs,
                durationMs = sharedState.durationMs,
                onSeek = { onSharedCommand(SharedPlayerCommand.SeekTo(it)) },
            )
        }
    }
}

@Composable
private fun SeekBar(positionMs: Long, durationMs: Long, onSeek: (Long) -> Unit) {
    val maxMs = durationMs.coerceAtLeast(1L)

    var isDragging by remember { mutableStateOf(false) }
    var dragPosition by remember { mutableFloatStateOf(0f) }

    val sliderValue = if (isDragging) {
        dragPosition
    } else {
        positionMs.toFloat().coerceIn(0f, maxMs.toFloat())
    }

    Slider(
        value = sliderValue,
        valueRange = 0f..maxMs.toFloat(),
        onValueChange = { value ->
            isDragging = true
            dragPosition = value
        },
        onValueChangeFinished = {
            onSeek(dragPosition.toLong())
            isDragging = false
        },
        modifier = Modifier.fillMaxWidth(),
    )

    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Text(
            text = formatTime(sliderValue.toLong()),
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onTertiaryContainer,
        )
        Text(
            text = formatTime(durationMs),
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onTertiaryContainer,
        )
    }
}

@Composable
fun OriginalTranslationSwitch(
    displayMode: TextDisplayMode,
    hasTranslation: Boolean,
    onSelect: (TextDisplayMode) -> Unit,
    modifier: Modifier = Modifier,
) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(20.dp),
        color = MaterialTheme.colorScheme.surfaceContainer,
        shadowElevation = 2.dp,
    ) {
        Row(Modifier.padding(4.dp)) {
            SegmentChip(
                text = "Оригинал",
                selected = displayMode == TextDisplayMode.ORIGINAL,
                enabled = true,
                onClick = { onSelect(TextDisplayMode.ORIGINAL) },
                modifier = Modifier.weight(1f),
            )
            SegmentChip(
                text = "Перевод",
                selected = displayMode == TextDisplayMode.TRANSLATION,
                enabled = hasTranslation,
                onClick = { onSelect(TextDisplayMode.TRANSLATION) },
                modifier = Modifier.weight(1f),
            )
        }
    }
}

@Composable
private fun SegmentChip(
    text: String,
    selected: Boolean,
    enabled: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val bg = if (selected) MaterialTheme.colorScheme.surface else Color.Transparent
    val fg = when {
        !enabled -> MaterialTheme.colorScheme.onSurface.copy(alpha = 0.38f)
        selected -> MaterialTheme.colorScheme.onSurface
        else -> MaterialTheme.colorScheme.onSurfaceVariant
    }
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(16.dp))
            .background(bg)
            .clickable(enabled = enabled, onClick = onClick)
            .padding(vertical = 8.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = text,
            color = fg,
            style = MaterialTheme.typography.labelLarge,
        )
    }
}

internal fun formatTime(ms: Long): String {
    val totalSeconds = (ms / 1000).coerceAtLeast(0)
    val minutes = totalSeconds / 60
    val seconds = totalSeconds % 60
    return "%d:%02d".format(minutes, seconds)
}
