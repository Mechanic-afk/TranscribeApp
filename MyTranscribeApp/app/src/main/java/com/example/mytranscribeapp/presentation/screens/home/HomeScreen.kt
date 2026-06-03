package com.example.mytranscribeapp.presentation.screens.home

import android.content.Intent
import android.net.Uri
import android.provider.OpenableColumns
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ElevatedButton
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.mytranscribeapp.domain.entity.TranscribedAudio
import com.example.mytranscribeapp.presentation.SharedPlayerCommand
import com.example.mytranscribeapp.presentation.export.SRT_MIME_TYPE
import com.example.mytranscribeapp.presentation.export.sanitizeFileName
import com.example.mytranscribeapp.presentation.export.toSrt
import com.example.mytranscribeapp.presentation.screens.home.components.AudioTrackItem
import com.example.mytranscribeapp.presentation.screens.home.components.LanguagePickerDialog
import com.example.mytranscribeapp.presentation.toUserMessage
import kotlinx.coroutines.launch

@Composable
fun HomeScreen(
    onPlayTrack: (SharedPlayerCommand.PlayTrack) -> Unit,
    onNavigateToPlayer: () -> Unit,
    snackbarHostState: SnackbarHostState,
    modifier: Modifier = Modifier,
) {
    val viewModel: HomeViewModel = hiltViewModel()
    val state by viewModel.state.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val clipboardManager = LocalClipboardManager.current

    var trackForTranslation by remember { mutableStateOf<TranscribedAudio?>(null) }

    var showSettings by remember { mutableStateOf(false) }

    var trackForSrtExport by remember { mutableStateOf<TranscribedAudio?>(null) }
    var srtExportUseTranslation by remember { mutableStateOf(false) }

    val srtExportLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument(SRT_MIME_TYPE),
    ) { uri ->
        val audio = trackForSrtExport
        val useTranslation = srtExportUseTranslation
        trackForSrtExport = null
        if (uri == null || audio == null) return@rememberLauncherForActivityResult

        runCatching {
            val srt = if (useTranslation) {
                audio.transcription.segments.toSrt { it.translatedText.orEmpty() }
            } else {
                audio.transcription.segments.toSrt()
            }
            val bytes = srt.toByteArray(Charsets.UTF_8)
            val stream = context.contentResolver.openOutputStream(uri, "wt")
                ?: error("Не удалось открыть файл для записи")
            stream.use { it.write(bytes) }
        }.onSuccess {
            scope.launch {
                snackbarHostState.showSnackbar(
                    message = "Субтитры сохранены",
                    duration = SnackbarDuration.Short,
                )
            }
        }.onFailure { e ->
            scope.launch {
                snackbarHostState.showSnackbar(
                    message = "Не удалось сохранить: ${e.toUserMessage()}",
                    withDismissAction = true,
                    duration = SnackbarDuration.Indefinite,
                )
            }
        }
    }

    val audioPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument(),
    ) { uri ->
        uri?.let {
            // Постоянное разрешение нужно чтобы плеер читал URI после перезапуска процесса.
            runCatching {
                context.contentResolver.takePersistableUriPermission(
                    uri,
                    Intent.FLAG_GRANT_READ_URI_PERMISSION,
                )
            }
            val (name, size) = queryFileMetadata(context.contentResolver, uri)
            viewModel.processCommand(
                HomeScreenCommand.PickFile(
                    uri = uri.toString(),
                    name = name,
                    size = size,
                ),
            )
        }
    }

    // DismissError вызываем до showSnackbar иначе snackbar покажется повторно при возврате на экран.
    LaunchedEffect(state.error) {
        state.error?.let { error ->
            viewModel.processCommand(HomeScreenCommand.DismissError)
            snackbarHostState.showSnackbar(
                message = error,
                withDismissAction = true,
                duration = SnackbarDuration.Indefinite,
            )
        }
    }

    Column(modifier = modifier.fillMaxSize()) {
        Column(
            modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 16.dp, bottom = 8.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Text(
                    modifier = Modifier.weight(1f),
                    textAlign = TextAlign.Left,
                    text = "Музыка",
                    style = MaterialTheme.typography.headlineMedium,
                    fontWeight = FontWeight.Bold,
                )
                TextField(
                    shape = RoundedCornerShape(20.dp),
                    modifier = Modifier
                        .width(200.dp)
                        .shadow(elevation = 3.dp, shape = RoundedCornerShape(20.dp)),
                    value = state.query,
                    onValueChange = { viewModel.processCommand(HomeScreenCommand.UpdateQuery(it)) },
                    placeholder = {
                        Text(
                            text = "Найти песню...",
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            style = MaterialTheme.typography.bodyMedium,
                        )
                    },
                    leadingIcon = {
                        Icon(
                            modifier = Modifier.size(20.dp),
                            imageVector = Icons.Default.Search,
                            contentDescription = null,
                        )
                    },
                    singleLine = true,
                    colors = TextFieldDefaults.colors(
                        unfocusedContainerColor = MaterialTheme.colorScheme.surfaceContainer,
                        unfocusedIndicatorColor = Color.Transparent,
                        focusedIndicatorColor = Color.Transparent,
                    ),
                )
            }

            Spacer(modifier = Modifier.height(8.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = "Песен: ${state.transcribedAudioList.size}",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )

                Spacer(modifier = Modifier.weight(1f))

                if (state.isTranscribing) {
                    ElevatedButton(
                        onClick = {
                            viewModel.processCommand(HomeScreenCommand.CancelTranscription)
                        },
                        shape = RoundedCornerShape(20.dp),
                        elevation = ButtonDefaults.elevatedButtonElevation(3.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Default.Close,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp),
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Остановить")
                    }
                } else {
                    ElevatedButton(
                        onClick = { audioPickerLauncher.launch(arrayOf("audio/*")) },
                        shape = RoundedCornerShape(20.dp),
                        elevation = ButtonDefaults.elevatedButtonElevation(
                            defaultElevation = 3.dp,
                        ),
                    ) {
                        Icon(
                            imageVector = Icons.Default.Add,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp),
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Транскрибировать")
                    }
                }

                Spacer(modifier = Modifier.width(8.dp))

                FilledTonalIconButton(
                    onClick = { showSettings = true },
                    modifier = Modifier.size(40.dp),
                ) {
                    Icon(
                        imageVector = Icons.Default.Settings,
                        contentDescription = "Настройки",
                        modifier = Modifier.size(20.dp),
                    )
                }
            }
        }

        if (state.isTranscribing || state.isTranslating) {
            LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
        }

        LazyColumn(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            items(
                items = state.transcribedAudioList,
                key = { it.id },
            ) { audio ->
                AudioTrackItem(
                    audio = audio,
                    onClick = {
                        onPlayTrack(SharedPlayerCommand.PlayTrack(audio.id))
                        onNavigateToPlayer()
                    },
                    onDeleteClick = {
                        viewModel.processCommand(
                            HomeScreenCommand.DeleteTranscribedAudio(audio.id),
                        )
                    },
                    onTranslateClick = {
                        trackForTranslation = audio
                    },
                    onExportSrtClick = {
                        trackForSrtExport = audio
                        srtExportUseTranslation = false
                        srtExportLauncher.launch(
                            "${sanitizeFileName(audio.title)}.srt",
                        )
                    },
                    onExportTranslationSrtClick = {
                        trackForSrtExport = audio
                        srtExportUseTranslation = true
                        srtExportLauncher.launch(
                            "${sanitizeFileName(audio.title)}_перевод.srt",
                        )
                    },
                    onCopyTextClick = {
                        val text = audio.transcription.segments
                            .joinToString("\n") { it.text.trim() }
                        clipboardManager.setText(AnnotatedString(text))
                        scope.launch {
                            snackbarHostState.showSnackbar(
                                message = "Текст скопирован",
                                duration = SnackbarDuration.Short,
                            )
                        }
                    },
                    onCopyTranslationClick = {
                        val text = audio.transcription.segments
                            .joinToString("\n") { it.translatedText.orEmpty().trim() }
                        clipboardManager.setText(AnnotatedString(text))
                        scope.launch {
                            snackbarHostState.showSnackbar(
                                message = "Перевод скопирован",
                                duration = SnackbarDuration.Short,
                            )
                        }
                    },
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        }
    }

    state.pendingFile?.let { pending ->

        // Ключ по uri сбрасывает чекбокс к значению по умолчанию при смене файла.
        var separateVocals by remember(pending.uri) { mutableStateOf(true) }

        AlertDialog(
            onDismissRequest = {
                viewModel.processCommand(HomeScreenCommand.DismissPendingFile)
            },
            title = { Text("Транскрибировать файл?") },
            text = {
                Column {
                    Text(pending.name, fontWeight = FontWeight.SemiBold)
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = "Размер: ${formatFileSize(pending.size)}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Spacer(Modifier.height(8.dp))
                    Text(
                        text = "Транскрибация может занять несколько минут.",
                        style = MaterialTheme.typography.bodySmall,
                    )

                    Spacer(Modifier.height(12.dp))
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { separateVocals = !separateVocals },
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Checkbox(
                            checked = separateVocals,
                            onCheckedChange = { separateVocals = it },
                        )
                        Spacer(Modifier.width(4.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Отделить вокал от музыки",
                                style = MaterialTheme.typography.bodyMedium,
                            )
                            Text(
                                text = "Включите для песен. Отключите для " +
                                    "чистой речи — это ускорит обработку " +
                                    "на 1–2 минуты.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    viewModel.processCommand(
                        HomeScreenCommand.ConfirmTranscribe(separateVocals),
                    )
                }) {
                    Text("Транскрибировать")
                }
            },
            dismissButton = {
                TextButton(onClick = {
                    viewModel.processCommand(HomeScreenCommand.DismissPendingFile)
                }) {
                    Text("Отмена")
                }
            },
        )
    }

    trackForTranslation?.let { audio ->
        LanguagePickerDialog(
            onLanguageSelected = { language ->
                viewModel.processCommand(HomeScreenCommand.TranslateAudio(audio, language))
                trackForTranslation = null
            },
            onDismiss = { trackForTranslation = null },
        )
    }

    if (showSettings) {
        var addressInput by remember(showSettings) {
            mutableStateOf(state.serverAddress)
        }
        AlertDialog(
            onDismissRequest = { showSettings = false },
            title = { Text("Настройки") },
            text = {
                Column {
                    OutlinedTextField(
                        value = addressInput,
                        onValueChange = { addressInput = it },
                        label = { Text("Адрес сервера") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    viewModel.processCommand(
                        HomeScreenCommand.UpdateServerAddress(addressInput),
                    )
                    showSettings = false
                    scope.launch {
                        snackbarHostState.showSnackbar(
                            message = "Адрес сервера сохранён",
                            duration = SnackbarDuration.Short,
                        )
                    }
                }) {
                    Text("Сохранить")
                }
            },
            dismissButton = {
                TextButton(onClick = { showSettings = false }) {
                    Text("Отмена")
                }
            },
        )
    }
}

private fun queryFileMetadata(
    resolver: android.content.ContentResolver,
    uri: Uri,
): Pair<String, Long> {
    var name = uri.lastPathSegment ?: "Файл"
    var size = -1L
    resolver.query(
        uri,
        arrayOf(OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE),
        null,
        null,
        null,
    )?.use { cursor ->
        if (cursor.moveToFirst()) {
            val nameIdx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
            val sizeIdx = cursor.getColumnIndex(OpenableColumns.SIZE)
            if (nameIdx >= 0 && !cursor.isNull(nameIdx)) name = cursor.getString(nameIdx)
            if (sizeIdx >= 0 && !cursor.isNull(sizeIdx)) size = cursor.getLong(sizeIdx)
        }
    }
    return name to size
}

private fun formatFileSize(bytes: Long): String {
    if (bytes < 0) return "неизвестно"
    val mb = bytes / (1024.0 * 1024.0)
    if (mb >= 1.0) return "%.1f МБ".format(mb)
    val kb = bytes / 1024.0
    return "%.0f КБ".format(kb)
}
