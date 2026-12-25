package app.pontocerto.ui.home

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.LazyGridScope
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.BeachAccess
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.WarningAmber
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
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
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.pontocerto.data.LayoutStyle
import app.pontocerto.data.Punch
import app.pontocerto.data.Settings
import app.pontocerto.domain.SlotState
import app.pontocerto.domain.formatMinutes
import app.pontocerto.domain.hhmm
import app.pontocerto.domain.toLocalDateTime
import app.pontocerto.ui.TodayState
import app.pontocerto.ui.components.ConfirmDeleteDialog
import app.pontocerto.ui.components.GradientCard
import app.pontocerto.ui.components.ManualPunchDialog
import app.pontocerto.ui.components.ProgressRing
import app.pontocerto.ui.components.SectionTitle
import app.pontocerto.ui.components.SourceIcon
import app.pontocerto.ui.components.StatusChip
import app.pontocerto.ui.components.SurfaceCard
import app.pontocerto.ui.components.statusColor
import app.pontocerto.ui.theme.LocalExtra
import app.pontocerto.ui.theme.Tabular
import java.time.Duration
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.format.TextStyle
import java.util.Locale

private val ptBR = Locale("pt", "BR")

data class HomeActions(
    val refresh: () -> Unit,
    val addManual: (LocalDateTime) -> Unit,
    val delete: (Punch) -> Unit,
    val openSettings: () -> Unit,
    val toggleDayOff: () -> Unit = {},
    val endVacation: () -> Unit = {},
)

@Composable
fun HomeScreen(
    settings: Settings,
    state: TodayState?,
    now: LocalDateTime,
    syncing: Boolean,
    wide: Boolean,
    warnings: List<Warning>,
    actions: HomeActions,
) {
    var toDelete by remember { mutableStateOf<Punch?>(null) }
    var manual by remember { mutableStateOf(false) }
    toDelete?.let { p -> ConfirmDeleteDialog(p, onConfirm = { actions.delete(p) }, onDismiss = { toDelete = null }) }
    if (manual) ManualPunchDialog(LocalDate.now(), onConfirm = actions.addManual, onDismiss = { manual = false })

    if (state == null) {
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
        return
    }
    val askDelete: (Punch) -> Unit = { toDelete = it }
    val columns = if (wide) 2 else 1

    LazyVerticalGrid(
        columns = GridCells.Fixed(columns),
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 18.dp, end = 18.dp, top = 12.dp, bottom = 120.dp),
        horizontalArrangement = Arrangement.spacedBy(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        full { Header(settings, now, syncing, actions.refresh) }
        warnings.forEach { w -> full { WarningCard(w) } }
        val vacation = state.day.vacation
        if (vacation != null) full {
            val f = java.time.format.DateTimeFormatter.ofPattern("EEEE, dd/MM", java.util.Locale("pt", "BR"))
            WarningCard(
                Warning(
                    "Você está de férias até ${vacation.end.format(f)}",
                    "Sem lembretes nem alertas durante as férias, e os dias não contam horas negativas. Boas férias!",
                    "Voltei antes", actions.endVacation,
                )
            )
        } else if (state.day.isDayOff) full {
            WarningCard(
                Warning(
                    "Hoje está marcado como folga",
                    "Sem lembretes nem alertas hoje, e o dia não conta horas negativas. Batidas feitas mesmo assim contam como horas a mais.",
                    "Desmarcar", actions.toggleDayOff,
                )
            )
        }

        when (settings.layoutStyle) {
            LayoutStyle.HERO -> heroLayout(settings, state, now, askDelete, wide)
            LayoutStyle.TIMELINE -> timelineLayout(settings, state, now, askDelete)
            LayoutStyle.COMPACT -> compactLayout(settings, state, now, askDelete)
        }

        full {
            Row(Modifier.fillMaxWidth().padding(top = 6.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                RefreshButton(syncing, actions.refresh, Modifier.weight(1f))
                FilledTonalButton(
                    onClick = { manual = true },
                    modifier = Modifier.height(58.dp),
                    shape = RoundedCornerShape(20.dp),
                ) {
                    Icon(Icons.Outlined.Add, null)
                    Spacer(Modifier.width(6.dp))
                    Text("Manual")
                }
            }
        }
        if (!state.day.isDayOff && settings.workDays.contains(state.day.date.dayOfWeek)) full {
            Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                TextButton(onClick = actions.toggleDayOff) {
                    Icon(Icons.Outlined.BeachAccess, null, Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Marcar hoje como folga")
                }
            }
        }
    }
}

private fun LazyGridScope.full(content: @Composable () -> Unit) =
    item(span = { GridItemSpan(maxLineSpan) }) { content() }

// ----------------------------------------------------------------------------------------------
// Cabeçalho e avisos

@Composable
private fun Header(settings: Settings, now: LocalDateTime, syncing: Boolean, onRefresh: () -> Unit) {
    val greeting = when (now.hour) {
        in 5..11 -> "Bom dia"
        in 12..17 -> "Boa tarde"
        else -> "Boa noite"
    }
    val weekday = now.dayOfWeek.getDisplayName(TextStyle.FULL, ptBR).replaceFirstChar { it.uppercase() }
    val month = now.month.getDisplayName(TextStyle.SHORT, ptBR).replace(".", "")
    Row(verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text("$weekday, ${now.dayOfMonth} $month", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
            Text(greeting, style = MaterialTheme.typography.headlineLarge, color = MaterialTheme.colorScheme.onBackground)
            val sync = when {
                settings.lastSyncError != null -> "⚠ ${settings.lastSyncError}"
                settings.lastSyncAt > 0 -> "Último e-mail verificado às ${settings.lastSyncAt.toLocalDateTime().hhmm()}"
                else -> "Ainda não buscou comprovantes"
            }
            Text(
                sync, style = MaterialTheme.typography.bodySmall,
                color = if (settings.lastSyncError != null) LocalExtra.current.danger else MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 2, overflow = TextOverflow.Ellipsis,
            )
        }
        Text(
            "%02d:%02d".format(now.hour, now.minute),
            style = MaterialTheme.typography.displaySmall.merge(Tabular),
            color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.9f),
        )
    }
}

data class Warning(val title: String, val text: String, val action: String? = null, val onAction: (() -> Unit)? = null, val severe: Boolean = false)

@Composable
private fun WarningCard(w: Warning) {
    val e = LocalExtra.current
    val c = if (w.severe) e.danger else e.warning
    Row(
        Modifier
            .fillMaxWidth()
            .clip(MaterialTheme.shapes.medium)
            .background(c.copy(alpha = 0.12f))
            .border(1.dp, c.copy(alpha = 0.35f), MaterialTheme.shapes.medium)
            .padding(14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(if (w.severe) Icons.Outlined.WarningAmber else Icons.Outlined.Info, null, tint = c)
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(w.title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
            Text(w.text, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        if (w.action != null && w.onAction != null) {
            androidx.compose.material3.TextButton(onClick = w.onAction) { Text(w.action, color = c) }
        }
    }
}

@Composable
private fun RefreshButton(syncing: Boolean, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val g = LocalExtra.current.button
    val spin = rememberInfiniteTransition(label = "spin")
    val angle by spin.animateFloat(0f, 360f, infiniteRepeatable(tween(900, easing = LinearEasing), RepeatMode.Restart), label = "a")
    Button(
        onClick = onClick,
        enabled = !syncing,
        modifier = modifier.height(58.dp),
        shape = RoundedCornerShape(20.dp),
        contentPadding = PaddingValues(),
        colors = ButtonDefaults.buttonColors(containerColor = Color.Transparent, disabledContainerColor = Color.Transparent),
    ) {
        Box(
            Modifier.fillMaxSize().background(Brush.horizontalGradient(g)).padding(horizontal = 16.dp),
            contentAlignment = Alignment.Center,
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Outlined.Refresh, null, tint = Color.White, modifier = if (syncing) Modifier.rotate(angle) else Modifier)
                Spacer(Modifier.width(10.dp))
                Text(if (syncing) "Buscando no e-mail…" else "Atualizar batidas", color = Color.White, style = MaterialTheme.typography.titleMedium)
            }
        }
    }
}

// ----------------------------------------------------------------------------------------------
// Layout "Arrojado"

private fun LazyGridScope.heroLayout(
    settings: Settings, state: TodayState, now: LocalDateTime, onDelete: (Punch) -> Unit, wide: Boolean,
) {
    full { HeroCard(settings, state, now) }
    full { SectionTitle("Batidas de hoje") }
    // Em telas estreitas, 2 por linha dentro de um item; em telas largas a grade já tem 2 colunas.
    if (wide) {
        state.day.slots.forEach { s -> item { SlotTile(s, onDelete, Modifier.fillMaxWidth()) } }
    } else {
        state.day.slots.chunked(2).forEach { pair ->
            full {
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    pair.forEach { SlotTile(it, onDelete, Modifier.weight(1f)) }
                }
            }
        }
    }
    extraPunches(state, onDelete)
}

@Composable
private fun HeroCard(settings: Settings, state: TodayState, now: LocalDateTime) {
    val day = state.day
    GradientCard(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(22.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                val e = LocalExtra.current
                ProgressRing(
                    day.progress, Modifier.size(150.dp),
                    colors = e.heroRing,
                    track = e.heroContent.copy(alpha = if (e.heroContent == Color.White) 0.18f else 0.1f),
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(
                            formatMinutes(day.workedMinutes),
                            style = MaterialTheme.typography.headlineLarge.merge(Tabular),
                            color = LocalExtra.current.heroContent,
                        )
                        Text(
                            if (day.isWorkDay) "de ${formatMinutes(day.targetMinutes)}" else if (day.vacation != null) "férias" else "folga",
                            style = MaterialTheme.typography.labelMedium, color = LocalExtra.current.heroContent.copy(alpha = 0.8f),
                        )
                        if (day.isOpen) LiveDot()
                    }
                }
                Spacer(Modifier.width(20.dp))
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    if (day.isWorkDay && (day.isOpen || (day.punches.size in 1..3 && day.balanceMinutes < 0))) {
                        HeroStat("Faltam", formatMinutes((-day.balanceMinutes).coerceAtLeast(0)))
                    } else {
                        HeroStat(if (day.isWorkDay) "Saldo do dia" else "Horas a mais", formatMinutes(day.balanceMinutes, signed = true))
                    }
                    if (day.isWorkDay) HeroStat("Saída prevista", day.predictedExit?.hhmm() ?: settings.exitTime.hhmm())
                    HeroStat("Almoço", app.pontocerto.ui.components.durationLabel((day.lunchMinutesTaken ?: settings.lunchMinutes.toLong()).toInt()))
                }
            }
            NextPunchBanner(state, now)
        }
    }
}

@Composable
private fun LiveDot() {
    val t = rememberInfiniteTransition(label = "live")
    val a by t.animateFloat(0.3f, 1f, infiniteRepeatable(tween(800), RepeatMode.Reverse), label = "alpha")
    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(top = 4.dp)) {
        Box(Modifier.size(7.dp).clip(CircleShape).background(LocalExtra.current.heroContent.copy(alpha = a)))
        Spacer(Modifier.width(4.dp))
        Text("trabalhando", style = MaterialTheme.typography.labelSmall, color = LocalExtra.current.heroContent.copy(alpha = 0.85f))
    }
}

@Composable
private fun HeroStat(label: String, value: String) {
    Column {
        Text(label.uppercase(), style = MaterialTheme.typography.labelSmall, color = LocalExtra.current.heroContent.copy(alpha = 0.75f))
        Text(value, style = MaterialTheme.typography.titleLarge.merge(Tabular), color = LocalExtra.current.heroContent)
    }
}

@Composable
private fun NextPunchBanner(state: TodayState, now: LocalDateTime, onGradient: Boolean = true) {
    val next = state.day.nextSlot ?: return
    if (!state.day.isWorkDay) return
    val exp = state.expected[next.slot] ?: next.expected
    val mins = Duration.between(now, exp).toMinutes()
    val text = when {
        mins > 0 -> "em ${formatMinutes(mins)}"
        mins == 0L -> "agora"
        else -> "há ${formatMinutes(-mins)}"
    }
    val fg = if (onGradient) LocalExtra.current.heroContent else MaterialTheme.colorScheme.onSurface
    Row(
        Modifier
            .padding(top = 18.dp)
            .fillMaxWidth()
            .clip(RoundedCornerShape(18.dp))
            .background(
                when {
                    !onGradient -> MaterialTheme.colorScheme.primaryContainer
                    LocalExtra.current.heroContent == Color.White -> Color.Black.copy(alpha = 0.22f)
                    else -> LocalExtra.current.heroContent.copy(alpha = 0.06f)
                }
            )
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text("PRÓXIMA BATIDA", style = MaterialTheme.typography.labelSmall, color = fg.copy(alpha = 0.75f))
            Text("${next.slot.label} · ${exp.hhmm()}", style = MaterialTheme.typography.titleMedium, color = fg)
        }
        Text(text, style = MaterialTheme.typography.titleMedium.merge(Tabular), color = fg, fontWeight = FontWeight.Bold)
    }
}

@Composable
private fun SlotTile(s: SlotState, onDelete: (Punch) -> Unit, modifier: Modifier = Modifier) {
    val c = statusColor(s.status)
    SurfaceCard(modifier, padding = 14.dp) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(10.dp).clip(CircleShape).background(c))
            Spacer(Modifier.width(8.dp))
            Text(s.slot.label, style = MaterialTheme.typography.labelLarge, modifier = Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (s.punch != null) {
                IconButton(onClick = { onDelete(s.punch) }, modifier = Modifier.size(28.dp)) {
                    Icon(Icons.Outlined.DeleteOutline, "Excluir batida", modifier = Modifier.size(18.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
        Spacer(Modifier.height(6.dp))
        Row(verticalAlignment = Alignment.Bottom) {
            Text(
                s.punch?.timestamp?.toLocalDateTime()?.hhmm() ?: "--:--",
                style = MaterialTheme.typography.headlineMedium.merge(Tabular),
                color = if (s.punch != null) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f),
            )
            Spacer(Modifier.width(6.dp))
            s.punch?.let { Box(Modifier.padding(bottom = 6.dp)) { SourceIcon(it) } }
        }
        Text("Previsto ${s.expected.hhmm()}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Spacer(Modifier.height(8.dp))
        StatusChip(s.status, s.deltaMinutes)
    }
}

private fun LazyGridScope.extraPunches(state: TodayState, onDelete: (Punch) -> Unit) {
    if (state.day.extraPunches.isEmpty()) return
    full { SectionTitle("Batidas extras") }
    state.day.extraPunches.forEach { p ->
        full {
            SurfaceCard(padding = 12.dp) { PunchLine(p, "Extra", onDelete) }
        }
    }
}

@Composable
fun PunchLine(p: Punch, label: String, onDelete: (Punch) -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        SourceIcon(p)
        Spacer(Modifier.width(10.dp))
        Text(label, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
        Text(p.timestamp.toLocalDateTime().hhmm(), style = MaterialTheme.typography.titleMedium.merge(Tabular))
        IconButton(onClick = { onDelete(p) }) { Icon(Icons.Outlined.DeleteOutline, "Excluir batida") }
    }
}

// ----------------------------------------------------------------------------------------------
// Layout "Linha do tempo"

private fun LazyGridScope.timelineLayout(
    settings: Settings, state: TodayState, now: LocalDateTime, onDelete: (Punch) -> Unit,
) {
    full {
        SurfaceCard {
            Row(verticalAlignment = Alignment.CenterVertically) {
                ProgressRing(
                    state.day.progress, Modifier.size(86.dp), stroke = 10.dp,
                    track = MaterialTheme.colorScheme.outlineVariant,
                    colors = LocalExtra.current.gradient,
                ) {
                    Text("${(state.day.progress * 100).toInt()}%", style = MaterialTheme.typography.titleMedium.merge(Tabular))
                }
                Spacer(Modifier.width(18.dp))
                Column(Modifier.weight(1f)) {
                    Text("Trabalhado", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Text(formatMinutes(state.day.workedMinutes), style = MaterialTheme.typography.headlineLarge.merge(Tabular))
                    Text(
                        (if (state.day.isWorkDay && state.day.punches.size in 1..3 && state.day.balanceMinutes < 0) "Faltam ${formatMinutes(-state.day.balanceMinutes)}" else "Saldo ${formatMinutes(state.day.balanceMinutes, true)}") + " · saída ${state.day.predictedExit?.hhmm() ?: settings.exitTime.hhmm()}",
                        style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            NextPunchBanner(state, now, onGradient = false)
        }
    }
    full { SectionTitle("Linha do tempo") }
    full {
        SurfaceCard {
            state.day.slots.forEachIndexed { i, s ->
                TimelineRow(s, first = i == 0, last = i == state.day.slots.lastIndex, onDelete = onDelete)
            }
        }
    }
    extraPunches(state, onDelete)
}

@Composable
private fun TimelineRow(s: SlotState, first: Boolean, last: Boolean, onDelete: (Punch) -> Unit) {
    val c = statusColor(s.status)
    val line = MaterialTheme.colorScheme.outlineVariant
    Row(Modifier.fillMaxWidth().height(86.dp)) {
        Box(Modifier.width(28.dp).fillMaxHeight(), contentAlignment = Alignment.Center) {
            Column(Modifier.fillMaxHeight(), horizontalAlignment = Alignment.CenterHorizontally) {
                Box(Modifier.width(3.dp).weight(1f).background(if (first) Color.Transparent else line))
                Box(
                    Modifier.size(18.dp).clip(CircleShape)
                        .background(if (s.punch != null) c else Color.Transparent)
                        .border(3.dp, c, CircleShape)
                )
                Box(Modifier.width(3.dp).weight(1f).background(if (last) Color.Transparent else line))
            }
        }
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f).align(Alignment.CenterVertically)) {
            Text(s.slot.label, style = MaterialTheme.typography.titleMedium)
            Text("Previsto ${s.expected.hhmm()}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Spacer(Modifier.height(4.dp))
            StatusChip(s.status, s.deltaMinutes)
        }
        Row(Modifier.align(Alignment.CenterVertically), verticalAlignment = Alignment.CenterVertically) {
            Text(
                s.punch?.timestamp?.toLocalDateTime()?.hhmm() ?: "--:--",
                style = MaterialTheme.typography.headlineSmall.merge(Tabular),
                color = if (s.punch != null) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f),
            )
            if (s.punch != null) {
                IconButton(onClick = { onDelete(s.punch) }) { Icon(Icons.Outlined.DeleteOutline, "Excluir batida") }
            } else Spacer(Modifier.width(48.dp))
        }
    }
}

// ----------------------------------------------------------------------------------------------
// Layout "Compacto"

private fun LazyGridScope.compactLayout(
    settings: Settings, state: TodayState, now: LocalDateTime, onDelete: (Punch) -> Unit,
) {
    full {
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            MiniStat("Trabalhado", formatMinutes(state.day.workedMinutes), Modifier.weight(1f))
            val inProgress = state.day.isWorkDay && state.day.punches.size in 1..3 && state.day.balanceMinutes < 0
            MiniStat(
                if (inProgress) "Faltam" else "Saldo",
                if (inProgress) formatMinutes(-state.day.balanceMinutes) else formatMinutes(state.day.balanceMinutes, true),
                Modifier.weight(1f),
            )
            MiniStat("Saída", state.day.predictedExit?.hhmm() ?: settings.exitTime.hhmm(), Modifier.weight(1f))
        }
    }
    full {
        Box(
            Modifier.fillMaxWidth().height(8.dp).clip(CircleShape).background(MaterialTheme.colorScheme.surfaceVariant)
        ) {
            Box(
                Modifier.fillMaxHeight().fillMaxWidth(state.day.progress.coerceIn(0f, 1f))
                    .clip(CircleShape).background(Brush.horizontalGradient(LocalExtra.current.gradient))
            )
        }
    }
    full {
        SurfaceCard(padding = 6.dp) {
            state.day.slots.forEachIndexed { i, s ->
                Row(Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.size(8.dp).clip(CircleShape).background(statusColor(s.status)))
                    Spacer(Modifier.width(10.dp))
                    Text(s.slot.label, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
                    Text(s.expected.hhmm(), style = MaterialTheme.typography.bodySmall.merge(Tabular), color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Spacer(Modifier.width(14.dp))
                    Text(
                        s.punch?.timestamp?.toLocalDateTime()?.hhmm() ?: "--:--",
                        style = MaterialTheme.typography.titleMedium.merge(Tabular),
                        modifier = Modifier.widthIn(min = 52.dp),
                    )
                    if (s.punch != null) {
                        IconButton(onClick = { onDelete(s.punch) }, modifier = Modifier.size(36.dp)) {
                            Icon(Icons.Outlined.DeleteOutline, "Excluir batida", Modifier.size(18.dp))
                        }
                    } else Spacer(Modifier.width(36.dp))
                }
                if (i < state.day.slots.lastIndex) HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            }
        }
    }
    full { NextPunchBanner(state, now, onGradient = false) }
    extraPunches(state, onDelete)
}

@Composable
private fun MiniStat(label: String, value: String, modifier: Modifier = Modifier) {
    SurfaceCard(modifier, padding = 12.dp) {
        Text(label.uppercase(), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(value, style = MaterialTheme.typography.titleLarge.merge(Tabular))
    }
}

