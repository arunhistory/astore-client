package com.arunhistory.store

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp

private val colors =
    lightColorScheme(
        primary = Color(0xFF006CFB),
        onPrimary = Color.White,
        primaryContainer = Color(0xFFE0EDFF),
        secondary = Color(0xFF0050C0),
        tertiary = Color(0xFFF5B700),
        background = Color(0xFFF6F7FB),
        surface = Color.White,
        onSurface = Color(0xFF15172B),
        onBackground = Color(0xFF15172B),
        surfaceVariant = Color(0xFFEEF0F8),
        onSurfaceVariant = Color(0xFF3B3F5C),
        outline = Color(0xFFD5D8E8),
        error = Color(0xFFC62F2F),
    )

private val typography =
    Typography(
        bodyLarge = TextStyle(fontFamily = FontFamily.SansSerif, fontSize = 16.sp, lineHeight = 26.sp),
        bodyMedium = TextStyle(fontFamily = FontFamily.SansSerif, fontSize = 15.sp, lineHeight = 24.sp),
        titleLarge = TextStyle(fontWeight = FontWeight.Bold, fontSize = 22.sp),
        titleMedium = TextStyle(fontWeight = FontWeight.Bold, fontSize = 18.sp),
    )

@Composable
fun StoreTheme(content: @Composable () -> Unit) {
    MaterialTheme(colorScheme = colors, typography = typography, content = content)
}
