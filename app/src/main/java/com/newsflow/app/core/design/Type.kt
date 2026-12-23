package com.newsflow.app.core.design

import androidx.compose.material3.Typography
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp

// System font: Roboto for Latin, Noto Sans Bengali fallback on stock Android.
private val base = Typography()
private val family = FontFamily.Default

val NewsTypography = base.copy(
    headlineMedium = base.headlineMedium.copy(fontFamily = family, fontWeight = FontWeight.Bold, lineHeight = 38.sp),
    titleLarge = base.titleLarge.copy(fontFamily = family, fontWeight = FontWeight.SemiBold, lineHeight = 30.sp),
    titleMedium = base.titleMedium.copy(fontFamily = family, fontWeight = FontWeight.SemiBold, lineHeight = 26.sp),
    bodyLarge = base.bodyLarge.copy(fontFamily = family, lineHeight = 27.sp),
)
