package com.example.mytranscribeapp.presentation.screens.player

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.mytranscribeapp.presentation.SharedPlayerCommand
import com.example.mytranscribeapp.presentation.SharedPlayerState
import com.example.mytranscribeapp.presentation.TextDisplayMode
import com.example.mytranscribeapp.presentation.components.OriginalTranslationSwitch
import com.example.mytranscribeapp.presentation.components.PlayerSection

@Composable
fun PlayerScreen(
    sharedState: SharedPlayerState,
    screenState: PlayerScreenState,
    onSharedCommand: (SharedPlayerCommand) -> Unit,
    onScreenCommand: (PlayerScreenCommand) -> Unit,
    modifier: Modifier = Modifier,
) {
    if (sharedState.currentTrack == null) {
        EmptyState(modifier = modifier)
        return
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp, vertical = 12.dp),
    ) {
        PlayerSection(
            sharedState = sharedState,
            onSharedCommand = onSharedCommand,
        )

        Spacer(modifier = Modifier.height(16.dp))

        OriginalTranslationSwitch(
            displayMode = screenState.displayMode,
            hasTranslation = screenState.hasTranslation,
            onSelect = { onScreenCommand(PlayerScreenCommand.SetDisplayMode(it)) },
        )

        Spacer(modifier = Modifier.height(12.dp))

        SegmentsList(
            screenState = screenState,
            onSegmentClick = { index ->
                onScreenCommand(PlayerScreenCommand.SeekToSegment(index))
            },
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f),
        )
    }
}

@Composable
private fun SegmentsList(
    screenState: PlayerScreenState,
    onSegmentClick: (Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    val segments = screenState.segments

    if (segments.isEmpty()) {
        Box(modifier = modifier, contentAlignment = Alignment.Center) {
            Text(
                text = "Транскрипция недоступна",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        return
    }

    val listState = rememberLazyListState()

    LaunchedEffect(screenState.activeSegmentIndex) {
        val index = screenState.activeSegmentIndex ?: return@LaunchedEffect

        fun centerOffset(): Int? {
            val viewportHeight = listState.layoutInfo.viewportSize.height
            if (viewportHeight == 0) return null
            val itemInfo = listState.layoutInfo.visibleItemsInfo
                .firstOrNull { it.index == index } ?: return null
            return -(viewportHeight / 4)
        }

        val initialOffset = centerOffset() ?: 0
        listState.animateScrollToItem(index, initialOffset)

        centerOffset()?.let { offset ->
            if (offset != initialOffset) {
                listState.animateScrollToItem(index, offset)
            }
        }
    }

    LazyColumn(
        state = listState,
        modifier = modifier,
        contentPadding = PaddingValues(vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        itemsIndexed(
            items = segments,
            key = { _, segment -> segment.id },
        ) { index, segment ->
            val isActive = index == screenState.activeSegmentIndex
            val displayText = when (screenState.displayMode) {
                TextDisplayMode.ORIGINAL -> segment.text
                TextDisplayMode.TRANSLATION -> segment.translatedText ?: segment.text
            }

            Text(
                text = displayText,
                fontWeight = if (isActive) FontWeight.Bold else FontWeight.Normal,
                fontSize = 18.sp,
                color = if (isActive) {
                    MaterialTheme.colorScheme.primary
                } else {
                    MaterialTheme.colorScheme.onSurface.copy(alpha = 0.5f)
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(8.dp))
                    .clickable { onSegmentClick(index) }
                    .padding(horizontal = 12.dp, vertical = 8.dp),
            )
        }
    }
}

@Composable
private fun EmptyState(modifier: Modifier = Modifier) {
    Box(
        modifier = modifier.fillMaxSize(),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = "Выберите трек на главном экране",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}
