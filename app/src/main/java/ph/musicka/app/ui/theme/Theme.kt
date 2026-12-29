package ph.musicka.app.ui.theme

import android.app.Activity
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.material3.Typography
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalView
import androidx.core.view.WindowCompat
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.unit.dp
import ph.musicka.app.R
import ph.musicka.app.data.settings.AppFont

// MusickaPH Obsidian + Crimson Red accent tokens.
val AccentRed = Color(0xFFE11D48)
val MusickaCrimson = Color(0xFFE11D48)
val MusickaCrimsonBright = Color(0xFFFF2E4C)
val MusickaViolet = Color(0xFFE11D48)
val MusickaCyan = Color(0xFFFF2E4C)
val MusickaBackgroundDeep = Color(0xFF180408)
val MusickaBackground = Color(0xFF180408)
val MusickaSurface = Color(0xFF09090B)
val MusickaSurfaceVariant = Color(0xFF0C0C0F)
val MusickaMutedText = Color(0xFFA7A7A7)

/**
 * Three-Layer Smoked Crimson Glass modifier for floating surfaces:
 * Floating mini-player, bottom sheets, active playing card.
 * Dynamically adjusts surface tint and highlight for Light & Dark theme contrast.
 */
fun Modifier.smokedCrimsonGlass(
    shape: Shape = RoundedCornerShape(22.dp),
    borderAlpha: Float = 0.28f,
    isDark: Boolean = true,
): Modifier {
    val bgEndColor = if (isDark) Color(0xFF09090B).copy(alpha = 0.80f) else Color(0xFFFFFFFF).copy(alpha = 0.88f)
    return this
        .border(
            width = 0.5.dp,
            brush = Brush.linearGradient(
                colors = listOf(
                    Color(0xFFE11D48).copy(alpha = borderAlpha),
                    if (isDark) Color.White.copy(alpha = 0.06f) else Color.Black.copy(alpha = 0.06f),
                    Color(0xFFE11D48).copy(alpha = borderAlpha * 0.5f),
                ),
                start = Offset.Zero,
                end = Offset.Infinite,
            ),
            shape = shape,
        )
        .background(
            brush = Brush.linearGradient(
                colors = listOf(
                    Color(0xFFE11D48).copy(alpha = if (isDark) 0.10f else 0.05f),
                    bgEndColor,
                ),
                start = Offset.Zero,
                end = Offset.Infinite,
            ),
            shape = shape,
        )
}

private val DarkColors = darkColorScheme(
    primary = MusickaCrimson,
    onPrimary = Color.White,
    secondary = MusickaCrimsonBright,
    onSecondary = Color.White,
    tertiary = MusickaCrimsonBright,
    onTertiary = Color.White,
    background = MusickaBackground,
    onBackground = Color.White,
    surface = MusickaSurface,
    onSurface = Color.White,
    surfaceVariant = MusickaSurfaceVariant,
    onSurfaceVariant = MusickaMutedText,
    outline = Color(0x30E11D48),
    surfaceContainerLowest = MusickaBackgroundDeep,
    surfaceContainerLow = MusickaBackground,
    surfaceContainer = MusickaSurface,
    surfaceContainerHigh = MusickaSurfaceVariant,
    surfaceContainerHighest = Color(0xFF18181D),
)

// Centralized Warm Editorial Light Mode palette tokens:
val WarmLightBackground = Color(0xFFF7F5F0)
val WarmLightSurface = Color(0xFFFFFEFA)
val WarmLightSurfaceVariant = Color(0xFFF0EEE8)
val WarmLightTextPrimary = Color(0xFF242321)
val WarmLightTextSecondary = Color(0xFF77736D)
val WarmLightAccent = Color(0xFFA93443)
val WarmLightAccentTint = Color(0xFFF6E7E9)
val WarmLightDivider = Color(0xFFE7E3DC)

private val LightColors = lightColorScheme(
    primary = WarmLightAccent,
    onPrimary = Color.White,
    secondary = WarmLightAccent,
    onSecondary = Color.White,
    tertiary = WarmLightAccent,
    onTertiary = Color.White,
    background = WarmLightBackground,
    onBackground = WarmLightTextPrimary,
    surface = WarmLightSurface,
    onSurface = WarmLightTextPrimary,
    surfaceVariant = WarmLightSurfaceVariant,
    onSurfaceVariant = WarmLightTextSecondary,
    outline = WarmLightDivider,
    surfaceContainerLowest = Color(0xFFFFFFFF),
    surfaceContainerLow = WarmLightSurface,
    surfaceContainer = WarmLightSurfaceVariant,
    surfaceContainerHigh = Color(0xFFEBE8DF),
    surfaceContainerHighest = WarmLightAccentTint,
)

/**
 * SF Pro Display, the face Apple Music itself is set in, drawn one weight
 * lighter than it is asked for.
 *
 * Measured against Apple Music's own screens, every weight here came out a
 * cut heavier than the same text there: its titles are Semibold where these
 * asked for Bold, its metadata Medium where these asked for Semibold. The
 * shift is made once, in the family, so it reaches the type scale and every
 * weight set in place alike and keeps the steps between them: Heavy draws
 * Bold, Bold draws Semibold, Semibold draws Medium, Medium draws Regular.
 * Regular stays Regular — no lighter cut is bundled, and Apple's body text is
 * Regular too. A FontWeight in this app therefore names the step it sits at in
 * the scale, not the cut it draws.
 *
 * Compose synthesises nothing, so a weight outside these falls back to the
 * nearest one listed.
 */
val SFProDisplay = FontFamily(
    Font(R.font.sf_pro_display_regular, FontWeight.W400),
    Font(R.font.sf_pro_display_regular, FontWeight.W500),
    Font(R.font.sf_pro_display_medium, FontWeight.W600),
    Font(R.font.sf_pro_display_semibold, FontWeight.W700),
    Font(R.font.sf_pro_display_bold, FontWeight.W800),
)

/*
 * Letter spacing measured off Apple Music's own screens: the spacing the
 * bundled Display cut needs, at the weight it draws, to set a line to the
 * width Apple sets it. Apple sets text under 20pt in SF Pro Text, which is
 * spaced looser than Display, so the small sizes open up — about +0.25 to
 * +0.4 at 12 to 14 — and the spacing closes as the size grows, to just under
 * nothing for semibold titles at 18 to 24. The large titles had nothing to
 * measure against and follow the same trend.
 */
private val BitChordTypography = Typography(
    displayLarge = TextStyle(fontWeight = FontWeight.W800, fontSize = 34.sp, letterSpacing = (-0.5).sp),
    headlineLarge = TextStyle(fontWeight = FontWeight.W800, fontSize = 30.sp, letterSpacing = (-0.4).sp),
    headlineMedium = TextStyle(fontWeight = FontWeight.W700, fontSize = 22.sp, letterSpacing = (-0.25).sp),
    titleLarge = TextStyle(fontWeight = FontWeight.W700, fontSize = 20.sp, letterSpacing = (-0.2).sp),
    titleMedium = TextStyle(fontWeight = FontWeight.W600, fontSize = 16.sp, letterSpacing = 0.05.sp),
    bodyLarge = TextStyle(fontWeight = FontWeight.W400, fontSize = 16.sp, letterSpacing = 0.2.sp),
    bodyMedium = TextStyle(fontWeight = FontWeight.W400, fontSize = 14.sp, letterSpacing = 0.3.sp),
    labelMedium = TextStyle(fontWeight = FontWeight.W600, fontSize = 12.sp, letterSpacing = 0.25.sp),
    labelSmall = TextStyle(fontWeight = FontWeight.W600, fontSize = 11.sp, letterSpacing = 0.3.sp),
).withFamily(SFProDisplay)

/**
 * SF Pro Display as the app first shipped it, before [SFProDisplay] moved every
 * weight a cut lighter: each weight draws its own cut, Heavy included. Kept for
 * [AppFont.LEGACY].
 */
val SFProDisplayLegacy = FontFamily(
    Font(R.font.sf_pro_display_regular, FontWeight.W400),
    Font(R.font.sf_pro_display_medium, FontWeight.W500),
    Font(R.font.sf_pro_display_semibold, FontWeight.W600),
    Font(R.font.sf_pro_display_bold, FontWeight.W700),
    Font(R.font.sf_pro_display_heavy, FontWeight.W800),
)

// Heavy, tight typography — the original scale [AppFont.LEGACY] restores.
private val LegacyTypography = Typography(
    displayLarge = TextStyle(fontWeight = FontWeight.W800, fontSize = 34.sp, letterSpacing = (-0.8).sp),
    headlineLarge = TextStyle(fontWeight = FontWeight.W800, fontSize = 30.sp, letterSpacing = (-0.7).sp),
    headlineMedium = TextStyle(fontWeight = FontWeight.W700, fontSize = 22.sp, letterSpacing = (-0.4).sp),
    titleLarge = TextStyle(fontWeight = FontWeight.W700, fontSize = 20.sp, letterSpacing = (-0.3).sp),
    titleMedium = TextStyle(fontWeight = FontWeight.W600, fontSize = 16.sp, letterSpacing = (-0.2).sp),
    bodyLarge = TextStyle(fontWeight = FontWeight.W400, fontSize = 16.sp),
    bodyMedium = TextStyle(fontWeight = FontWeight.W400, fontSize = 14.sp),
    labelMedium = TextStyle(fontWeight = FontWeight.W600, fontSize = 12.sp),
    labelSmall = TextStyle(fontWeight = FontWeight.W600, fontSize = 11.sp),
).withFamily(SFProDisplayLegacy)

/**
 * Vazirmatn for Persian UI, where SF Pro Display lacks Arabic-script glyphs.
 * Letter spacing stays at 0 so cursive Persian letters stay joined cleanly.
 */
val Vazirmatn = FontFamily(
    Font(R.font.vazirmatn_regular, FontWeight.W400),
    Font(R.font.vazirmatn_medium, FontWeight.W500),
    Font(R.font.vazirmatn_semibold, FontWeight.W600),
    Font(R.font.vazirmatn_bold, FontWeight.W700),
    Font(R.font.vazirmatn_extrabold, FontWeight.W800),
)

private val VazirmatnTypography = Typography(
    displayLarge = TextStyle(fontWeight = FontWeight.W800, fontSize = 34.sp),
    headlineLarge = TextStyle(fontWeight = FontWeight.W800, fontSize = 30.sp),
    headlineMedium = TextStyle(fontWeight = FontWeight.W700, fontSize = 22.sp),
    titleLarge = TextStyle(fontWeight = FontWeight.W700, fontSize = 20.sp),
    titleMedium = TextStyle(fontWeight = FontWeight.W600, fontSize = 16.sp),
    bodyLarge = TextStyle(fontWeight = FontWeight.W400, fontSize = 16.sp),
    bodyMedium = TextStyle(fontWeight = FontWeight.W400, fontSize = 14.sp),
    labelMedium = TextStyle(fontWeight = FontWeight.W600, fontSize = 12.sp),
    labelSmall = TextStyle(fontWeight = FontWeight.W600, fontSize = 11.sp),
).withFamily(Vazirmatn)

/** Applies [family] to every style in the scale, so nothing is left on Roboto. */
private fun Typography.withFamily(family: FontFamily) = Typography(
    displayLarge = displayLarge.copy(fontFamily = family),
    displayMedium = displayMedium.copy(fontFamily = family),
    displaySmall = displaySmall.copy(fontFamily = family),
    headlineLarge = headlineLarge.copy(fontFamily = family),
    headlineMedium = headlineMedium.copy(fontFamily = family),
    headlineSmall = headlineSmall.copy(fontFamily = family),
    titleLarge = titleLarge.copy(fontFamily = family),
    titleMedium = titleMedium.copy(fontFamily = family),
    titleSmall = titleSmall.copy(fontFamily = family),
    bodyLarge = bodyLarge.copy(fontFamily = family),
    bodyMedium = bodyMedium.copy(fontFamily = family),
    bodySmall = bodySmall.copy(fontFamily = family),
    labelLarge = labelLarge.copy(fontFamily = family),
    labelMedium = labelMedium.copy(fontFamily = family),
    labelSmall = labelSmall.copy(fontFamily = family),
)

private val AmoledDarkColors = DarkColors.copy(
    background = Color.Black,
    surfaceContainerLowest = Color.Black,
    surfaceContainerLow = Color.Black,
)

@Composable
fun BitChordTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    font: AppFont = AppFont.DEFAULT,
    amoledBlack: Boolean = false,
    content: @Composable () -> Unit,
) {
    val isPersian = LocalConfiguration.current.locales.get(0)?.language == "fa"
    MaterialTheme(
        colorScheme = when {
            darkTheme && amoledBlack -> AmoledDarkColors
            darkTheme -> DarkColors
            else -> LightColors
        },
        typography = when {
            isPersian -> VazirmatnTypography
            font == AppFont.LEGACY -> LegacyTypography
            else -> BitChordTypography
        },
        content = content,
    )
}

/**
 * Draws the status and navigation bar glyphs dark or light.
 *
 * `enableEdgeToEdge()` decides this from the *system* dark-mode setting, which
 * is the wrong input the moment the in-app theme disagrees with it: Light theme
 * on a phone in dark mode left white icons on a white bar, invisible. The bars
 * have to follow the content the app is actually painting. The player supplies
 * its own stable light-icon value and paints contrast behind it; every other
 * surface follows the theme. Hence a parameter rather than reading it here.
 */
@Composable
fun SystemBarIcons(dark: Boolean) {
    val view = LocalView.current
    if (view.isInEditMode) return
    val window = findWindow(view) ?: return
    SideEffect {
        WindowCompat.getInsetsController(window, view).apply {
            isAppearanceLightStatusBars = dark
            isAppearanceLightNavigationBars = dark
        }
    }
}

