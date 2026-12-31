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

// ShiJian-inspired pale surfaces; deep blue is reserved for actions and selection.
val MintSoft = Color(0xFFF3F9F6)
val SkyMist = Color(0xFFF1F6FC)
val Brand = Color(0xFF4F72AA)
val BrandSoft = Color(0xFFEDF3FB)
val ButterSoft = Color(0xFFFFF7DE)
val LavenderSoft = Color(0xFFF2EEFC)
val PeachSoft = Color(0xFFFFF1E9)
val TextPrimary = Color(0xFF283449)
val TextSecondary = Color(0xFF5C6E82)
val Canvas = Color(0xFFF7F8FA)
val CardSurface = Color(0xFFFFFFFF)
val Border = Color(0xFFECEEF1)
val FixedAreaSurface = Color(0xFFE1EAF5)
val DemandGroupSurface = Color(0xFFE6EFF7)
val OutboundSurface = Color(0xFFF3F7FD)
val DemandOutline = Color(0xFFBCCEDD)
val DeletionSurface = Color(0xFFDEDEDE)
val DeletionOutline = Color.Black
val ReturnSurface = Color(0xFFE8F5EF)
val ChatInputSurface = Color(0xFFF5F5F5)
val ChatRecordingBubble = Color(0xFF98E861)
val Success = Color(0xFF28754F)
val Attention = Color(0xFF4F72AA)
val Danger = Color(0xFFBA1A1A)
val DriverWarm = Color(0xFFA85A14)
val PassengerSurfaces = listOf(BrandSoft, ReturnSurface, ButterSoft, LavenderSoft)

object RideShape {
    val sheet = 28.dp
    val field = 20.dp
    val bubble = 18.dp
    val order = 22.dp
    val toolbar = 12.dp
}

object RideSpace {
    val matchedBorder=2.dp
    val page = 16.dp
    val card = 16.dp
    val gap = 12.dp
    val small = 8.dp
    val control = 48.dp
    val toolbarVisual = 36.dp
    val composerHandle = 20.dp
    val composerLift = 24.dp
    val composerInset = 8.dp
    val composerPublishGap = 8.dp
    val composerCardGap = 16.dp
    const val composerExpandedFraction = .66f
    val routeStroke = 5.dp
    val deletionBorder = 3.dp
    val searchHeight = 64.dp
    val regionListHeight = 260.dp
    val regionSearchHeight = 96.dp
    val transferListHeight = 240.dp
    val searchResultsHeight = 240.dp
}

object RideMotion {
    const val deleteHighlight = 220
    const val deleteCollapse = 360
}

private val RideTypography = Typography(
    displaySmall = TextStyle(fontFamily = FontFamily.SansSerif, fontSize = 28.sp, lineHeight = 36.sp, fontWeight = FontWeight.Bold),
    headlineSmall = TextStyle(fontFamily = FontFamily.SansSerif, fontSize = 23.sp, lineHeight = 30.sp, fontWeight = FontWeight.Bold),
    titleLarge = TextStyle(fontFamily = FontFamily.SansSerif, fontSize = 21.sp, lineHeight = 28.sp, fontWeight = FontWeight.SemiBold),
    titleMedium = TextStyle(fontFamily = FontFamily.SansSerif, fontSize = 17.sp, lineHeight = 25.sp, fontWeight = FontWeight.SemiBold),
    bodyLarge = TextStyle(fontFamily = FontFamily.SansSerif, fontSize = 16.sp, lineHeight = 24.sp),
    bodyMedium = TextStyle(fontFamily = FontFamily.SansSerif, fontSize = 15.sp, lineHeight = 23.sp),
    bodySmall = TextStyle(fontFamily = FontFamily.SansSerif, fontSize = 14.sp, lineHeight = 21.sp),
    labelLarge = TextStyle(fontFamily = FontFamily.SansSerif, fontSize = 14.sp, lineHeight = 20.sp, fontWeight = FontWeight.SemiBold),
    labelMedium = TextStyle(fontFamily = FontFamily.SansSerif, fontSize = 12.sp, lineHeight = 18.sp, fontWeight = FontWeight.Medium),
    labelSmall = TextStyle(fontFamily = FontFamily.SansSerif, fontSize = 12.sp, lineHeight = 18.sp)
)

@Composable fun RideTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = lightColorScheme(
            primary = Brand, onPrimary = Color.White, primaryContainer = BrandSoft, onPrimaryContainer = Brand,
            secondary = Brand, onSecondary = Color.White, secondaryContainer = BrandSoft, onSecondaryContainer = Brand,
            background = Canvas, onBackground = TextPrimary, surface = CardSurface, onSurface = TextPrimary,
            surfaceVariant = Canvas, onSurfaceVariant = TextSecondary, surfaceContainer = CardSurface, surfaceContainerLow = Canvas, surfaceContainerHigh = CardSurface, surfaceContainerHighest = SkyMist,
            surfaceContainerLowest = CardSurface, surfaceTint = CardSurface, tertiary = Success, tertiaryContainer = MintSoft, onTertiaryContainer = TextPrimary,
            outline = TextSecondary, outlineVariant = Border, error = Danger, onError = Color.White
        ),
        typography = RideTypography,
        shapes = Shapes(RoundedCornerShape(12.dp), RoundedCornerShape(18.dp), RoundedCornerShape(22.dp), RoundedCornerShape(26.dp), RoundedCornerShape(28.dp)),
        content = content
    )
}
