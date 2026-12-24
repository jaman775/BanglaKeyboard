package com.newsflow.app.core.design

import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable

@Composable
fun AppTheme(dark: Boolean, content: @Composable () -> Unit) {
    MaterialTheme(if (dark) DarkColors else LightColors, typography = NewsTypography, content = content)
}
