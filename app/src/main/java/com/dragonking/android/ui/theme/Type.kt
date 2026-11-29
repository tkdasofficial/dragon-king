package com.dragonking.android.ui.theme

import androidx.compose.material3.Typography
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import com.dragonking.android.R

val PixelFontFamily = FontFamily(
    Font(R.font.press_start_2p, FontWeight.Normal)
)

val HudBodyFontFamily = FontFamily(
    Font(R.font.space_grotesk, FontWeight.Normal)
)

private val UiDisplayShadow = Shadow(
    color = Color(0x9906080D),
    offset = Offset(0f, 2f),
    blurRadius = 3f
)

private val UiSubtleShadow = Shadow(
    color = Color(0x8806080D),
    offset = Offset(0f, 1.5f),
    blurRadius = 2f
)

val Typography = Typography(
    displayLarge = TextStyle(
        fontFamily = HudBodyFontFamily,
        fontWeight = FontWeight.Bold,
        fontSize = 24.sp,
        lineHeight = 30.sp,
        letterSpacing = 1.1.sp,
        shadow = UiDisplayShadow
    ),
    titleLarge = TextStyle(
        fontFamily = HudBodyFontFamily,
        fontWeight = FontWeight.Bold,
        fontSize = 20.sp,
        lineHeight = 25.sp,
        letterSpacing = 0.9.sp,
        shadow = UiDisplayShadow
    ),
    titleMedium = TextStyle(
        fontFamily = HudBodyFontFamily,
        fontWeight = FontWeight.Bold,
        fontSize = 15.sp,
        lineHeight = 20.sp,
        letterSpacing = 0.7.sp,
        shadow = UiSubtleShadow
    ),
    labelLarge = TextStyle(
        fontFamily = HudBodyFontFamily,
        fontWeight = FontWeight.Bold,
        fontSize = 12.sp,
        lineHeight = 16.sp,
        letterSpacing = 0.55.sp,
        shadow = UiSubtleShadow
    ),
    bodyLarge = TextStyle(
        fontFamily = HudBodyFontFamily,
        fontWeight = FontWeight.Medium,
        fontSize = 13.sp,
        lineHeight = 18.sp,
        letterSpacing = 0.2.sp,
        shadow = UiSubtleShadow
    ),
    labelSmall = TextStyle(
        fontFamily = HudBodyFontFamily,
        fontWeight = FontWeight.SemiBold,
        fontSize = 10.sp,
        lineHeight = 13.sp,
        letterSpacing = 0.45.sp,
        shadow = UiSubtleShadow
    )
)

