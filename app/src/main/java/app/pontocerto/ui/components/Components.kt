package app.pontocerto.ui.components

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Email
import androidx.compose.material.icons.outlined.TouchApp
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TimePicker
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import app.pontocerto.data.Punch
import app.pontocerto.data.PunchSource
import app.pontocerto.domain.SlotStatus
import app.pontocerto.domain.hhmm
import app.pontocerto.domain.toLocalDateTime
import app.pontocerto.ui.theme.LocalExtra
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZoneOffset

@Composable
fun GradientCard(
    modifier: Modifier = Modifier,
    shapeRadius: Dp = 28.dp,
    content: @Composable BoxScope.() -> Unit,
) {
    val e = LocalExtra.current
    val g = e.hero
    Box(
        modifier
            .clip(RoundedCornerShape(shapeRadius))
            .background(Brush.linearGradient(g))
            .background(
                Brush.radialGradient(
                    listOf(Color.White.copy(alpha = if (e.heroContent == Color.White) 0.18f else 0.5f), Color.Transparent),
                    center = Offset(0f, 0f), radius = 900f,
                )
            ),
        content = content,
    )
}

@Composable
fun SurfaceCard(
    modifier: Modifier = Modifier,
    padding: Dp = 18.dp,
    content: @Composable ColumnScope.() -> Unit,
) {
    Surface(
        modifier = modifier,
        shape = MaterialTheme.shapes.large,
        color = MaterialTheme.colorScheme.surfaceContainer,
        tonalElevation = 0.dp,
    ) {
        Column(
            Modifier
                .border(1.dp, MaterialTheme.colorScheme.outlineVariant, MaterialTheme.shapes.large)
                .padding(padding),
            content = content,
        )
    }
}

@Composable
fun ProgressRing(
    progress: Float,
    modifier: Modifier = Modifier,
    stroke: Dp = 16.dp,
    track: Color = Color.White.copy(alpha = 0.18f),
    colors: List<Color> = listOf(Color.White, Color.White.copy(alpha = 0.7f)),
    overColor: Color = LocalExtra.current.warning,
    content: @Composable BoxScope.() -> Unit = {},
) {
    val animated by animateFloatAsState(progress, tween(900), label = "ring")
    Box(modifier, contentAlignment = Alignment.Center) {
        Canvas(Modifier.matchParentSize()) {
            val sw = stroke.toPx()
            val d = size.minDimension - sw
            val topLeft = Offset((size.width - d) / 2, (size.height - d) / 2)
            val arcSize = Size(d, d)
            drawArc(track, 0f, 360f, false, topLeft, arcSize, style = Stroke(sw))
            rotate(-90f) {
                drawArc(
                    Brush.sweepGradient(colors + colors.first()),
                    0f, 360f * animated.coerceAtMost(1f), false, topLeft, arcSize,
                    style = Stroke(sw, cap = StrokeCap.Round),
                )
                if (animated > 1f) {
                    drawArc(
                        overColor, 0f, 360f * (animated - 1f), false, topLeft, arcSize,
                        style = Stroke(sw * 0.55f, cap = StrokeCap.Round),
                    )
                }
            }
        }
        content()
    }
}

@Composable
fun statusColor(status: SlotStatus): Color {
    val e = LocalExtra.current
    return when (status) {
        SlotStatus.ON_TIME -> e.success
        SlotStatus.EARLY, SlotStatus.LATE -> e.warning
        SlotStatus.MISSED -> e.danger
        SlotStatus.DUE -> MaterialTheme.colorScheme.primary
        SlotStatus.UPCOMING -> MaterialTheme.colorScheme.onSurfaceVariant
    }
}

fun statusLabel(status: SlotStatus, delta: Long?): String = when (status) {
    SlotStatus.ON_TIME -> "No horário"
    SlotStatus.EARLY -> "${-(delta ?: 0)} min antes"
    SlotStatus.LATE -> "${delta ?: 0} min depois"
    SlotStatus.MISSED -> "Pendente"
    SlotStatus.DUE -> "Agora"
    SlotStatus.UPCOMING -> "Previsto"
}

@Composable
fun StatusChip(status: SlotStatus, delta: Long?, modifier: Modifier = Modifier) {
    val c = statusColor(status)
    Row(
        modifier
            .clip(CircleShape)
            .background(c.copy(alpha = 0.16f))
            .padding(horizontal = 10.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.size(7.dp).clip(CircleShape).background(c))
        Spacer(Modifier.width(6.dp))
        Text(statusLabel(status, delta), style = MaterialTheme.typography.labelMedium, color = c, fontWeight = FontWeight.SemiBold)
    }
}

@Composable
fun SourceIcon(p: Punch, tint: Color = MaterialTheme.colorScheme.onSurfaceVariant) {
    Icon(
        if (p.source == PunchSource.EMAIL) Icons.Outlined.Email else Icons.Outlined.TouchApp,
        contentDescription = if (p.source == PunchSource.EMAIL) "Comprovante por e-mail" else "Lançada manualmente",
        tint = tint,
        modifier = Modifier.size(16.dp),
    )
}

@Composable
fun SectionTitle(text: String, modifier: Modifier = Modifier) {
    Text(
        text.uppercase(),
        style = MaterialTheme.typography.labelSmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = modifier.padding(start = 4.dp, top = 8.dp, bottom = 8.dp),
    )
}

@Composable
fun ConfirmDeleteDialog(punch: Punch, onConfirm: () -> Unit, onDismiss: () -> Unit) {
    val dt = punch.timestamp.toLocalDateTime()
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Excluir batida?") },
        text = {
            Text(
                "A batida de ${dt.toLocalDate().format(BR_DATE)} às ${dt.hhmm()} será removida." +
                    if (punch.source == PunchSource.EMAIL) "\n\nEla não será importada de novo deste e-mail." else ""
            )
        },
        confirmButton = {
            TextButton(onClick = { onConfirm(); onDismiss() }) {
                Text("Excluir", color = LocalExtra.current.danger)
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancelar") } },
    )
}

val BR_DATE: java.time.format.DateTimeFormatter = java.time.format.DateTimeFormatter.ofPattern("dd/MM/yyyy")

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TimePickerDialog(
    title: String,
    initial: LocalTime,
    onConfirm: (LocalTime) -> Unit,
    onDismiss: () -> Unit,
) {
    val state = rememberTimePickerState(initial.hour, initial.minute, is24Hour = true)
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = { Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) { TimePicker(state) } },
        confirmButton = {
            TextButton(onClick = { onConfirm(LocalTime.of(state.hour, state.minute)); onDismiss() }) { Text("OK") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancelar") } },
    )
}

/** Lançamento manual: escolhe a data (opcional) e a hora. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ManualPunchDialog(
    initialDate: LocalDate,
    onConfirm: (LocalDateTime) -> Unit,
    onDismiss: () -> Unit,
) {
    var date by remember { mutableStateOf(initialDate) }
    var pickingDate by remember { mutableStateOf(false) }
    val now = LocalTime.now()
    val timeState = rememberTimePickerState(now.hour, now.minute, is24Hour = true)

    if (pickingDate) {
        val ds = rememberDatePickerState(
            initialSelectedDateMillis = date.atStartOfDay().toInstant(ZoneOffset.UTC).toEpochMilli()
        )
        DatePickerDialog(
            onDismissRequest = { pickingDate = false },
            confirmButton = {
                TextButton(onClick = {
                    ds.selectedDateMillis?.let { date = Instant.ofEpochMilli(it).atZone(ZoneOffset.UTC).toLocalDate() }
                    pickingDate = false
                }) { Text("OK") }
            },
        ) { DatePicker(ds) }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Lançar batida manual") },
        text = {
            Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp)) {
                TextButton(onClick = { pickingDate = true }) { Text("Data: ${date.format(BR_DATE)}  ✎") }
                TimePicker(timeState)
            }
        },
        confirmButton = {
            TextButton(onClick = { onConfirm(date.atTime(timeState.hour, timeState.minute)); onDismiss() }) { Text("Lançar") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancelar") } },
    )
}

/** "1h36", "1h", "45 min". */
fun durationLabel(minutes: Int): String = when {
    minutes < 60 -> "$minutes min"
    minutes % 60 == 0 -> "${minutes / 60}h"
    else -> "${minutes / 60}h${(minutes % 60).toString().padStart(2, '0')}"
}

/** Tempo de almoço com precisão de minuto: digitar ou ajustar de 1 em 1 / 5 em 5. */
@Composable
fun LunchDurationDialog(initial: Int, onConfirm: (Int) -> Unit, onDismiss: () -> Unit) {
    var text by remember { mutableStateOf(initial.toString()) }
    val minutes = text.toIntOrNull()
    val valid = minutes != null && minutes in 0..240
    fun set(v: Int) { text = v.coerceIn(0, 240).toString() }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Tempo de almoço") },
        text = {
            Column {
                androidx.compose.material3.OutlinedTextField(
                    value = text,
                    onValueChange = { v -> text = v.filter(Char::isDigit).take(3) },
                    label = { Text("Minutos") },
                    singleLine = true,
                    keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(keyboardType = androidx.compose.ui.text.input.KeyboardType.Number),
                    supportingText = { Text(if (valid) "= ${durationLabel(minutes!!)}" else "De 0 a 240 minutos") },
                    isError = !valid,
                    modifier = Modifier.fillMaxWidth(),
                )
                Spacer(Modifier.height(8.dp))
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    listOf(-5, -1, +1, +5).forEach { d ->
                        androidx.compose.material3.FilledTonalButton(
                            onClick = { set((minutes ?: initial) + d) },
                            contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 12.dp),
                        ) { Text(if (d > 0) "+$d" else "−${-d}") }
                    }
                }
            }
        },
        confirmButton = { TextButton(enabled = valid, onClick = { onConfirm(minutes!!); onDismiss() }) { Text("OK") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancelar") } },
    )
}
