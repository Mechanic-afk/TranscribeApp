package com.example.mytranscribeapp.presentation.screens.home.components

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ListItem
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import com.example.mytranscribeapp.domain.entity.TranslationLanguage

@Composable
fun LanguagePickerDialog(
    onLanguageSelected: (TranslationLanguage) -> Unit,
    onDismiss: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Выберите язык перевода") },
        text = {
            LazyColumn {
                items(TranslationLanguage.entries.toList()) { language ->
                    ListItem(
                        headlineContent = { Text(language.displayName) },
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { onLanguageSelected(language) },
                    )
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text("Отмена")
            }
        },
    )
}

private val TranslationLanguage.displayName: String
    get() = when (this) {
        TranslationLanguage.RUSSIAN -> "Русский"
    }
