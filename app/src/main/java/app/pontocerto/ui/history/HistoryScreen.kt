package app.pontocerto.ui.history

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.BeachAccess
import androidx.compose.material.icons.outlined.ExpandLess
import androidx.compose.material.icons.outlined.ExpandMore
import androidx.compose.material.icons.outlined.IosShare
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import app.pontocerto.data.Punch
import app.pontocerto.domain.Slot
import app.pontocerto.domain.WorkDay
import app.pontocerto.domain.formatMinutes
import app.pontocerto.domain.hhmm
import app.pontocerto.domain.toLocalDateTime
import app.pontocerto.ui.HistoryState
import app.pontocerto.ui.components.ConfirmDeleteDialog
import app.pontocerto.ui.components.GradientCard
import app.pontocerto.ui.components.ManualPunchDialog
import app.pontocerto.ui.components.SectionTitle
import app.pontocerto.ui.components.SurfaceCard
import app.pontocerto.ui.home.PunchLine
import app.pontocerto.ui.theme.LocalExtra
import app.pontocerto.ui.theme.Tabular
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.format.TextStyle
import java.util.Locale

private val ptBR = Locale("pt", "BR")

@Composable
fun HistoryScreen(
    state: HistoryState,
    period: Int,
    wide: Boolean,
    onPeriod: (Int) -> Unit,
    onDelete: (Punch) -> Unit,
    onAddManual: (LocalDateTime) -> Unit,
    onExport: () -> Unit,
    onToggleDayOff: (LocalDate) -> Unit = {},
) {
    var toDelete by remember { mutableStateOf<Punch?>(null) }
    var manualFor by remember { mutableStateOf<LocalDate?>(null) }
    toDelete?.let { p -> ConfirmDeleteDialog(p, { onDelete(p) }, { toDelete = null }) }
    manualFor?.let { d -> ManualPunchDialog(d, onAddManual) { manualFor = null } }

    LazyVerticalGrid(
        columns = GridCells.Fixed(if (wide) 2 else 1),
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 18.dp, end = 18.dp, top = 12.dp, bottom = 100.dp),
        horizontalArrangement = Arrangement.spacedBy(14.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item(span = { GridItemSpan(maxLineSpan) }) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("Histórico", style = MaterialTheme.typography.headlineLarge, color = MaterialTheme.colorScheme.onBackground, modifier = Modifier.weight(1f))
                IconButton(onClick = onExport) { Icon(Icons.Outlined.IosShare, "Exportar CSV") }
            }
        }
        item(span = { GridItemSpan(maxLineSpan) }) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf(7 to "7 dias", 30 to "30 dias", 90 to "90 dias").forEach { (n, label) ->
                    FilterChip(selected = period == n, onClick = { onPeriod(n) }, label = { Text(label) })
                }
            }
        }
        item(span = { GridItemSpan(maxLineSpan) }) { BankCard(state) }
        item(span = { GridItemSpan(maxLineSpan) }) { BarChartCard(state.days.take(14).reversed()) }
        item(span = { GridItemSpan(maxLineSpan) }) { SectionTitle("Dias") }
        items(state.days, key = { it.date.toString() }) { day ->
            DayCard(day, onDelete = { toDelete = it }, onAdd = { manualFor = day.date }, onToggleDayOff = { onToggleDayOff(day.date) })
        }
    }
}

@Composable
private fun BankCard(state: HistoryState) {
    GradientCard(Modifier.fillMaxWidth()) {
        Row(Modifier.padding(22.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text("BANCO DE HORAS NO PERÍODO", style = MaterialTheme.typography.labelSmall, color = LocalExtra.current.heroContent.copy(alpha = 0.8f))
                Text(
                    formatMinutes(state.periodBalance, signed = true),
                    style = MaterialTheme.typography.displayMedium.merge(Tabular),
                    color = LocalExtra.current.heroContent,
                )
            }
            Column(horizontalAlignment = Alignment.End) {
                Text("Trabalhado", style = MaterialTheme.typography.labelMedium, color = LocalExtra.current.heroContent.copy(alpha = 0.8f))
                Text(formatMinutes(state.periodWorked), style = MaterialTheme.typography.titleLarge.merge(Tabular), color = LocalExtra.current.heroContent)
                Text("Meta ${formatMinutes(state.periodTarget)}", style = MaterialTheme.typography.labelMedium, color = LocalExtra.current.heroContent.copy(alpha = 0.8f))
            }
        }
    }
}

@Composable
private fun BarChartCard(days: List<WorkDay>) {
    if (days.isEmpty()) return
    val e = LocalExtra.current
    val grad = e.gradient
    val track = MaterialTheme.colorScheme.surfaceVariant
    val targetLine = MaterialTheme.colorScheme.onSurfaceVariant
    val maxMin = (days.maxOf { maxOf(it.workedMinutes, it.targetMinutes) }).coerceAtLeast(60).toFloat() * 1.1f
    val grow by animateFloatAsState(1f, label = "grow")
    SurfaceCard(Modifier.fillMaxWidth()) {
        Text("Horas por dia", style = MaterialTheme.typography.titleMedium)
        Spacer(Modifier.height(12.dp))
        Canvas(Modifier.fillMaxWidth().height(150.dp)) {
            val n = days.size
            val slot = size.width / n
            val bw = (slot * 0.56f).coerceAtMost(28.dp.toPx())
            days.forEachIndexed { i, d ->
                val x = i * slot + (slot - bw) / 2
                drawRoundRect(track, Offset(x, 0f), Size(bw, size.height), CornerRadius(bw / 2))
                val h = size.height * (d.workedMinutes / maxMin) * grow
                drawRoundRect(
                    Brush.verticalGradient(grad.reversed()),
                    Offset(x, size.height - h), Size(bw, h), CornerRadius(bw / 2),
                )
                if (d.targetMinutes > 0) {
                    val ty = size.height - size.height * (d.targetMinutes / maxMin)
                    drawLine(
                        targetLine.copy(alpha = 0.7f), Offset(x - 3, ty), Offset(x + bw + 3, ty), 2.dp.toPx(),
                        pathEffect = PathEffect.dashPathEffect(floatArrayOf(6f, 4f)),
                    )
                }
            }
        }
        Spacer(Modifier.height(6.dp))
        Row(Modifier.fillMaxWidth()) {
            days.forEach { d ->
                Text(
                    d.date.dayOfWeek.getDisplayName(TextStyle.NARROW, ptBR),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.weight(1f),
                    textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                )
            }
        }
    }
}

@Composable
private fun DayCard(day: WorkDay, onDelete: (Punch) -> Unit, onAdd: () -> Unit, onToggleDayOff: () -> Unit = {}) {
    var expanded by remember { mutableStateOf(false) }
    val e = LocalExtra.current
    val balColor = when {
        day.punches.isEmpty() && day.isWorkDay && day.date.isBefore(LocalDate.now()) -> e.danger
        day.balanceMinutes >= 0 -> e.success
        day.balanceMinutes > -15 -> e.warning
        else -> e.danger
    }
    SurfaceCard(Modifier.fillMaxWidth(), padding = 14.dp) {
        Row(Modifier.fillMaxWidth().clickable { expanded = !expanded }, verticalAlignment = Alignment.CenterVertically) {
            Column(
                Modifier.size(52.dp).clip(MaterialTheme.shapes.medium).background(MaterialTheme.colorScheme.primaryContainer),
                horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center,
            ) {
                Text("${day.date.dayOfMonth}", style = MaterialTheme.typography.titleLarge, color = MaterialTheme.colorScheme.onPrimaryContainer)
                Text(
                    day.date.dayOfWeek.getDisplayName(TextStyle.SHORT, ptBR).uppercase().take(3),
                    style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onPrimaryContainer,
                )
            }
            Spacer(Modifier.width(14.dp))
            Column(Modifier.weight(1f)) {
                Text(
                    if (day.punches.isEmpty()) (if (day.isWorkDay) "Sem batidas" else if (day.vacation != null) "Férias" else if (day.isDayOff) "Folga marcada" else "Folga")
                    else day.punches.joinToString("  ") { it.timestamp.toLocalDateTime().hhmm() },
                    style = MaterialTheme.typography.bodyMedium.merge(Tabular), maxLines = 1,
                )
                Text("Trabalhado ${formatMinutes(day.workedMinutes)}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Text(
                formatMinutes(day.balanceMinutes, true), color = balColor,
                style = MaterialTheme.typography.titleMedium.merge(Tabular), fontWeight = FontWeight.Bold,
            )
            Icon(if (expanded) Icons.Outlined.ExpandLess else Icons.Outlined.ExpandMore, null, Modifier.padding(start = 4.dp))
        }
        AnimatedVisibility(expanded) {
            Column(Modifier.padding(top = 8.dp)) {
                day.punches.forEachIndexed { i, p ->
                    PunchLine(p, Slot.entries.getOrNull(i)?.label ?: "Extra", onDelete)
                }
                if (day.punches.size % 2 == 1) {
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(vertical = 4.dp)) {
                        Box(Modifier.size(8.dp).clip(CircleShape).background(e.warning))
                        Spacer(Modifier.width(8.dp))
                        Text("Número ímpar de batidas — falta uma marcação", style = MaterialTheme.typography.bodySmall, color = e.warning)
                    }
                }
                TextButton(onClick = onAdd) {
                    Icon(Icons.Outlined.Add, null)
                    Spacer(Modifier.width(6.dp))
                    Text("Lançar batida neste dia")
                }
                if (day.vacation == null) TextButton(onClick = onToggleDayOff) {
                    Icon(Icons.Outlined.BeachAccess, null)
                    Spacer(Modifier.width(6.dp))
                    Text(if (day.isDayOff) "Desmarcar folga" else "Marcar como folga")
                }
            }
        }
    }
}
