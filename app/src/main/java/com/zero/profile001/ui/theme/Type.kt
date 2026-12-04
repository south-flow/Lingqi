package com.zero.profile001.ui.theme

import androidx.compose.material3.Typography
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp

private fun textStyle(size: Int, height: Int, weight: FontWeight = FontWeight.Normal) = TextStyle(
    fontFamily = FontFamily.SansSerif, fontWeight = weight, fontSize = size.sp,
    lineHeight = height.sp, letterSpacing = 0.sp
)

val Typography = Typography(
    headlineLarge = textStyle(30, 40, FontWeight.Bold),
    headlineMedium = textStyle(26, 36, FontWeight.Bold),
    headlineSmall = textStyle(23, 32, FontWeight.SemiBold),
    titleLarge = textStyle(22, 30, FontWeight.Bold), titleMedium = textStyle(17, 25, FontWeight.SemiBold),
    titleSmall = textStyle(15, 22, FontWeight.SemiBold),
    bodyLarge = textStyle(16, 26), bodyMedium = textStyle(14, 23), bodySmall = textStyle(12, 20),
    labelLarge = textStyle(14, 20, FontWeight.SemiBold),
    labelMedium = textStyle(12, 18, FontWeight.Medium), labelSmall = textStyle(11, 16, FontWeight.Medium)
)
