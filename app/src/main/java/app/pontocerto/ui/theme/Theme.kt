package app.pontocerto.ui.theme

import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.pontocerto.data.ThemeMode

data class Extra(
    /** Degradê de destaque (gráficos, barras de progresso). */
    val gradient: List<Color>,
    val dark: Boolean,
    val success: Color,
    val warning: Color,
    val danger: Color,
    val ringAccent: Color? = null,
    /** Cartão principal (fundo, texto e anel). */
    val hero: List<Color> = gradient,
    val heroContent: Color = Color.White,
    val heroRing: List<Color> = listOf(Color.White, ringAccent ?: Color.White.copy(alpha = 0.7f)),
    /** Botão principal. */
    val button: List<Color> = gradient,
    /** Degradê de fundo da tela (null = cor sólida). */
    val backdrop: List<Color>? = null,
)

val LocalExtra = staticCompositionLocalOf {
    Extra(listOf(Color.Cyan, Color.Magenta), true, Color.Green, Color.Yellow, Color.Red)
}

private val base = Typography()
private val AppTypography = Typography(
    displayLarge = base.displayLarge.copy(fontWeight = FontWeight.Black, letterSpacing = (-1.5).sp),
    displayMedium = base.displayMedium.copy(fontWeight = FontWeight.Black, letterSpacing = (-1).sp),
    displaySmall = base.displaySmall.copy(fontWeight = FontWeight.ExtraBold, letterSpacing = (-0.5).sp),
    headlineLarge = base.headlineLarge.copy(fontWeight = FontWeight.ExtraBold),
    headlineMedium = base.headlineMedium.copy(fontWeight = FontWeight.ExtraBold),
    headlineSmall = base.headlineSmall.copy(fontWeight = FontWeight.Bold),
    titleLarge = base.titleLarge.copy(fontWeight = FontWeight.Bold),
    titleMedium = base.titleMedium.copy(fontWeight = FontWeight.SemiBold),
    labelLarge = base.labelLarge.copy(fontWeight = FontWeight.SemiBold),
    labelSmall = base.labelSmall.copy(fontWeight = FontWeight.SemiBold, letterSpacing = 1.2.sp),
)

/** Números com largura fixa, para os relógios não "pularem". */
val Tabular = TextStyle(fontFeatureSettings = "tnum")

private val AppShapes = Shapes(
    extraSmall = RoundedCornerShape(8.dp),
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(18.dp),
    large = RoundedCornerShape(26.dp),
    extraLarge = RoundedCornerShape(32.dp),
)

@Composable
fun PontoTheme(paletteId: String, mode: ThemeMode, content: @Composable () -> Unit) {
    val dark = when (mode) {
        ThemeMode.SYSTEM -> isSystemInDarkTheme()
        ThemeMode.DARK -> true
        ThemeMode.LIGHT -> false
    }
    val palette = Palettes.byId(paletteId)
    val ctx = LocalContext.current
    val scheme = if (palette.dynamic && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
        if (dark) dynamicDarkColorScheme(ctx) else dynamicLightColorScheme(ctx)
    } else palette.scheme(dark)

    val gradient = if (palette.dynamic) listOf(scheme.primary, scheme.tertiary) else palette.gradient
    val extra = Extra(
        gradient = gradient,
        dark = dark,
        success = if (dark) Color(0xFF3DDC97) else Color(0xFF0E9F6E),
        warning = if (dark) Color(0xFFFFC145) else Color(0xFFB7791F),
        danger = if (dark) Color(0xFFFF5C7A) else Color(0xFFD7263D),
        ringAccent = palette.ringAccent,
        hero = (if (!dark) palette.lightHero else null) ?: gradient,
        heroContent = if (!dark) palette.lightHeroContent else Color.White,
        heroRing = (if (!dark) palette.lightHeroRing else null)
            ?: listOf(Color.White, palette.ringAccent ?: Color.White.copy(alpha = 0.7f)),
        button = (if (!dark) palette.lightButton else null) ?: gradient,
        backdrop = if (!dark) palette.lightBackdrop else null,
    )
    CompositionLocalProvider(LocalExtra provides extra) {
        MaterialTheme(colorScheme = scheme, typography = AppTypography, shapes = AppShapes, content = content)
    }
}
