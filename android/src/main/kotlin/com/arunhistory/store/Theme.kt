package com.arunhistory.store

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp

private val light =
    lightColorScheme(
        primary = Color(0xFF006CFB),
        onPrimary = Color.White,
        primaryContainer = Color(0xFFD8E6FF),
        onPrimaryContainer = Color(0xFF001A43),
        secondary = Color(0xFF0050C0),
        secondaryContainer = Color(0xFFE3EAF8),
        onSecondaryContainer = Color(0xFF15233F),
        tertiary = Color(0xFFF5B700),
        background = Color(0xFFF8F9FC),
        onBackground = Color(0xFF15172B),
        surface = Color(0xFFF8F9FC),
        onSurface = Color(0xFF15172B),
        surfaceVariant = Color(0xFFEDEFF5),
        onSurfaceVariant = Color(0xFF4A4E63),
        surfaceContainerLowest = Color.White,
        surfaceContainerLow = Color(0xFFF2F4F9),
        surfaceContainer = Color(0xFFECEEF4),
        surfaceContainerHigh = Color(0xFFE6E8EF),
        surfaceContainerHighest = Color(0xFFE0E3EA),
        outline = Color(0xFFC9CDDA),
        outlineVariant = Color(0xFFE0E3EA),
        error = Color(0xFFC62F2F),
    )

private val dark =
    darkColorScheme(
        primary = Color(0xFF9CC2FF),
        onPrimary = Color(0xFF00305F),
        primaryContainer = Color(0xFF0B4A8F),
        onPrimaryContainer = Color(0xFFD8E6FF),
        secondary = Color(0xFFB4C7EC),
        secondaryContainer = Color(0xFF2A3A57),
        onSecondaryContainer = Color(0xFFD8E2F9),
        tertiary = Color(0xFFFFD25E),
        background = Color(0xFF121317),
        onBackground = Color(0xFFE3E4EA),
        surface = Color(0xFF121317),
        onSurface = Color(0xFFE3E4EA),
        surfaceVariant = Color(0xFF2B2E36),
        onSurfaceVariant = Color(0xFFC3C6D2),
        surfaceContainerLowest = Color(0xFF0D0E11),
        surfaceContainerLow = Color(0xFF1A1C21),
        surfaceContainer = Color(0xFF1E2026),
        surfaceContainerHigh = Color(0xFF282A31),
        surfaceContainerHighest = Color(0xFF33353C),
        outline = Color(0xFF8D90A0),
        outlineVariant = Color(0xFF3D404A),
        error = Color(0xFFFFB4AB),
    )

private val typography =
    Typography(
        bodyLarge = TextStyle(fontFamily = FontFamily.SansSerif, fontSize = 16.sp, lineHeight = 24.sp),
        bodyMedium = TextStyle(fontFamily = FontFamily.SansSerif, fontSize = 14.sp, lineHeight = 20.sp),
        bodySmall = TextStyle(fontFamily = FontFamily.SansSerif, fontSize = 12.sp, lineHeight = 16.sp),
        titleLarge = TextStyle(fontWeight = FontWeight.Bold, fontSize = 22.sp, lineHeight = 28.sp),
        titleMedium = TextStyle(fontWeight = FontWeight.Bold, fontSize = 18.sp, lineHeight = 24.sp),
        titleSmall = TextStyle(fontWeight = FontWeight.Medium, fontSize = 15.sp, lineHeight = 20.sp),
        labelLarge = TextStyle(fontWeight = FontWeight.Medium, fontSize = 14.sp, lineHeight = 20.sp),
    )

/** 色はスマホの設定（暗い画面・明るい画面）に合わせる。 */
@Composable
fun StoreTheme(content: @Composable () -> Unit) {
    MaterialTheme(colorScheme = if (isSystemInDarkTheme()) dark else light, typography = typography, content = content)
}
