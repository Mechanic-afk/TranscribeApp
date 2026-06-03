package com.example.mytranscribeapp.presentation.navigation

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.ui.graphics.vector.ImageVector

sealed class Screen(val route: String, val title: String, val icon: ImageVector) {
    data object Home : Screen("home", "Главная", Icons.Default.Home)
    data object Player : Screen("player", "Плеер", Icons.Default.MusicNote)
    data object Editor : Screen("editor", "Редактор", Icons.Default.Edit)

    companion object {
        val bottomBarScreens: List<Screen>
            get() = listOf(Home, Player, Editor)
    }
}
