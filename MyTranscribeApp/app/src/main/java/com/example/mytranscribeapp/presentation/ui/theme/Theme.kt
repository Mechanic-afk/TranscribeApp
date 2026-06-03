package com.example.mytranscribeapp.presentation.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable

private val LightPastelColorScheme = lightColorScheme(
    primary = PastelPrimaryLight,
    onPrimary = PastelOnPrimaryLight,
    primaryContainer = PastelPrimaryContainerLight,
    onPrimaryContainer = PastelOnPrimaryContainerLight,

    secondary = PastelSecondaryLight,
    onSecondary = PastelOnSecondaryLight,
    secondaryContainer = PastelSecondaryContainerLight,
    onSecondaryContainer = PastelOnSecondaryContainerLight,

    tertiary = PastelTertiaryLight,
    onTertiary = PastelOnTertiaryLight,
    tertiaryContainer = PastelTertiaryContainerLight,
    onTertiaryContainer = PastelOnTertiaryContainerLight,

    error = PastelErrorLight,
    onError = PastelOnErrorLight,
    errorContainer = PastelErrorContainerLight,
    onErrorContainer = PastelOnErrorContainerLight,

    background = PastelBackgroundLight,
    onBackground = PastelOnBackgroundLight,
    surface = PastelSurfaceLight,
    onSurface = PastelOnSurfaceLight,
    surfaceVariant = PastelSurfaceVariantLight,
    onSurfaceVariant = PastelOnSurfaceVariantLight,

    surfaceContainerLowest = PastelSurfaceContainerLowestLight,
    surfaceContainerLow = PastelSurfaceContainerLowLight,
    surfaceContainer = PastelSurfaceContainerLight,
    surfaceContainerHigh = PastelSurfaceContainerHighLight,
    surfaceContainerHighest = PastelSurfaceContainerHighestLight,

    outline = PastelOutlineLight,
    outlineVariant = PastelOutlineVariantLight,
)

private val DarkPastelColorScheme = darkColorScheme(
    primary = PastelPrimaryDark,
    onPrimary = PastelOnPrimaryDark,
    primaryContainer = PastelPrimaryContainerDark,
    onPrimaryContainer = PastelOnPrimaryContainerDark,

    secondary = PastelSecondaryDark,
    onSecondary = PastelOnSecondaryDark,
    secondaryContainer = PastelSecondaryContainerDark,
    onSecondaryContainer = PastelOnSecondaryContainerDark,

    tertiary = PastelTertiaryDark,
    onTertiary = PastelOnTertiaryDark,
    tertiaryContainer = PastelTertiaryContainerDark,
    onTertiaryContainer = PastelOnTertiaryContainerDark,

    error = PastelErrorDark,
    onError = PastelOnErrorDark,
    errorContainer = PastelErrorContainerDark,
    onErrorContainer = PastelOnErrorContainerDark,

    background = PastelBackgroundDark,
    onBackground = PastelOnBackgroundDark,
    surface = PastelSurfaceDark,
    onSurface = PastelOnSurfaceDark,
    surfaceVariant = PastelSurfaceVariantDark,
    onSurfaceVariant = PastelOnSurfaceVariantDark,

    surfaceContainerLowest = PastelSurfaceContainerLowestDark,
    surfaceContainerLow = PastelSurfaceContainerLowDark,
    surfaceContainer = PastelSurfaceContainerDark,
    surfaceContainerHigh = PastelSurfaceContainerHighDark,
    surfaceContainerHighest = PastelSurfaceContainerHighestDark,

    outline = PastelOutlineDark,
    outlineVariant = PastelOutlineVariantDark,
)

@Composable
fun MyTranscribeAppTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit,
) {
    val colorScheme = if (darkTheme) DarkPastelColorScheme else LightPastelColorScheme

    MaterialTheme(
        colorScheme = colorScheme,
        typography = Typography,
        content = content,
    )
}
