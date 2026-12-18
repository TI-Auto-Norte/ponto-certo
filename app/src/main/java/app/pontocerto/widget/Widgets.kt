package app.pontocerto.widget

import android.content.Context
import android.os.SystemClock
import android.util.TypedValue
import android.widget.RemoteViews
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.glance.ColorFilter
import androidx.glance.GlanceId
import androidx.glance.GlanceModifier
import androidx.glance.Image
import androidx.glance.ImageProvider
import androidx.glance.LocalContext
import androidx.glance.LocalSize
import androidx.glance.action.ActionParameters
import androidx.glance.action.clickable
import androidx.glance.appwidget.AndroidRemoteViews
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetReceiver
import androidx.glance.appwidget.SizeMode
import androidx.glance.appwidget.action.ActionCallback
import androidx.glance.appwidget.action.actionRunCallback
import androidx.glance.action.actionStartActivity
import androidx.glance.appwidget.cornerRadius
import androidx.glance.appwidget.provideContent
import androidx.glance.appwidget.updateAll
import androidx.glance.background
import androidx.glance.layout.Alignment
import androidx.glance.layout.Box
import androidx.glance.layout.Column
import androidx.glance.layout.ContentScale
import androidx.glance.layout.Row
import androidx.glance.layout.Spacer
import androidx.glance.layout.fillMaxSize
import androidx.glance.layout.fillMaxWidth
import androidx.glance.layout.height
import androidx.glance.layout.padding
import androidx.glance.layout.size
import androidx.glance.layout.width
import androidx.glance.text.FontWeight
import androidx.glance.text.Text
import androidx.glance.text.TextStyle
import androidx.glance.unit.ColorProvider
import app.pontocerto.MainActivity
import app.pontocerto.R
import app.pontocerto.domain.Mood
import app.pontocerto.domain.SlotStatus
import app.pontocerto.domain.formatMinutes
import app.pontocerto.domain.hhmm
import app.pontocerto.domain.toLocalDateTime
import app.pontocerto.scheduling.AutoSearchWorker
import java.time.format.TextStyle as JTextStyle
import java.util.Locale

// --------------------------------------------------------------------------------------------
// Widgets e receivers

class SmallWidget : GlanceAppWidget() {
    override val sizeMode = SizeMode.Exact
    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val data = WidgetData.load(context)
        provideContent { SmallContent(data) }
    }
}

class DayWidget : GlanceAppWidget() {
    override val sizeMode = SizeMode.Exact
    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val data = WidgetData.load(context)
        provideContent {
            // Se o usuário encolher o widget, cai para o layout pequeno.
            val size = LocalSize.current
            if (size.height < 96.dp || size.width < 200.dp) SmallContent(data) else DayContent(data)
        }
    }
}

class SmallWidgetReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = SmallWidget()
}

class DayWidgetReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = DayWidget()
}

/** Botão "Atualizar": busca o comprovante no e-mail em segundo plano. */
class RefreshAction : ActionCallback {
    override suspend fun onAction(context: Context, glanceId: GlanceId, parameters: ActionParameters) {
        AutoSearchWorker.runNow(context)
    }
}

object PontoWidgets {
    suspend fun updateAll(context: Context) {
        runCatching { SmallWidget().updateAll(context) }
        runCatching { DayWidget().updateAll(context) }
    }
}

// --------------------------------------------------------------------------------------------
// Conteúdo (também usado para gerar as pré-visualizações)

private val ptBR = Locale("pt", "BR")

@Composable
private fun WidgetSurface(data: WidgetData, content: @Composable () -> Unit) {
    val size = LocalSize.current
    val density = LocalContext.current.resources.displayMetrics.density.coerceAtMost(2.5f)
    val bmp = data.colors.background(
        (size.width.value * density).toInt(), (size.height.value * density).toInt(), 24 * density,
    )
    Box(
        GlanceModifier.fillMaxSize()
            .background(ImageProvider(bmp), ContentScale.FillBounds)
            .clickable(actionStartActivity<MainActivity>()),
    ) { content() }
}

@Composable
private fun T(text: String, color: Color, size: Int, bold: Boolean = false, modifier: GlanceModifier = GlanceModifier) =
    Text(
        text, modifier,
        style = TextStyle(color = ColorProvider(color), fontSize = size.sp, fontWeight = if (bold) FontWeight.Bold else FontWeight.Normal),
        maxLines = 1,
    )

/** Horas trabalhadas: cronômetro ao vivo enquanto a jornada está aberta. */
@Composable
private fun Worked(data: WidgetData, sizeSp: Float) {
    if (data.day.isOpen) {
        val ctx = LocalContext.current
        val rv = RemoteViews(ctx.packageName, R.layout.widget_chrono).apply {
            setChronometer(R.id.chrono, SystemClock.elapsedRealtime() - data.workedMillis, null, data.live)
            setTextColor(R.id.chrono, data.colors.content.toArgb())
            setTextViewTextSize(R.id.chrono, TypedValue.COMPLEX_UNIT_SP, sizeSp)
        }
        AndroidRemoteViews(rv)
    } else {
        T(formatMinutes(data.day.workedMinutes), data.colors.content, sizeSp.toInt(), bold = true)
    }
}

private fun moodColor(data: WidgetData): Color = when (data.mood.mood) {
    Mood.HAPPY -> data.colors.success
    Mood.SERIOUS -> data.colors.warning
    Mood.ANGRY -> Color(0xFFFF8A3D)
    Mood.FURIOUS -> data.colors.danger
}

private fun moodLabel(data: WidgetData): String {
    val d = data.day
    return when {
        !d.isWorkDay -> "Folga"
        d.nextSlot == null -> "Dia completo"
        data.mood.mood == Mood.HAPPY -> "Em dia"
        data.mood.mood == Mood.SERIOUS -> "Hora de bater"
        data.mood.mood == Mood.ANGRY -> "Atraso ${data.mood.lateMinutes} min"
        else -> data.mood.lateMinutes.let { m -> if (m < 60) "Atraso $m min!" else "Atraso ${formatMinutes(m)}!" }
    }
}

private fun headline(data: WidgetData): String {
    val d = data.day
    val next = d.nextSlot
    return when {
        !d.isWorkDay -> "Folga hoje"
        next == null -> "Dia completo ✓"
        else -> "${next.slot.label} · ${(data.expected[next.slot] ?: next.expected).hhmm()}"
    }
}

private fun subline(data: WidgetData): String {
    val d = data.day
    if (!d.isWorkDay || d.punches.isEmpty()) return d.predictedExit?.let { "Saída prevista ${it.hhmm()}" } ?: "Sem batidas hoje"
    val bal = d.balanceMinutes
    val exit = d.predictedExit?.let { " · saída ${it.hhmm()}" } ?: ""
    return if (d.nextSlot != null && bal < 0) "Faltam ${formatMinutes(-bal)}$exit" else "Saldo ${formatMinutes(bal, true)}$exit"
}

@Composable
fun SmallContent(data: WidgetData) {
    val c = data.colors
    WidgetSurface(data) {
        Row(
            GlanceModifier.fillMaxSize().padding(horizontal = 14.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(GlanceModifier.size(12.dp).cornerRadius(6.dp).background(ColorProvider(moodColor(data)))) {}
            Spacer(GlanceModifier.width(10.dp))
            Column(GlanceModifier.defaultWeight()) {
                T(headline(data), c.content, 16, bold = true)
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Worked(data, 13f)
                    T(if (data.day.isOpen) "  trabalhando" else "  trabalhadas", c.muted, 12)
                }
            }
        }
    }
}

@Composable
fun DayContent(data: WidgetData) {
    val c = data.colors
    val d = data.day
    val face = when (data.mood.mood) {
        Mood.HAPPY -> R.drawable.widget_face_happy
        Mood.SERIOUS -> R.drawable.widget_face_serious
        Mood.ANGRY -> R.drawable.widget_face_angry
        Mood.FURIOUS -> R.drawable.widget_face_furious
    }
    val date = data.now.dayOfWeek.getDisplayName(JTextStyle.SHORT, ptBR).replace(".", "").uppercase() +
        " " + "%02d/%02d".format(data.now.dayOfMonth, data.now.monthValue)
    WidgetSurface(data) {
        Column(GlanceModifier.fillMaxSize().padding(14.dp)) {
            Row(GlanceModifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Column(GlanceModifier.defaultWeight()) {
                    T("HOJE · $date", c.muted, 11, bold = true)
                    Worked(data, 26f)
                    T(subline(data), c.muted, 12)
                }
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Image(ImageProvider(face), moodLabel(data), GlanceModifier.size(48.dp))
                    T(moodLabel(data), c.content, 11, bold = true)
                }
                Spacer(GlanceModifier.width(8.dp))
                Box(
                    GlanceModifier.size(34.dp).cornerRadius(17.dp).background(ColorProvider(c.chip))
                        .clickable(actionRunCallback<RefreshAction>()),
                    contentAlignment = Alignment.Center,
                ) {
                    Image(
                        ImageProvider(R.drawable.widget_ic_refresh), "Atualizar batidas",
                        GlanceModifier.size(20.dp), colorFilter = ColorFilter.tint(ColorProvider(c.content)),
                    )
                }
            }
            Spacer(GlanceModifier.height(10.dp))
            Row(GlanceModifier.fillMaxWidth()) {
                d.slots.forEachIndexed { i, s ->
                    if (i > 0) Spacer(GlanceModifier.width(6.dp))
                    val dot = when (s.status) {
                        SlotStatus.ON_TIME -> c.success
                        SlotStatus.EARLY, SlotStatus.LATE -> c.warning
                        SlotStatus.MISSED -> c.danger
                        SlotStatus.DUE -> c.content
                        SlotStatus.UPCOMING -> c.muted.copy(alpha = 0.45f)
                    }
                    Column(
                        GlanceModifier.defaultWeight().cornerRadius(12.dp).background(ColorProvider(c.chip))
                            .padding(horizontal = 8.dp, vertical = 6.dp),
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Box(GlanceModifier.size(7.dp).cornerRadius(4.dp).background(ColorProvider(dot))) {}
                            Spacer(GlanceModifier.width(4.dp))
                            T(s.slot.short, c.muted, 10, bold = true)
                        }
                        val real = s.punch?.timestamp?.toLocalDateTime()?.hhmm()
                        T(real ?: (data.expected[s.slot] ?: s.expected).hhmm(), if (real != null) c.content else c.muted.copy(alpha = 0.55f), 15, bold = real != null)
                    }
                }
            }
        }
    }
}

