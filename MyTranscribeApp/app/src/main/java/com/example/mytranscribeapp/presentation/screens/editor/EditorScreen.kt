package com.example.mytranscribeapp.presentation.screens.editor

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Save
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FloatingToolbarDefaults
import androidx.compose.material3.FloatingToolbarExitDirection
import androidx.compose.material3.FloatingToolbarScrollBehavior
import androidx.compose.material3.HorizontalFloatingToolbar
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.mytranscribeapp.presentation.SharedPlayerCommand
import com.example.mytranscribeapp.presentation.SharedPlayerState
import com.example.mytranscribeapp.presentation.TextDisplayMode
import com.example.mytranscribeapp.presentation.components.OriginalTranslationSwitch
import com.example.mytranscribeapp.presentation.components.PlayerSection
import com.example.mytranscribeapp.presentation.components.formatTime

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun EditorScreen(
    sharedState: SharedPlayerState,
    onSharedCommand: (SharedPlayerCommand) -> Unit,
    snackbarHostState: SnackbarHostState,
    modifier: Modifier = Modifier,
) {
    val viewModel: EditorViewModel = hiltViewModel()
    val state by viewModel.state.collectAsStateWithLifecycle()

    val exitAlwaysScrollBehavior = FloatingToolbarDefaults.exitAlwaysScrollBehavior(
        exitDirection = FloatingToolbarExitDirection.Bottom,
    )

    LaunchedEffect(state.message) {
        state.message?.let { msg ->
            snackbarHostState.showSnackbar(
                message = msg,
                duration = SnackbarDuration.Short,
            )
            viewModel.processCommand(EditorScreenCommand.DismissMessage)
        }
    }

    if (sharedState.currentTrack == null) {
        EmptyState(modifier = modifier)
        return
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .nestedScroll(exitAlwaysScrollBehavior),
    ) {
        EditorFloatingToolbar(
            canSave = !state.isSaving && state.segments.allValid() && state.segments.isNotEmpty(),
            canDelete = state.selectedClientId != null,
            isSaving = state.isSaving,
            scrollBehavior = exitAlwaysScrollBehavior,
            onSave = { viewModel.processCommand(EditorScreenCommand.Save) },
            onAdd = { viewModel.processCommand(EditorScreenCommand.AddSegment) },
            onDelete = { viewModel.processCommand(EditorScreenCommand.DeleteSelected) },
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(bottom = 16.dp)
                .zIndex(1f),
        )

        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 16.dp, vertical = 12.dp),
        ) {
            PlayerSection(
                sharedState = sharedState,
                onSharedCommand = onSharedCommand,
            )

            Spacer(Modifier.height(16.dp))

            OriginalTranslationSwitch(
                displayMode = state.displayMode,
                hasTranslation = state.hasTranslation,
                onSelect = { viewModel.processCommand(EditorScreenCommand.SetDisplayMode(it)) },
            )

            Spacer(Modifier.height(12.dp))

            SegmentsEditor(
                state = state,
                onCommand = viewModel::processCommand,
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f),
            )
        }
    }
}

@Composable
private fun SegmentsEditor(
    state: EditorScreenState,
    onCommand: (EditorScreenCommand) -> Unit,
    modifier: Modifier = Modifier,
) {
    if (state.segments.isEmpty()) {
        Box(modifier = modifier, contentAlignment = Alignment.Center) {
            Text(
                text = "Нет сегментов — нажмите «+», чтобы добавить",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        return
    }

    LazyColumn(
        modifier = modifier,

        contentPadding = PaddingValues(top = 4.dp, bottom = 88.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        items(
            items = state.segments,
            key = { it.clientId },
        ) { segment ->
            SegmentRow(
                segment = segment,
                isSelected = segment.clientId == state.selectedClientId,
                isValid = segment.isValid(state.segments),
                displayMode = state.displayMode,
                onSelect = { onCommand(EditorScreenCommand.SelectSegment(segment.clientId)) },
                onTextChange = { onCommand(EditorScreenCommand.UpdateText(segment.clientId, it)) },
                onStartChange = {
                    onCommand(EditorScreenCommand.UpdateStart(segment.clientId, it))
                },
                onEndChange = { onCommand(EditorScreenCommand.UpdateEnd(segment.clientId, it)) },
            )
        }
    }
}

@Composable
private fun SegmentRow(
    segment: EditableSegment,
    isSelected: Boolean,
    isValid: Boolean,
    displayMode: TextDisplayMode,
    onSelect: () -> Unit,
    onTextChange: (String) -> Unit,
    onStartChange: (Long) -> Unit,
    onEndChange: (Long) -> Unit,
) {
    val textValue = when (displayMode) {
        TextDisplayMode.ORIGINAL -> segment.text
        TextDisplayMode.TRANSLATION -> segment.translatedText ?: ""
    }

    ElevatedCard(
        onClick = onSelect,
        shape = RoundedCornerShape(16.dp),
        modifier = Modifier.fillMaxWidth(),
        elevation = CardDefaults.cardElevation(3.dp),
        colors = CardDefaults.cardColors(
            containerColor = if (isSelected) {
                MaterialTheme.colorScheme.secondaryContainer
            } else {
                MaterialTheme.colorScheme.surfaceContainerLow
            },
        ),
    ) {
        Row(
            modifier = Modifier
                .padding(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            OutlinedTextField(
                value = textValue,
                onValueChange = onTextChange,
                modifier = Modifier.weight(1f),
                textStyle = MaterialTheme.typography.bodyMedium,
                shape = RoundedCornerShape(10.dp),
                maxLines = 4,
                keyboardOptions = KeyboardOptions(
                    capitalization = KeyboardCapitalization.Sentences,
                    imeAction = ImeAction.Default,
                ),
            )

            Spacer(Modifier.width(8.dp))

            TimeField(
                valueMs = segment.startMs,
                isError = !isValid,
                onCommit = onStartChange,
                modifier = Modifier.width(72.dp),
            )

            Spacer(Modifier.width(4.dp))

            TimeField(
                valueMs = segment.endMs,
                isError = !isValid,
                onCommit = onEndChange,
                modifier = Modifier.width(72.dp),
            )
        }
    }
}

@Composable
private fun TimeField(
    valueMs: Long,
    isError: Boolean,
    onCommit: (Long) -> Unit,
    modifier: Modifier = Modifier,
) {
    var text by remember(valueMs) { mutableStateOf(formatTime(valueMs)) }
    var hadFocus by remember { mutableStateOf(false) }
    val focusManager = LocalFocusManager.current

    OutlinedTextField(
        value = text,
        onValueChange = { text = it },
        modifier = modifier.onFocusChanged { focus ->
            if (hadFocus && !focus.isFocused) {
                val parsed = parseTime(text)
                if (parsed != null && parsed != valueMs) {
                    onCommit(parsed)
                } else if (parsed == null) {
                    text = formatTime(valueMs)
                }
            }
            hadFocus = focus.isFocused
        },
        isError = isError,
        singleLine = true,
        textStyle = MaterialTheme.typography.labelMedium.copy(textAlign = TextAlign.Center),
        shape = RoundedCornerShape(10.dp),
        keyboardOptions = KeyboardOptions(
            keyboardType = KeyboardType.Text,
            imeAction = ImeAction.Done,
        ),
        keyboardActions = KeyboardActions(
            onDone = { focusManager.clearFocus() },
        ),
    )
}

private fun parseTime(input: String): Long? {
    val trimmed = input.trim()
    val parts = trimmed.split(":")
    if (parts.size != 2) return null
    val m = parts[0].toIntOrNull() ?: return null
    val s = parts[1].toIntOrNull() ?: return null
    if (m < 0 || s < 0 || s >= 60) return null
    return (m * 60L + s) * 1000L
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun EditorFloatingToolbar(
    canSave: Boolean,
    canDelete: Boolean,
    isSaving: Boolean,
    scrollBehavior: FloatingToolbarScrollBehavior,
    onSave: () -> Unit,
    onAdd: () -> Unit,
    onDelete: () -> Unit,
    modifier: Modifier = Modifier,
) {
    HorizontalFloatingToolbar(
        expanded = true,
        scrollBehavior = scrollBehavior,
        modifier = modifier,
    ) {
        IconButton(onClick = onSave, enabled = canSave) {
            if (isSaving) {
                CircularProgressIndicator(
                    modifier = Modifier.size(20.dp),
                    strokeWidth = 2.dp,
                )
            } else {
                Icon(Icons.Default.Save, contentDescription = "Сохранить")
            }
        }
        IconButton(onClick = onAdd) {
            Icon(Icons.Default.Add, contentDescription = "Добавить")
        }
        IconButton(onClick = onDelete, enabled = canDelete) {
            Icon(Icons.Default.Delete, contentDescription = "Удалить")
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
