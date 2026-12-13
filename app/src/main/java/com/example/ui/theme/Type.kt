package com.example.ui.theme

import androidx.compose.material3.Typography
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp

// Typography styles leave color unspecified so MaterialTheme LocalContentColor adapts to light/dark themes.
val DisplayRupeeStyle = TextStyle(
  fontFamily = FontFamily.SansSerif,
  fontWeight = FontWeight.ExtraBold,
  fontSize = 44.sp,
  lineHeight = 48.sp
)

val ScreenTitleStyle = TextStyle(
  fontFamily = FontFamily.SansSerif,
  fontWeight = FontWeight.Bold,
  fontSize = 24.sp,
  lineHeight = 28.sp
)

val SectionHeaderStyle = TextStyle(
  fontFamily = FontFamily.SansSerif,
  fontWeight = FontWeight.Bold,
  fontSize = 20.sp,
  lineHeight = 24.sp
)

val CardTitleStyle = TextStyle(
  fontFamily = FontFamily.SansSerif,
  fontWeight = FontWeight.SemiBold,
  fontSize = 18.sp,
  lineHeight = 22.sp
)

val ListAmountStyle = TextStyle(
  fontFamily = FontFamily.SansSerif,
  fontWeight = FontWeight.Bold,
  fontSize = 17.sp,
  lineHeight = 20.sp
)

val EyebrowStyle = TextStyle(
  fontFamily = FontFamily.SansSerif,
  fontWeight = FontWeight.SemiBold,
  fontSize = 11.5.sp,
  lineHeight = 14.sp,
  letterSpacing = 0.6.sp
)

val CaptionStyle = TextStyle(
  fontFamily = FontFamily.SansSerif,
  fontWeight = FontWeight.Medium,
  fontSize = 13.5.sp,
  lineHeight = 17.sp
)

val Typography = Typography(
  displayLarge = DisplayRupeeStyle,
  headlineLarge = ScreenTitleStyle,
  headlineMedium = SectionHeaderStyle,
  titleLarge = CardTitleStyle,
  titleMedium = TextStyle(
    fontFamily = FontFamily.SansSerif,
    fontWeight = FontWeight.SemiBold,
    fontSize = 16.sp
  ),
  bodyLarge = TextStyle(
    fontFamily = FontFamily.SansSerif,
    fontWeight = FontWeight.Normal,
    fontSize = 15.sp,
    lineHeight = 20.sp
  ),
  bodyMedium = TextStyle(
    fontFamily = FontFamily.SansSerif,
    fontWeight = FontWeight.Medium,
    fontSize = 14.sp,
    lineHeight = 18.sp
  ),
  labelSmall = EyebrowStyle
)
