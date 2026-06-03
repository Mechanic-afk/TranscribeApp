package com.example.mytranscribeapp.presentation.screens.home.components

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Translate
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.Translate
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.PlainTooltip
import androidx.compose.material3.Text
import androidx.compose.material3.TooltipAnchorPosition
import androidx.compose.material3.TooltipBox
import androidx.compose.material3.TooltipDefaults
import androidx.compose.material3.rememberTooltipState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.mytranscribeapp.domain.entity.TranscribedAudio
import com.example.mytranscribeapp.presentation.components.CoverImage

@Composable
fun AudioTrackItem(
    audio: TranscribedAudio,
    onClick: () -> Unit,
    onDeleteClick: () -> Unit,
    onTranslateClick: () -> Unit,
    onExportSrtClick: () -> Unit,
    onExportTranslationSrtClick: () -> Unit,
    onCopyTextClick: () -> Unit,
    onCopyTranslationClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    ElevatedCard(
        modifier = modifier,
        shape = RoundedCornerShape(20.dp),
        elevation = CardDefaults.cardElevation(2.dp),
        onClick = onClick,
    ) {
        Row(Modifier.padding(8.dp), verticalAlignment = Alignment.CenterVertically) {
            CoverImage(
                modifier = Modifier.size(48.dp),
                coverUri = audio.coverUri,
                shape = RoundedCornerShape(10.dp),
            )
            Spacer(Modifier.width(8.dp))
            Column(Modifier.weight(1f)) {
                Text(
                    text = audio.title,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.SemiBold,
                )
                Spacer(Modifier.height(4.dp))
                Text(
                    text = audio.author,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    style = MaterialTheme.typography.bodySmall,
                )
            }
            Spacer(Modifier.width(8.dp))
            Text(
                text = audio.duration.formatToDuration(),
                style = MaterialTheme.typography.bodySmall,
            )
            MoreVertMenu(
                onDeleteClick = onDeleteClick,
                onTranslateClick = onTranslateClick,
                onExportSrtClick = onExportSrtClick,
                onExportTranslationSrtClick = onExportTranslationSrtClick,
                onCopyTextClick = onCopyTextClick,
                onCopyTranslationClick = onCopyTranslationClick,
                hasTranslation = audio.transcription.translationLanguage != null,
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MoreVertMenu(
    onDeleteClick: () -> Unit,
    onTranslateClick: () -> Unit,
    onExportSrtClick: () -> Unit,
    onExportTranslationSrtClick: () -> Unit,
    onCopyTextClick: () -> Unit,
    onCopyTranslationClick: () -> Unit,
    hasTranslation: Boolean,
    modifier: Modifier = Modifier,
) {
    var expanded by remember { mutableStateOf(false) }

    Box(modifier = modifier) {
        TooltipBox(
            positionProvider =
            TooltipDefaults.rememberTooltipPositionProvider(TooltipAnchorPosition.Above),
            tooltip = { PlainTooltip { Text("Действия с аудиозаписью") } },
            state = rememberTooltipState(),
        ) {
            IconButton(onClick = { expanded = true }) {
                Icon(Icons.Default.MoreVert, contentDescription = "Действия")
            }
        }
        DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
            DropdownMenuItem(
                text = { Text("Перевести") },
                onClick = {
                    expanded = false
                    onTranslateClick()
                },
                leadingIcon = { Icon(Icons.Outlined.Translate, contentDescription = null) },
            )
            DropdownMenuItem(
                text = { Text("Сохранить .srt") },
                onClick = {
                    expanded = false
                    onExportSrtClick()
                },
                leadingIcon = { Icon(Icons.Outlined.Download, contentDescription = null) },
            )
            DropdownMenuItem(
                text = { Text("Сохранить перевод .srt") },
                onClick = {
                    expanded = false
                    onExportTranslationSrtClick()
                },
                leadingIcon = { Icon(Icons.Outlined.Download, contentDescription = null) },
                enabled = hasTranslation,
            )
            DropdownMenuItem(
                text = { Text("Скопировать текст") },
                onClick = {
                    expanded = false
                    onCopyTextClick()
                },
                leadingIcon = { Icon(Icons.Outlined.ContentCopy, contentDescription = null) },
            )
            DropdownMenuItem(
                text = { Text("Скопировать перевод") },
                onClick = {
                    expanded = false
                    onCopyTranslationClick()
                },
                leadingIcon = { Icon(Icons.Outlined.ContentCopy, contentDescription = null) },
                enabled = hasTranslation,
            )
            DropdownMenuItem(
                text = { Text("Удалить") },
                onClick = {
                    expanded = false
                    onDeleteClick()
                },
                leadingIcon = { Icon(Icons.Outlined.Delete, contentDescription = null) },
            )
        }
    }
}

fun Long.formatToDuration(): String {
    val totalSeconds = this / 1000
    val minutes = totalSeconds / 60
    val seconds = totalSeconds % 60
    return "%d:%02d".format(minutes, seconds)
}
