package com.newsflow.app.core.design

import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.ui.graphics.Color

val Brand = Color(0xFF168B52)

val LightColors = lightColorScheme(
    primary = Brand, onPrimary = Color.White,
    primaryContainer = Color(0xFFD5F2E1), onPrimaryContainer = Color(0xFF00391E),
    secondaryContainer = Color(0xFFDCEBE1), onSecondaryContainer = Color(0xFF102018),
    background = Color(0xFFF7F9F7), onBackground = Color(0xFF17201B),
    surface = Color.White, onSurface = Color(0xFF17201B),
    surfaceVariant = Color(0xFFEDF1EE), onSurfaceVariant = Color(0xFF56615A),
    surfaceContainer = Color(0xFFF1F4F1), outlineVariant = Color(0xFFDDE3DF),
)

val DarkColors = darkColorScheme(
    primary = Color(0xFF6DDBA0), onPrimary = Color(0xFF00391E),
    primaryContainer = Color(0xFF00522E), onPrimaryContainer = Color(0xFF9AF6BF),
    secondaryContainer = Color(0xFF2B3D32), onSecondaryContainer = Color(0xFFDCEBE1),
    background = Color(0xFF101713), onBackground = Color(0xFFE1E5E1),
    surface = Color(0xFF1B2520), onSurface = Color(0xFFE1E5E1),
    surfaceVariant = Color(0xFF252C28), onSurfaceVariant = Color(0xFFBDC6C0),
    surfaceContainer = Color(0xFF1A201C), outlineVariant = Color(0xFF353D38),
)
