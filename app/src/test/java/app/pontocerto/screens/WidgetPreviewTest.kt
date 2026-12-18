package app.pontocerto.screens

import android.graphics.drawable.GradientDrawable
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.TextView
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.glance.appwidget.ExperimentalGlanceRemoteViewsApi
import androidx.glance.appwidget.GlanceRemoteViews
import app.cash.paparazzi.DeviceConfig
import app.cash.paparazzi.Paparazzi
import app.pontocerto.data.Punch
import app.pontocerto.data.PunchSource
import app.pontocerto.data.Settings
import app.pontocerto.domain.Slot
import app.pontocerto.domain.WorkDayCalculator
import app.pontocerto.domain.toEpochMillis
import app.pontocerto.domain.toLocalDateTime
import app.pontocerto.ui.theme.Palettes
import app.pontocerto.widget.DayContent
import app.pontocerto.widget.SmallContent
import app.pontocerto.widget.WidgetColors
import app.pontocerto.widget.WidgetData
import kotlinx.coroutines.runBlocking
import org.junit.Rule
import org.junit.Test
import java.time.LocalDate
import java.time.LocalTime

/** Pré-visualizações dos widgets: `./gradlew recordPaparazziDebug --tests '*WidgetPreviewTest*'`. */
@OptIn(ExperimentalGlanceRemoteViewsApi::class)
class WidgetPreviewTest {
    @get:Rule
    val paparazzi = Paparazzi(deviceConfig = DeviceConfig.PIXEL_6.copy(screenHeight = 3000), maxPercentDifference = 0.1)

    private val date = LocalDate.of(2026, 12, 18)

    private fun data(themeId: String, dark: Boolean, now: LocalTime, vararg times: LocalTime): WidgetData {
        val s = Settings(themeId = themeId)
        val punches = times.mapIndexed { i, t -> Punch(id = i + 1L, timestamp = date.atTime(t).toEpochMillis(), source = PunchSource.EMAIL) }
        val n = date.atTime(now)
        val exp = WorkDayCalculator.expectedTimes(s, date).toMutableMap()
        punches.getOrNull(1)?.let { exp[Slot.VOLTA_ALMOCO] = it.timestamp.toLocalDateTime().plusMinutes(s.lunchMinutes.toLong()) }
        WorkDayCalculator.compute(s, date, punches, n).predictedExit?.let { if (punches.isNotEmpty()) exp[Slot.SAIDA] = it }
        val day = WorkDayCalculator.compute(s, date, punches, n, exp)
        val p = Palettes.byId(themeId)
        val colors = if (dark) WidgetColors(p.gradient, androidx.compose.ui.graphics.Color.White)
        else WidgetColors(p.lightHero ?: p.gradient, p.lightHeroContent)
        return WidgetData(s, day, exp, n, colors, live = false)
    }

    private fun widget(w: Int, h: Int, content: @Composable () -> Unit): View = runBlocking {
        val ctx = paparazzi.context
        val rv = GlanceRemoteViews().compose(ctx, DpSize(w.dp, h.dp)) { content() }.remoteViews
        val v = rv.apply(ctx, FrameLayout(ctx))
        FrameLayout(ctx).apply { addView(v, FrameLayout.LayoutParams(dp(w), dp(h))) }
    }

    private fun dp(v: Int) = (v * paparazzi.context.resources.displayMetrics.density).toInt()

    private fun label(text: String) = TextView(paparazzi.context).apply {
        this.text = text
        setTextColor(0xFFFFFFFF.toInt())
        textSize = 13f
        setShadowLayer(4f, 0f, 1f, 0x99000000.toInt())
        setPadding(0, dp(14), 0, dp(6))
    }

    private fun screen(vararg items: Pair<String, View>): View {
        val ctx = paparazzi.context
        val col = LinearLayout(ctx).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_HORIZONTAL
            setPadding(dp(16), dp(16), dp(16), dp(24))
            background = GradientDrawable(
                GradientDrawable.Orientation.TL_BR,
                intArrayOf(0xFF2B3A55.toInt(), 0xFF5E4B8B.toInt(), 0xFFC0748F.toInt()),
            )
        }
        items.forEach { (title, v) ->
            col.addView(label(title))
            col.addView(v, LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT))
        }
        return col
    }

    private fun t(h: Int, m: Int): LocalTime = LocalTime.of(h, m)

    @Test fun medio_autonorte_humores() {
        val emDia = data("autonorte", true, t(15, 42), t(7, 58), t(12, 3), t(13, 1))
        val naHora = data("autonorte", true, t(12, 58), t(7, 58), t(12, 3))
        val atrasado = data("autonorte", true, t(13, 15), t(7, 58), t(12, 3))
        val muito = data("autonorte", true, t(13, 50), t(7, 58), t(12, 3))
        paparazzi.snapshot(
            screen(
                "😊  Em dia" to widget(330, 150) { DayContent(emDia) },
                "😐  Na hora de bater" to widget(330, 150) { DayContent(naHora) },
                "😠  Atrasado (até 30 min)" to widget(330, 150) { DayContent(atrasado) },
                "🤬  Atrasado mais de 30 min" to widget(330, 150) { DayContent(muito) },
            )
        )
    }

    @Test fun pequeno_e_temas() {
        val d1 = data("autonorte", true, t(15, 42), t(7, 58), t(12, 3), t(13, 1))
        val d2 = data("halo", false, t(15, 42), t(7, 58), t(12, 3), t(13, 1))
        val d3 = data("halden", false, t(12, 58), t(7, 58), t(12, 3))
        val d4 = data("bemestar", false, t(18, 30), t(7, 58), t(12, 3), t(13, 1), t(17, 52))
        paparazzi.snapshot(
            screen(
                "Pequeno (2×1) · Auto Norte" to widget(200, 64) { SmallContent(d1) },
                "Pequeno (2×1) · Halden, na hora" to widget(200, 64) { SmallContent(d3) },
                "Médio · Halo" to widget(330, 150) { DayContent(d2) },
                "Médio · Bem-estar, dia completo" to widget(330, 150) { DayContent(d4) },
            )
        )
    }

    /** Tamanhos reais de tela inicial: o conteúdo precisa preencher o widget. */
    @Test fun tamanhos() {
        val d = data("autonorte", true, t(15, 42), t(7, 58), t(12, 3), t(13, 1))
        paparazzi.snapshot(
            screen(
                "Médio baixo 300×110" to widget(300, 110) { DayContent(d) },
                "Médio 4×2 340×190" to widget(340, 190) { DayContent(d) },
                "Médio alto 340×260" to widget(340, 260) { DayContent(d) },
                "Pequeno esticado 340×120" to widget(340, 120) { SmallContent(d) },
            )
        )
    }

    /** Imagens da lista de widgets do celular (previewImage). */
    @Test fun picker_small() {
        paparazzi.unsafeUpdateConfig(DeviceConfig.PIXEL_6.copy(screenWidth = 600, screenHeight = 192, orientation = com.android.resources.ScreenOrientation.LANDSCAPE))
        paparazzi.snapshot(widget(200, 64) { SmallContent(data("autonorte", true, t(15, 42), t(7, 58), t(12, 3), t(13, 1))) })
    }

    @Test fun picker_day() {
        paparazzi.unsafeUpdateConfig(DeviceConfig.PIXEL_6.copy(screenWidth = 990, screenHeight = 450, orientation = com.android.resources.ScreenOrientation.LANDSCAPE))
        paparazzi.snapshot(widget(330, 150) { DayContent(data("autonorte", true, t(15, 42), t(7, 58), t(12, 3), t(13, 1))) })
    }
}
