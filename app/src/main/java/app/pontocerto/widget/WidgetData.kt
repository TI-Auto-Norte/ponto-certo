package app.pontocerto.widget

import android.content.Context
import android.content.res.Configuration
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Shader
import android.os.Build
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import app.pontocerto.PontoApp
import app.pontocerto.data.Settings
import app.pontocerto.data.ThemeMode
import app.pontocerto.domain.MoodState
import app.pontocerto.domain.Slot
import app.pontocerto.domain.WorkDay
import app.pontocerto.domain.WorkDayCalculator
import app.pontocerto.domain.mood
import app.pontocerto.domain.workedMillis
import app.pontocerto.ui.theme.Palettes
import java.time.LocalDateTime

/** Cores do widget, derivadas do tema escolhido no app (mesmo visual do cartão principal). */
data class WidgetColors(
    val hero: List<Color>,
    val content: Color,
) {
    val muted: Color get() = content.copy(alpha = 0.72f)
    val chip: Color get() = if (content == Color.White) Color.White.copy(alpha = 0.14f) else content.copy(alpha = 0.07f)
    val success = Color(0xFF3DDC97)
    val warning = Color(0xFFFFC145)
    val danger = Color(0xFFFF5C7A)

    companion object {
        fun from(context: Context, s: Settings): WidgetColors {
            val dark = when (s.themeMode) {
                ThemeMode.DARK -> true
                ThemeMode.LIGHT -> false
                ThemeMode.SYSTEM -> (context.resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK) ==
                    Configuration.UI_MODE_NIGHT_YES
            }
            val p = Palettes.byId(s.themeId)
            if (p.dynamic && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                val sc = if (dark) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
                return WidgetColors(listOf(sc.primaryContainer, sc.tertiaryContainer), sc.onPrimaryContainer)
            }
            return if (dark) WidgetColors(p.gradient, Color.White)
            else WidgetColors(p.lightHero ?: p.gradient, p.lightHeroContent)
        }
    }

    /** Fundo em degradê com cantos arredondados, no tamanho exato do widget. */
    fun background(widthPx: Int, heightPx: Int, radiusPx: Float): Bitmap {
        val w = widthPx.coerceIn(8, 1400)
        val h = heightPx.coerceIn(8, 1000)
        val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val colors = (if (hero.size == 1) hero + hero else hero).map { it.toArgb() }.toIntArray()
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = LinearGradient(0f, 0f, w.toFloat(), h.toFloat(), colors, null, Shader.TileMode.CLAMP)
        }
        Canvas(bmp).drawRoundRect(RectF(0f, 0f, w.toFloat(), h.toFloat()), radiusPx, radiusPx, paint)
        // Brilho suave no canto superior, como no cartão do app.
        val glow = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = android.graphics.RadialGradient(
                0f, 0f, maxOf(w, h) * 0.9f,
                intArrayOf(Color.White.copy(alpha = if (content == Color.White) 0.16f else 0.45f).toArgb(), 0),
                null, Shader.TileMode.CLAMP,
            )
        }
        Canvas(bmp).drawRoundRect(RectF(0f, 0f, w.toFloat(), h.toFloat()), radiusPx, radiusPx, glow)
        return bmp
    }
}

data class WidgetData(
    val settings: Settings,
    val day: WorkDay,
    val expected: Map<Slot, LocalDateTime>,
    val now: LocalDateTime,
    val colors: WidgetColors,
    /** false só nas pré-visualizações: cronômetro parado no valor exato. */
    val live: Boolean = true,
) {
    val mood: MoodState get() = day.mood(now)
    val workedMillis: Long get() = day.workedMillis(now)

    companion object {
        suspend fun load(context: Context): WidgetData {
            val app = context.applicationContext as PontoApp
            val s = app.settingsStore.current()
            val now = LocalDateTime.now()
            val today = now.toLocalDate()
            val punches = app.repository.day(today)
            val expected = app.scheduler.effectiveExpected(s, today, punches)
            val day = WorkDayCalculator.compute(s, today, punches, now, expected)
            return WidgetData(s, day, expected, now, WidgetColors.from(context, s))
        }
    }
}
