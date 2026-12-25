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
import androidx.glance.appwidget.GlanceAppWidgetManager
import androidx.glance.appwidget.state.updateAppWidgetState
import androidx.glance.currentState
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.glance.background
import androidx.glance.layout.Alignment
import androidx.glance.layout.Box
import androidx.glance.layout.Column
import androidx.glance.layout.ContentScale
import androidx.glance.layout.Row
import androidx.glance.layout.Spacer
import androidx.glance.layout.fillMaxHeight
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
        val initial = WidgetData.load(context)
        provideContent { SmallContent(freshData(context, initial)) }
    }
}

/**
 * Dados do widget recarregados a cada pedido de atualização. O Glance mantém a sessão aberta
 * por um tempo depois de cada uso; sem isto, um update nesse intervalo redesenharia com os
 * dados antigos. [PontoWidgets.updateAll] grava um carimbo no estado do widget, e a mudança
 * do carimbo recarrega os dados.
 */
@Composable
private fun freshData(context: Context, initial: WidgetData): WidgetData {
    val stamp = currentState(PontoWidgets.STAMP) ?: 0L
    var data by remember { mutableStateOf(initial) }
    LaunchedEffect(stamp) { if (stamp != 0L) data = WidgetData.load(context) }
    return data
}

class DayWidget : GlanceAppWidget() {
    override val sizeMode = SizeMode.Exact
    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val data = WidgetData.load(context)
        // Sempre o layout completo: ele se adapta ao tamanho (nunca troca pelo pequeno, já que
        // alguns launchers informam tamanhos diferentes a cada atualização).
        provideContent { DayContent(freshData(context, data)) }
    }
}

class SmallWidgetReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = SmallWidget()
    override fun onEnabled(context: Context) { super.onEnabled(context); WidgetRefreshWorker.schedule(context) }
}

class DayWidgetReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = DayWidget()
    override fun onEnabled(context: Context) { super.onEnabled(context); WidgetRefreshWorker.schedule(context) }
}

/** Botão "Atualizar": busca o comprovante no e-mail em segundo plano. */
class RefreshAction : ActionCallback {
    override suspend fun onAction(context: Context, glanceId: GlanceId, parameters: ActionParameters) {
        AutoSearchWorker.runNow(context)
    }
}

object PontoWidgets {
    val STAMP = longPreferencesKey("stamp")

    /** Redesenha todos os widgets com dados recarregados do banco. */
    suspend fun updateAll(context: Context) {
        val manager = GlanceAppWidgetManager(context)
        val stamp = System.currentTimeMillis()
        listOf(SmallWidget(), DayWidget()).forEach { widget ->
            runCatching {
                manager.getGlanceIds(widget.javaClass).forEach { id ->
                    updateAppWidgetState(context, id) { it[STAMP] = stamp }
                    widget.update(context, id)
                }
            }
        }
    }

    suspend fun hasAny(context: Context): Boolean {
        val manager = GlanceAppWidgetManager(context)
        return manager.getGlanceIds(SmallWidget::class.java).isNotEmpty() ||
            manager.getGlanceIds(DayWidget::class.java).isNotEmpty()
    }
}

/** Atualização periódica (a cada 15 min, o mínimo do Android) enquanto houver widget na tela. */
class WidgetRefreshWorker(context: Context, params: androidx.work.WorkerParameters) :
    androidx.work.CoroutineWorker(context, params) {
    override suspend fun doWork(): Result {
        if (!PontoWidgets.hasAny(applicationContext)) {
            androidx.work.WorkManager.getInstance(applicationContext).cancelUniqueWork(NAME)
            return Result.success()
        }
        PontoWidgets.updateAll(applicationContext)
        return Result.success()
    }

    companion object {
        private const val NAME = "widget-refresh"
        fun schedule(context: Context) {
            val req = androidx.work.PeriodicWorkRequestBuilder<WidgetRefreshWorker>(15, java.util.concurrent.TimeUnit.MINUTES).build()
            androidx.work.WorkManager.getInstance(context)
                .enqueueUniquePeriodicWork(NAME, androidx.work.ExistingPeriodicWorkPolicy.KEEP, req)
        }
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
        d.vacation != null -> "Férias"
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
        d.vacation != null -> "Férias até ${d.vacation.end.dayOfMonth.toString().padStart(2, '0')}/${d.vacation.end.monthValue.toString().padStart(2, '0')}"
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

/** Escala do conteúdo conforme a altura disponível. */
private fun scaleFor(height: androidx.compose.ui.unit.Dp, base: Float, step: Float): Float =
    (1f + ((height.value - base) / step).coerceAtLeast(0f) * 0.25f).coerceAtMost(1.75f)

@Composable
fun SmallContent(data: WidgetData) {
    val c = data.colors
    val k = minOf(scaleFor(LocalSize.current.height, 64f, 40f), (LocalSize.current.width.value / 180f).coerceAtLeast(1f))
    WidgetSurface(data) {
        Row(
            GlanceModifier.fillMaxSize().padding(horizontal = (14 * k).dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            val dot = (12 * k).dp
            Box(GlanceModifier.size(dot).cornerRadius(dot / 2).background(ColorProvider(moodColor(data)))) {}
            Spacer(GlanceModifier.width((10 * k).dp))
            Column(GlanceModifier.defaultWeight()) {
                T(headline(data), c.content, (16 * k).toInt(), bold = true)
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Worked(data, 13f * k)
                    T(if (data.day.isOpen) "  trabalhando" else "  trabalhadas", c.muted, (12 * k).toInt())
                }
            }
        }
    }
}

@Composable
fun DayContent(data: WidgetData) {
    val c = data.colors
    val d = data.day
    val size = LocalSize.current
    val compact = size.height < 125.dp
    // Cresce com a altura, mas sem passar do que cabe na largura (4 batidas lado a lado).
    val k = if (compact) 1f else minOf(scaleFor(size.height, 160f, 60f), (size.width.value / 300f).coerceAtLeast(1f))
    val face = when (data.mood.mood) {
        Mood.HAPPY -> R.drawable.widget_face_happy
        Mood.SERIOUS -> R.drawable.widget_face_serious
        Mood.ANGRY -> R.drawable.widget_face_angry
        Mood.FURIOUS -> R.drawable.widget_face_furious
    }
    val date = data.now.dayOfWeek.getDisplayName(JTextStyle.SHORT, ptBR).replace(".", "").uppercase() +
        " " + "%02d/%02d".format(data.now.dayOfMonth, data.now.monthValue)
    WidgetSurface(data) {
        Column(GlanceModifier.fillMaxSize().padding(if (compact) 10.dp else (14 * k).dp)) {
            Row(GlanceModifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Column(GlanceModifier.defaultWeight()) {
                    T("HOJE · $date", c.muted, (11 * k).toInt(), bold = true)
                    Worked(data, (if (compact) 22f else 26f) * k)
                    T(subline(data), c.muted, (12 * k).toInt())
                }
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Image(ImageProvider(face), moodLabel(data), GlanceModifier.size(((if (compact) 40 else 48) * k).dp))
                    T(moodLabel(data), c.content, (11 * k).toInt(), bold = true)
                }
                Spacer(GlanceModifier.width(8.dp))
                val btn = (34 * k).dp
                Box(
                    GlanceModifier.size(btn).cornerRadius(btn / 2).background(ColorProvider(c.chip))
                        .clickable(actionRunCallback<RefreshAction>()),
                    contentAlignment = Alignment.Center,
                ) {
                    Image(
                        ImageProvider(R.drawable.widget_ic_refresh), "Atualizar batidas",
                        GlanceModifier.size((20 * k).dp), colorFilter = ColorFilter.tint(ColorProvider(c.content)),
                    )
                }
            }
            Spacer(GlanceModifier.height(if (compact) 6.dp else (10 * k).dp))
            // As batidas ocupam toda a altura restante: sem espaço vazio no rodapé.
            Row(GlanceModifier.fillMaxWidth().defaultWeight()) {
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
                        GlanceModifier.defaultWeight().fillMaxHeight().cornerRadius(12.dp).background(ColorProvider(c.chip))
                            .padding(horizontal = 8.dp, vertical = if (compact) 4.dp else 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        val ds = (7 * k).dp
                        val real = s.punch?.timestamp?.toLocalDateTime()?.hhmm()
                        val time = real ?: (data.expected[s.slot] ?: s.expected).hhmm()
                        val timeColor = if (real != null) c.content else c.muted.copy(alpha = 0.55f)
                        if (compact) {
                            // Pouca altura: só o ponto de status e o horário, na mesma linha.
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Box(GlanceModifier.size(ds).cornerRadius(ds / 2).background(ColorProvider(dot))) {}
                                Spacer(GlanceModifier.width(4.dp))
                                T(time, timeColor, 13, bold = real != null)
                            }
                        } else {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Box(GlanceModifier.size(ds).cornerRadius(ds / 2).background(ColorProvider(dot))) {}
                                Spacer(GlanceModifier.width(4.dp))
                                T(s.slot.short, c.muted, (10 * k).toInt(), bold = true)
                            }
                            T(time, timeColor, (15 * k).toInt(), bold = real != null)
                        }
                    }
                }
            }
        }
    }
}
