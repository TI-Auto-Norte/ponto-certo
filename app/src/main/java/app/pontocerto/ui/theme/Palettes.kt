package app.pontocerto.ui.theme

import androidx.compose.material3.ColorScheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.ui.graphics.Color

/** Um "layout de cores" escolhível nas configurações. */
data class AppPalette(
    val id: String,
    val name: String,
    val tagline: String,
    val primary: Color,
    val secondary: Color,
    val tertiary: Color,
    val darkBg: Color,
    val darkSurface: Color,
    val lightBg: Color,
    val gradient: List<Color>,
    val dynamic: Boolean = false,
    /** Cores exatas para o modo claro (quando a marca já é escura, não escurecer de novo). */
    val lightPrimary: Color? = null,
    val lightSecondary: Color? = null,
    /** Cor de destaque do anel de progresso no cartão principal. */
    val ringAccent: Color? = null,
    // ---- Estilo "vidro" do modo claro (Halo, Bem-estar, Halden) ----
    /** Degradê do fundo da tela no modo claro (null = cor sólida [lightBg]). */
    val lightBackdrop: List<Color>? = null,
    /** Opacidade dos cartões no modo claro (< 1 = vidro translúcido). */
    val lightCardAlpha: Float = 1f,
    /** Cartão principal no modo claro: degradê, cor do texto e cores do anel. */
    val lightHero: List<Color>? = null,
    val lightHeroContent: Color = Color.White,
    val lightHeroRing: List<Color>? = null,
    /** Botão principal no modo claro. */
    val lightButton: List<Color>? = null,
    /** Cor do texto principal no modo claro. */
    val lightText: Color = Color(0xFF111522),
    val lightTextMuted: Color = Color(0xFF545C70),
) {
    fun scheme(dark: Boolean): ColorScheme = if (dark) darkColorScheme(
        primary = primary,
        onPrimary = onColor(primary),
        primaryContainer = primary.copy(alpha = 0.22f).compositeOver(darkSurface),
        onPrimaryContainer = Color.White,
        secondary = secondary,
        onSecondary = onColor(secondary),
        secondaryContainer = secondary.copy(alpha = 0.22f).compositeOver(darkSurface),
        onSecondaryContainer = Color.White,
        tertiary = tertiary,
        onTertiary = onColor(tertiary),
        background = darkBg,
        onBackground = Color(0xFFE8ECF6),
        surface = darkBg,
        onSurface = Color(0xFFE8ECF6),
        surfaceVariant = darkSurface.lighten(0.06f),
        onSurfaceVariant = Color(0xFFA6AFC4),
        surfaceContainerLowest = darkBg,
        surfaceContainerLow = darkSurface.darken(0.03f),
        surfaceContainer = darkSurface,
        surfaceContainerHigh = darkSurface.lighten(0.04f),
        surfaceContainerHighest = darkSurface.lighten(0.08f),
        outline = Color(0xFF3A4360),
        outlineVariant = Color(0xFF262D44),
        error = Color(0xFFFF5C7A),
        onError = Color.Black,
    ) else lightColorScheme(
        primary = lightPrimary ?: primary.darken(0.18f),
        onPrimary = Color.White,
        primaryContainer = (lightPrimary ?: primary).copy(alpha = 0.14f).compositeOver(Color.White),
        onPrimaryContainer = (lightPrimary ?: primary).darken(0.45f),
        secondary = lightSecondary ?: secondary.darken(0.15f),
        onSecondary = Color.White,
        secondaryContainer = (lightSecondary ?: secondary).copy(alpha = 0.14f).compositeOver(Color.White),
        onSecondaryContainer = (lightSecondary ?: secondary).darken(0.45f),
        tertiary = tertiary.darken(0.3f),
        background = lightBg,
        onBackground = lightText,
        surface = lightBg,
        onSurface = lightText,
        surfaceVariant = if (lightCardAlpha < 1f) Color.White.copy(alpha = 0.45f) else Color(0xFFE9ECF4),
        onSurfaceVariant = lightTextMuted,
        surfaceContainerLowest = Color.White,
        surfaceContainerLow = Color(0xFFF9FAFD).copy(alpha = lightCardAlpha),
        surfaceContainer = Color.White.copy(alpha = lightCardAlpha),
        // Fundo de diálogos, calendário e relógio: sempre opaco, mesmo nos temas de cartão translúcido.
        surfaceContainerHigh = Color(0xFFF1F3F9).copy(alpha = 0.9f).compositeOver(lightBg),
        surfaceContainerHighest = if (lightCardAlpha < 1f) Color.White.copy(alpha = 0.7f) else Color(0xFFE9ECF4),
        outline = Color(0xFFC4CAD8),
        outlineVariant = if (lightCardAlpha < 1f) Color.White.copy(alpha = 0.7f) else Color(0xFFE1E5EE),
        error = Color(0xFFD7263D),
    )
}

private fun onColor(c: Color): Color =
    if (0.299 * c.red + 0.587 * c.green + 0.114 * c.blue > 0.6) Color(0xFF0A0D16) else Color.White

fun Color.compositeOver(bg: Color): Color {
    val a = alpha
    return Color(red * a + bg.red * (1 - a), green * a + bg.green * (1 - a), blue * a + bg.blue * (1 - a), 1f)
}

fun Color.lighten(f: Float) = Color(red + (1 - red) * f, green + (1 - green) * f, blue + (1 - blue) * f, alpha)
fun Color.darken(f: Float) = Color(red * (1 - f), green * (1 - f), blue * (1 - f), alpha)

object Palettes {
    val all = listOf(
        // Inspirado na identidade visual da Auto Norte (autonorte.com.br):
        // azul-marinho #073271, azul #3D5F90, vermelho #D62839 e off-white #F6F5F1.
        AppPalette(
            "autonorte", "Auto Norte", "Azul-marinho e vermelho da marca",
            primary = Color(0xFF6E9BE8), secondary = Color(0xFFFF4A5C), tertiary = Color(0xFF3D5F90),
            darkBg = Color(0xFF040C1C), darkSurface = Color(0xFF0B1A33), lightBg = Color(0xFFF6F5F1),
            gradient = listOf(Color(0xFF041D45), Color(0xFF073271), Color(0xFF3D5F90)),
            lightPrimary = Color(0xFF073271), lightSecondary = Color(0xFFD62839),
            ringAccent = Color(0xFFFF3B4E),
        ),
        // Inspirado em "Halo Weather App" (Dribbble): céu pastel, vidro e sol dourado.
        AppPalette(
            "halo", "Halo", "Céu pastel, vidro e sol dourado",
            primary = Color(0xFF6CC0EE), secondary = Color(0xFFF2BA46), tertiary = Color(0xFFC46FA6),
            darkBg = Color(0xFF07131F), darkSurface = Color(0xFF0F2133), lightBg = Color(0xFFDCEEF6),
            gradient = listOf(Color(0xFF3E9DC7), Color(0xFF7BCAE5)),
            lightPrimary = Color(0xFF2F8FC4), lightSecondary = Color(0xFFE0A21F),
            ringAccent = Color(0xFFF2BA46),
            lightBackdrop = listOf(Color(0xFFD6ECF7), Color(0xFFE1F2EC), Color(0xFFEDE6F8), Color(0xFFF9E6DC)),
            lightCardAlpha = 0.55f,
            lightHero = listOf(Color(0xFFF4FAFE), Color(0xFFE1F0F9), Color(0xFFFDF3DF)),
            lightHeroContent = Color(0xFF1B2A36),
            lightHeroRing = listOf(Color(0xFF58AADC), Color(0xFFF2BA46)),
            lightButton = listOf(Color(0xFF3E9DC7), Color(0xFF6CC0EE)),
            lightText = Color(0xFF1B2A36), lightTextMuted = Color(0xFF64747F),
        ),
        // Inspirado em "Health Care App – Patient Portal" (Dribbble): sálvia, vidro e preto.
        AppPalette(
            "bemestar", "Bem-estar", "Verde-sálvia, vidro e preto elegante",
            primary = Color(0xFFCDE0DC), secondary = Color(0xFF9FB8B2), tertiary = Color(0xFFE8ECEA),
            darkBg = Color(0xFF0B0E0D), darkSurface = Color(0xFF161B1A), lightBg = Color(0xFFD5E2DF),
            gradient = listOf(Color(0xFF111111), Color(0xFF3A3F3E)),
            lightPrimary = Color(0xFF111111), lightSecondary = Color(0xFF4F6B65),
            lightBackdrop = listOf(Color(0xFFCDE0DC), Color(0xFFD6DCDA), Color(0xFFE1E2DB)),
            lightCardAlpha = 0.5f,
            lightHero = listOf(Color(0xFFFFFFFF), Color(0xFFF2F6F5)),
            lightHeroContent = Color(0xFF111111),
            lightHeroRing = listOf(Color(0xFF111111), Color(0xFF4A4F4E)),
            lightButton = listOf(Color(0xFF111111), Color(0xFF111111)),
            lightText = Color(0xFF151818), lightTextMuted = Color(0xFF5B6463),
        ),
        // Inspirado em "HR Employee Mobile App – Halden" (Dribbble): índigo, branco e cartão escuro.
        AppPalette(
            "halden", "Halden", "Índigo vibrante com cartão escuro",
            primary = Color(0xFF8B7FF0), secondary = Color(0xFF2FBF85), tertiary = Color(0xFFE0A23B),
            darkBg = Color(0xFF0B0920), darkSurface = Color(0xFF161333), lightBg = Color(0xFFF4F4F7),
            gradient = listOf(Color(0xFF4B3BD6), Color(0xFF7B6EF0)),
            lightPrimary = Color(0xFF4B3BD6), lightSecondary = Color(0xFF6B5FE0),
            ringAccent = Color(0xFF8B7FF0),
            lightHero = listOf(Color(0xFF151138), Color(0xFF231C5E), Color(0xFF3F3B63)),
            lightButton = listOf(Color(0xFF4B3BD6), Color(0xFF4B3BD6)),
            lightText = Color(0xFF14132B), lightTextMuted = Color(0xFF6B6A80),
        ),
        AppPalette(
            "neon", "Neon", "Ciano e magenta elétricos",
            primary = Color(0xFF22E1FF), secondary = Color(0xFFFF3D9A), tertiary = Color(0xFFB8FF3D),
            darkBg = Color(0xFF070A12), darkSurface = Color(0xFF111726), lightBg = Color(0xFFF3F6FB),
            gradient = listOf(Color(0xFF00C6FF), Color(0xFF7B2FF7), Color(0xFFFF3D9A)),
        ),
        AppPalette(
            "aurora", "Aurora", "Violeta boreal com toque turquesa",
            primary = Color(0xFFA78BFA), secondary = Color(0xFF2DE2C4), tertiary = Color(0xFFFFD166),
            darkBg = Color(0xFF0C0A1A), darkSurface = Color(0xFF17142B), lightBg = Color(0xFFF6F4FE),
            gradient = listOf(Color(0xFF6D28D9), Color(0xFF4F46E5), Color(0xFF14B8A6)),
        ),
        AppPalette(
            "solar", "Solar", "Pôr do sol laranja e coral",
            primary = Color(0xFFFF8A3D), secondary = Color(0xFFFF4D6D), tertiary = Color(0xFFFFD23F),
            darkBg = Color(0xFF120A08), darkSurface = Color(0xFF1F1411), lightBg = Color(0xFFFFF7F2),
            gradient = listOf(Color(0xFFFF512F), Color(0xFFF09819), Color(0xFFFF4D6D)),
        ),
        AppPalette(
            "oceano", "Oceano", "Azuis profundos e serenos",
            primary = Color(0xFF4DA3FF), secondary = Color(0xFF00D4FF), tertiary = Color(0xFF7CFFCB),
            darkBg = Color(0xFF050B16), darkSurface = Color(0xFF0E1829), lightBg = Color(0xFFF2F7FD),
            gradient = listOf(Color(0xFF0F2027), Color(0xFF2C5364), Color(0xFF00B4DB)),
        ),
        AppPalette(
            "floresta", "Floresta", "Verde vivo com lima",
            primary = Color(0xFF34D399), secondary = Color(0xFFBEF264), tertiary = Color(0xFF38BDF8),
            darkBg = Color(0xFF06110C), darkSurface = Color(0xFF0F1E17), lightBg = Color(0xFFF2FAF5),
            gradient = listOf(Color(0xFF134E4A), Color(0xFF059669), Color(0xFFA3E635)),
        ),
        AppPalette(
            "grafite", "Grafite", "Minimalista com amarelo de destaque",
            primary = Color(0xFFFACC15), secondary = Color(0xFFE5E7EB), tertiary = Color(0xFFF97316),
            darkBg = Color(0xFF0B0B0C), darkSurface = Color(0xFF18181B), lightBg = Color(0xFFF7F7F8),
            gradient = listOf(Color(0xFF27272A), Color(0xFF3F3F46), Color(0xFFCA8A04)),
        ),
        AppPalette(
            "voce", "Material You", "Cores do seu papel de parede (Android 12+)",
            primary = Color(0xFF6750A4), secondary = Color(0xFF625B71), tertiary = Color(0xFF7D5260),
            darkBg = Color(0xFF141218), darkSurface = Color(0xFF211F26), lightBg = Color(0xFFFEF7FF),
            gradient = listOf(Color(0xFF6750A4), Color(0xFF7D5260)),
            dynamic = true,
        ),
    )

    fun byId(id: String) = all.firstOrNull { it.id == id } ?: all.first()
}
