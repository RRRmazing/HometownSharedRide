package cn.hometown.ride.ui

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

// Shared palette: brand orange is separate from success / attention / error.
val Brand = Color(0xFFB94A24)
val BrandSoft = Color(0xFFFFF2E9)
val TextPrimary = Color(0xFF282522)
val TextSecondary = Color(0xFF746C66)
val Canvas = Color(0xFFF8F6F2)
val CardSurface = Color(0xFFFFFDFC)
val Border = Color(0xFFE7DED5)
val Success = Color(0xFF28754F)
val Attention = Color(0xFF895600)
val Danger = Color(0xFFBA1A1A)

object RideSpace {
    val page = 16.dp
    val card = 16.dp
    val gap = 12.dp
    val small = 8.dp
    val control = 48.dp
}

private val RideTypography = Typography(
    displaySmall = TextStyle(fontFamily = FontFamily.SansSerif, fontSize = 28.sp, lineHeight = 36.sp, fontWeight = FontWeight.Bold),
    headlineSmall = TextStyle(fontFamily = FontFamily.SansSerif, fontSize = 23.sp, lineHeight = 30.sp, fontWeight = FontWeight.Bold),
    titleLarge = TextStyle(fontFamily = FontFamily.SansSerif, fontSize = 21.sp, lineHeight = 28.sp, fontWeight = FontWeight.SemiBold),
    titleMedium = TextStyle(fontFamily = FontFamily.SansSerif, fontSize = 17.sp, lineHeight = 25.sp, fontWeight = FontWeight.SemiBold),
    bodyLarge = TextStyle(fontFamily = FontFamily.SansSerif, fontSize = 16.sp, lineHeight = 24.sp),
    bodyMedium = TextStyle(fontFamily = FontFamily.SansSerif, fontSize = 15.sp, lineHeight = 23.sp),
    bodySmall = TextStyle(fontFamily = FontFamily.SansSerif, fontSize = 13.sp, lineHeight = 20.sp),
    labelLarge = TextStyle(fontFamily = FontFamily.SansSerif, fontSize = 14.sp, lineHeight = 20.sp, fontWeight = FontWeight.SemiBold),
    labelMedium = TextStyle(fontFamily = FontFamily.SansSerif, fontSize = 12.sp, lineHeight = 18.sp, fontWeight = FontWeight.Medium),
    labelSmall = TextStyle(fontFamily = FontFamily.SansSerif, fontSize = 11.sp, lineHeight = 16.sp)
)

@Composable fun RideTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = lightColorScheme(
            primary = Brand, onPrimary = Color.White, primaryContainer = BrandSoft, onPrimaryContainer = Brand,
            secondary = Brand, onSecondary = Color.White, secondaryContainer = BrandSoft, onSecondaryContainer = Brand,
            background = Canvas, onBackground = TextPrimary, surface = CardSurface, onSurface = TextPrimary,
            surfaceVariant = Canvas, onSurfaceVariant = TextSecondary, surfaceContainer = CardSurface,
            outline = TextSecondary, outlineVariant = Border, error = Danger, onError = Color.White
        ),
        typography = RideTypography,
        shapes = Shapes(RoundedCornerShape(8.dp), RoundedCornerShape(12.dp), RoundedCornerShape(14.dp), RoundedCornerShape(18.dp), RoundedCornerShape(20.dp)),
        content = content
    )
}
