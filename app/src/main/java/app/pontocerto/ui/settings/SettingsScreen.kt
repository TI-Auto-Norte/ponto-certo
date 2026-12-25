package app.pontocerto.ui.settings

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.PowerManager
import android.provider.Settings as AndroidSettings
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Troubleshoot
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.material.icons.outlined.FolderOpen
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.RadioButton
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material.icons.outlined.BeachAccess
import androidx.compose.material.icons.outlined.DeleteOutline
import app.pontocerto.domain.toLocalDateTime
import androidx.compose.foundation.lazy.items
import androidx.compose.runtime.rememberCoroutineScope
import kotlinx.coroutines.launch
import androidx.compose.material.icons.outlined.Remove
import androidx.compose.material.icons.outlined.Science
import androidx.compose.material.icons.outlined.Visibility
import androidx.compose.material.icons.outlined.VisibilityOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import app.pontocerto.PontoApp
import app.pontocerto.data.LayoutStyle
import app.pontocerto.data.MailProvider
import app.pontocerto.data.Settings
import app.pontocerto.data.ThemeMode
import app.pontocerto.domain.formatMinutes
import app.pontocerto.domain.hhmm
import app.pontocerto.email.PunchEmailParser
import app.pontocerto.ui.components.BR_DATE
import app.pontocerto.ui.components.SectionTitle
import app.pontocerto.ui.components.SurfaceCard
import app.pontocerto.ui.components.TimePickerDialog
import app.pontocerto.ui.theme.LocalExtra
import app.pontocerto.ui.theme.Palettes
import app.pontocerto.ui.theme.Tabular
import java.time.DayOfWeek
import java.time.LocalDateTime
import java.time.LocalTime

data class SettingsActions(
    val update: ((Settings) -> Settings) -> Unit,
    val imapPassword: () -> String,
    val setImapPassword: (String) -> Unit,
    val connectGoogle: () -> Unit,
    val syncNow: (Int) -> Unit,
    val requestNotifications: () -> Unit,
    val listFolders: suspend () -> List<String>?,
    val diagnose: suspend () -> List<String>,
    val deletedPunches: suspend () -> List<app.pontocerto.data.Punch> = { emptyList() },
    val restorePunch: (app.pontocerto.data.Punch) -> Unit = {},
    val health: List<app.pontocerto.health.HealthItem> = emptyList(),
    val openHealth: () -> Unit = {},
    val openWizard: () -> Unit = {},
)

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SettingsScreen(s: Settings, wide: Boolean, actions: SettingsActions) {
    val up = actions.update
    var timeEdit by remember { mutableStateOf<Triple<String, LocalTime, (LocalTime) -> Unit>?>(null) }
    timeEdit?.let { (title, t, set) -> TimePickerDialog(title, t, set) { timeEdit = null } }
    var lunchEdit by remember { mutableStateOf(false) }
    if (lunchEdit) app.pontocerto.ui.components.LunchDurationDialog(s.lunchMinutes, { m -> up { it.copy(lunchMinutes = m) } }) { lunchEdit = false }
    var parserTest by remember { mutableStateOf(false) }
    if (parserTest) ParserTestDialog(s) { parserTest = false }
    var diagnosing by remember { mutableStateOf(false) }
    if (diagnosing) DiagnoseDialog(actions.diagnose) { diagnosing = false }
    var trash by remember { mutableStateOf(false) }
    if (trash) DeletedDialog(actions.deletedPunches, actions.restorePunch) { trash = false }

    LazyVerticalGrid(
        columns = GridCells.Fixed(if (wide) 2 else 1),
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 18.dp, end = 18.dp, top = 12.dp, bottom = 100.dp),
        horizontalArrangement = Arrangement.spacedBy(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item(span = { GridItemSpan(maxLineSpan) }) {
            Text("Configurações", style = MaterialTheme.typography.headlineLarge, color = MaterialTheme.colorScheme.onBackground)
        }
        if (actions.health.isNotEmpty()) item(span = { GridItemSpan(maxLineSpan) }) {
            app.pontocerto.ui.health.HealthSummaryCard(actions.health, actions.openHealth)
        }

        // ------------------------------------------------------------------ Jornada
        item {
            Section("Jornada") {
                Stepper(
                    "Carga horária semanal", "${fmtHours(s.weeklyHours)}h",
                    onMinus = { up { it.copy(weeklyHours = (it.weeklyHours - 0.5).coerceAtLeast(1.0)) } },
                    onPlus = { up { it.copy(weeklyHours = (it.weeklyHours + 0.5).coerceAtMost(80.0)) } },
                )
                Divider()
                Text("Dias de trabalho", style = MaterialTheme.typography.bodyLarge)
                Spacer(Modifier.height(8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    val names = listOf("S", "T", "Q", "Q", "S", "S", "D")
                    DayOfWeek.entries.forEachIndexed { i, d ->
                        val on = d in s.workDays
                        Box(
                            Modifier.size(38.dp).clip(CircleShape)
                                .background(if (on) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceVariant)
                                .clickable { up { it.copy(workDays = if (on) it.workDays - d else it.workDays + d) } },
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(names[i], color = if (on) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant, fontWeight = FontWeight.Bold)
                        }
                    }
                }
                Divider()
                TimeRow("Horário de entrada", s.entryTime) { timeEdit = Triple("Entrada", s.entryTime) { t -> up { it.copy(entryTime = t) } } }
                TimeRow("Início do almoço", s.lunchStart) { timeEdit = Triple("Início do almoço", s.lunchStart) { t -> up { it.copy(lunchStart = t) } } }
                Stepper(
                    "Tempo de almoço", app.pontocerto.ui.components.durationLabel(s.lunchMinutes),
                    onMinus = { up { it.copy(lunchMinutes = (it.lunchMinutes - 1).coerceAtLeast(0)) } },
                    onPlus = { up { it.copy(lunchMinutes = (it.lunchMinutes + 1).coerceAtMost(240)) } },
                    onValueClick = { lunchEdit = true },
                )
                Hint("Toque no tempo para digitar os minutos (ex.: 96 para 1h36).")
                TimeRow("Horário de saída", s.exitTime) { timeEdit = Triple("Saída", s.exitTime) { t -> up { it.copy(exitTime = t) } } }
                Divider()
                Stepper(
                    "Tolerância do ponto", "${s.toleranceMinutes} min",
                    onMinus = { up { it.copy(toleranceMinutes = (it.toleranceMinutes - 1).coerceAtLeast(0)) } },
                    onPlus = { up { it.copy(toleranceMinutes = (it.toleranceMinutes + 1).coerceAtMost(60)) } },
                )
                val mismatch = kotlin.math.abs(s.scheduledMinutes - s.dailyTargetMinutes) > 5
                Hint(
                    "Carga diária: ${formatMinutes(s.dailyTargetMinutes.toLong())} · horários somam ${formatMinutes(s.scheduledMinutes.toLong())}" +
                        if (mismatch) "\nOs horários não fecham com a carga semanal; o saldo usa a carga semanal." else "",
                    warn = mismatch,
                )
            }
        }

        // ------------------------------------------------------------------ Folgas
        item { DaysOffSection(s, up) }
        item { VacationSection(s, up) }

        // ------------------------------------------------------------------ E-mail
        item {
            Section("Conta de e-mail") {
                SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
                    MailProvider.entries.forEachIndexed { i, p ->
                        SegmentedButton(
                            selected = s.provider == p,
                            onClick = { up { it.copy(provider = p) } },
                            shape = SegmentedButtonDefaults.itemShape(i, MailProvider.entries.size),
                        ) { Text(if (p == MailProvider.GOOGLE) "Google" else "IMAP", maxLines = 1) }
                    }
                }
                Spacer(Modifier.height(12.dp))
                LocalTextField("E-mail", s.email, KeyboardType.Email) { v -> up { it.copy(email = v) } }
                if (s.provider == MailProvider.GOOGLE) {
                    Spacer(Modifier.height(10.dp))
                    Button(onClick = actions.connectGoogle, modifier = Modifier.fillMaxWidth(), enabled = s.email.isNotBlank()) {
                        Text("Conectar e autorizar Gmail")
                    }
                    Hint("Acesso somente leitura (gmail.readonly). Requer o Client ID OAuth configurado — veja o README.")
                } else {
                    Spacer(Modifier.height(10.dp))
                    LocalTextField("Servidor IMAP", s.imapHost) { v -> up { it.copy(imapHost = v) } }
                    Spacer(Modifier.height(10.dp))
                    PasswordField(actions.imapPassword(), actions.setImapPassword)
                    Hint("No Gmail: ative a verificação em 2 etapas e gere uma senha de app em myaccount.google.com/apppasswords. A senha fica criptografada no aparelho.")
                }
                Divider()
                FolderPicker(s, actions.listFolders) { v -> up { it.copy(mailFolder = v) } }
                Divider()
                Text("Filtros do comprovante", style = MaterialTheme.typography.titleSmall)
                Spacer(Modifier.height(8.dp))
                LocalTextField("Remetente contém (opcional)", s.senderFilter) { v -> up { it.copy(senderFilter = v) } }
                Spacer(Modifier.height(8.dp))
                LocalTextField("Assunto contém", s.subjectFilter) { v -> up { it.copy(subjectFilter = v) } }
                Hint("Separe alternativas por vírgula. Padrão Carol/TOTVS: remetente \"carol\" (naoresponda@carol.ai) e assunto \"Comprovante Clock-In\".")
                Divider()
                Text("Buscar dias anteriores", style = MaterialTheme.typography.bodyLarge)
                Text(
                    if (s.daysBack == 0) "Somente hoje" else "Hoje e os ${s.daysBack} dias anteriores",
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.primary,
                )
                var back by remember(s.daysBack) { mutableIntStateOf(s.daysBack) }
                Slider(
                    value = back.toFloat(), onValueChange = { back = it.toInt() },
                    onValueChangeFinished = { up { it.copy(daysBack = back) } },
                    valueRange = 0f..30f, steps = 29,
                )
                SwitchRow(
                    "Usar hora de recebimento", "Se o comprovante não tiver horário legível, usa a hora em que o e-mail chegou",
                    s.useReceivedTimeFallback,
                ) { v -> up { it.copy(useReceivedTimeFallback = v) } }
                Spacer(Modifier.height(8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedButton(onClick = { actions.syncNow(s.daysBack) }, modifier = Modifier.weight(1f)) {
                        Text(if (s.daysBack == 0) "Buscar hoje" else "Buscar ${s.daysBack + 1} dias")
                    }
                    OutlinedButton(onClick = { parserTest = true }, modifier = Modifier.weight(1f)) {
                        Icon(Icons.Outlined.Science, null, Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Testar leitor")
                    }
                }
                Spacer(Modifier.height(8.dp))
                Button(onClick = { diagnosing = true }, modifier = Modifier.fillMaxWidth(), enabled = s.isMailConfigured) {
                    Icon(Icons.Outlined.Troubleshoot, null, Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text("Diagnosticar busca")
                }
                Hint("Não encontra as batidas? O diagnóstico mostra os e-mails encontrados e por que cada um foi aceito ou descartado.")
                Spacer(Modifier.height(8.dp))
                androidx.compose.material3.OutlinedButton(onClick = { trash = true }, modifier = Modifier.fillMaxWidth()) {
                    Icon(Icons.Outlined.DeleteOutline, null, Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text("Batidas excluídas")
                }
                Hint("Batidas de comprovante que você excluiu não voltam na busca. Aqui dá para restaurá-las.")
            }
        }

        // ------------------------------------------------------------------ Busca automática
        item {
            Section("Busca automática") {
                SwitchRow(
                    "Buscar batida automaticamente",
                    "Ao chegar o horário de uma batida, procura o comprovante até encontrá-lo",
                    s.autoSearchEnabled,
                ) { v -> up { it.copy(autoSearchEnabled = v) } }
                if (s.autoSearchEnabled) {
                    Divider()
                    ChipChoice("Frequência", listOf(5, 10, 15, 20, 30), s.autoSearchIntervalMin, { "$it min" }) { v ->
                        up { it.copy(autoSearchIntervalMin = v) }
                    }
                    Spacer(Modifier.height(10.dp))
                    ChipChoice("Procurar por até", listOf(30, 60, 90, 120, 180), s.autoSearchWindowMin, { if (it < 60) "$it min" else "${it / 60}h${if (it % 60 > 0) "%02d".format(it % 60) else ""}" }) { v ->
                        up { it.copy(autoSearchWindowMin = v) }
                    }
                    Hint("O Android pode atrasar alguns minutos as buscas em modo de economia de bateria.")
                }
            }
        }

        // ------------------------------------------------------------------ Lembretes
        item {
            Section("Alarmes e alertas") {
                SwitchRow("Lembrete antes de cada batida", "Toca um alarme para você não esquecer", s.alarmsEnabled) { v ->
                    up { it.copy(alarmsEnabled = v) }
                }
                if (s.alarmsEnabled) {
                    Spacer(Modifier.height(6.dp))
                    ChipChoice("Antecedência", listOf(0, 2, 5, 10, 15), s.alarmMinutesBefore, { if (it == 0) "Na hora" else "$it min" }) { v ->
                        up { it.copy(alarmMinutesBefore = v) }
                    }
                }
                Divider()
                SwitchRow("Alerta de batida atrasada", "Avisa se passar da tolerância sem comprovante", s.lateAlertEnabled) { v ->
                    up { it.copy(lateAlertEnabled = v) }
                }
                SwitchRow("Avisar quando a batida for encontrada", null, s.notifyOnDetected) { v -> up { it.copy(notifyOnDetected = v) } }
                SwitchRow("Alerta de hora extra", "Avisa ao chegar a 2h além da jornada", s.overtimeAlertEnabled) { v ->
                    up { it.copy(overtimeAlertEnabled = v) }
                }
                SwitchRow("Interjornada e intervalo (CLT)", "Mostra aviso se o descanso entre jornadas for < 11h ou o almoço < 1h", s.restAlertEnabled) { v ->
                    up { it.copy(restAlertEnabled = v) }
                }
            }
        }

        // ------------------------------------------------------------------ Permissões
        item { PermissionsSection(actions.requestNotifications) }

        // ------------------------------------------------------------------ Aparência
        item(span = { GridItemSpan(maxLineSpan) }) {
            Section("Aparência") {
                Text("Tema de cores", style = MaterialTheme.typography.titleSmall)
                Spacer(Modifier.height(10.dp))
                Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    Palettes.all.forEach { p ->
                        if (p.dynamic && Build.VERSION.SDK_INT < Build.VERSION_CODES.S) return@forEach
                        val sel = s.themeId == p.id
                        Column(
                            Modifier.width(118.dp).clip(MaterialTheme.shapes.medium)
                                .border(
                                    if (sel) BorderStroke(2.5.dp, MaterialTheme.colorScheme.primary) else BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                                    MaterialTheme.shapes.medium,
                                )
                                .clickable { up { it.copy(themeId = p.id) } }
                                .padding(8.dp),
                        ) {
                            Box(
                                Modifier.fillMaxWidth().height(70.dp).clip(RoundedCornerShape(12.dp))
                                    .background(Brush.linearGradient(p.lightBackdrop ?: p.lightHero ?: p.gradient)),
                                contentAlignment = Alignment.BottomStart,
                            ) {
                                Row(Modifier.padding(8.dp), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                    listOf(p.primary, p.secondary, p.tertiary).forEach { c ->
                                        Box(Modifier.size(12.dp).clip(CircleShape).background(c).border(1.dp, Color.White.copy(alpha = 0.6f), CircleShape))
                                    }
                                }
                                if (sel) Icon(
                                    Icons.Outlined.CheckCircle, null, tint = Color.White,
                                    modifier = Modifier.align(Alignment.TopEnd).padding(6.dp).size(20.dp),
                                )
                            }
                            Spacer(Modifier.height(6.dp))
                            Text(p.name, style = MaterialTheme.typography.labelLarge)
                            Text(p.tagline, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 2, minLines = 2)
                        }
                    }
                }
                Divider()
                Text("Layout da tela inicial", style = MaterialTheme.typography.titleSmall)
                Spacer(Modifier.height(10.dp))
                FlowRow(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    LayoutStyle.entries.forEach { l ->
                        LayoutOption(l, s.layoutStyle == l) { up { it.copy(layoutStyle = l) } }
                    }
                }
                Divider()
                Text("Modo", style = MaterialTheme.typography.titleSmall)
                Spacer(Modifier.height(8.dp))
                SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
                    ThemeMode.entries.forEachIndexed { i, m ->
                        SegmentedButton(
                            selected = s.themeMode == m,
                            onClick = { up { it.copy(themeMode = m) } },
                            shape = SegmentedButtonDefaults.itemShape(i, ThemeMode.entries.size),
                        ) { Text(m.label) }
                    }
                }
            }
        }
        item {
            val ctx = androidx.compose.ui.platform.LocalContext.current
            Section("Sobre") {
                Text("Ponto Certo ${app.pontocerto.BuildConfig.VERSION_NAME}", style = MaterialTheme.typography.titleSmall)
                Hint("O app avisa na tela inicial quando houver uma versão nova. Atualizar por cima mantém suas batidas e ajustes.")
                Spacer(Modifier.height(8.dp))
                androidx.compose.material3.OutlinedButton(onClick = {
                    runCatching {
                        ctx.startActivity(
                            android.content.Intent(android.content.Intent.ACTION_VIEW, android.net.Uri.parse(app.pontocerto.update.UpdateChecker.RELEASES_PAGE))
                                .addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)
                        )
                    }
                }) { Text("Ver versões publicadas") }
                Spacer(Modifier.height(4.dp))
                androidx.compose.material3.OutlinedButton(onClick = actions.openWizard) { Text("Refazer o assistente de configuração") }
            }
        }
    }
}

// ---------------------------------------------------------------------- blocos reutilizáveis

@Composable
private fun Section(title: String, content: @Composable () -> Unit) {
    Column {
        SectionTitle(title)
        SurfaceCard(Modifier.fillMaxWidth()) { content() }
    }
}

@Composable
private fun Divider() = HorizontalDivider(Modifier.padding(vertical = 14.dp), color = MaterialTheme.colorScheme.outlineVariant)

@Composable
private fun Hint(text: String, warn: Boolean = false) {
    Text(
        text, style = MaterialTheme.typography.bodySmall,
        color = if (warn) LocalExtra.current.warning else MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(top = 8.dp),
    )
}

@Composable
private fun Stepper(label: String, value: String, onMinus: () -> Unit, onPlus: () -> Unit, onValueClick: (() -> Unit)? = null) {
    Row(Modifier.fillMaxWidth().padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(label, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
        FilledTonalIconButton(onClick = onMinus, modifier = Modifier.size(36.dp)) { Icon(Icons.Outlined.Remove, "Diminuir") }
        Text(
            value, style = MaterialTheme.typography.titleMedium.merge(Tabular),
            color = if (onValueClick != null) MaterialTheme.colorScheme.primary else androidx.compose.ui.graphics.Color.Unspecified,
            textDecoration = if (onValueClick != null) androidx.compose.ui.text.style.TextDecoration.Underline else null,
            modifier = Modifier.widthIn(min = 72.dp)
                .then(if (onValueClick != null) Modifier.clip(RoundedCornerShape(8.dp)).clickable(onClick = onValueClick) else Modifier)
                .padding(horizontal = 8.dp, vertical = 4.dp),
            textAlign = androidx.compose.ui.text.style.TextAlign.Center,
        )
        FilledTonalIconButton(onClick = onPlus, modifier = Modifier.size(36.dp)) { Icon(Icons.Outlined.Add, "Aumentar") }
    }
}

@Composable
private fun TimeRow(label: String, time: LocalTime, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().clip(MaterialTheme.shapes.small).clickable(onClick = onClick).padding(vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(label, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
        Text(
            time.hhmm(),
            style = MaterialTheme.typography.titleLarge.merge(Tabular),
            color = MaterialTheme.colorScheme.primary,
            modifier = Modifier.clip(MaterialTheme.shapes.small).background(MaterialTheme.colorScheme.primaryContainer).padding(horizontal = 14.dp, vertical = 6.dp),
        )
    }
}

@Composable
private fun SwitchRow(title: String, subtitle: String?, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(
        Modifier.fillMaxWidth().clickable { onChange(!checked) }.padding(vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f).padding(end = 12.dp)) {
            Text(title, style = MaterialTheme.typography.bodyLarge)
            subtitle?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant) }
        }
        Switch(checked, onChange)
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ChipChoice(label: String, options: List<Int>, selected: Int, fmt: (Int) -> String, onSelect: (Int) -> Unit) {
    Text(label, style = MaterialTheme.typography.bodyLarge)
    Spacer(Modifier.height(6.dp))
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        options.forEach { o -> FilterChip(selected = o == selected, onClick = { onSelect(o) }, label = { Text(fmt(o)) }) }
    }
}

@Composable
private fun LocalTextField(label: String, value: String, keyboard: KeyboardType = KeyboardType.Text, onChange: (String) -> Unit) {
    var local by remember { mutableStateOf(value) }
    OutlinedTextField(
        value = local,
        onValueChange = { local = it; onChange(it) },
        label = { Text(label) },
        singleLine = true,
        keyboardOptions = KeyboardOptions(keyboardType = keyboard),
        modifier = Modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.medium,
    )
}

@Composable
private fun PasswordField(initial: String, onChange: (String) -> Unit) {
    var v by remember { mutableStateOf(initial) }
    var show by remember { mutableStateOf(false) }
    OutlinedTextField(
        value = v,
        onValueChange = { v = it.replace(" ", ""); onChange(v) },
        label = { Text("Senha de app") },
        singleLine = true,
        visualTransformation = if (show) VisualTransformation.None else PasswordVisualTransformation(),
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
        trailingIcon = {
            IconButton(onClick = { show = !show }) {
                Icon(if (show) Icons.Outlined.VisibilityOff else Icons.Outlined.Visibility, "Mostrar senha")
            }
        },
        modifier = Modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.medium,
    )
}

@Composable
private fun LayoutOption(l: LayoutStyle, selected: Boolean, onClick: () -> Unit) {
    val g = LocalExtra.current.gradient
    val c = MaterialTheme.colorScheme
    Column(
        Modifier.width(150.dp).clip(MaterialTheme.shapes.medium)
            .border(if (selected) BorderStroke(2.5.dp, c.primary) else BorderStroke(1.dp, c.outlineVariant), MaterialTheme.shapes.medium)
            .clickable(onClick = onClick).padding(10.dp),
    ) {
        // Miniatura do layout
        Column(
            Modifier.fillMaxWidth().height(96.dp).clip(RoundedCornerShape(10.dp)).background(c.surfaceVariant).padding(6.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            when (l) {
                LayoutStyle.HERO -> {
                    Box(Modifier.fillMaxWidth().height(40.dp).clip(RoundedCornerShape(6.dp)).background(Brush.linearGradient(g)))
                    Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        repeat(2) { Box(Modifier.weight(1f).height(18.dp).clip(RoundedCornerShape(4.dp)).background(c.surfaceContainerHighest)) }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        repeat(2) { Box(Modifier.weight(1f).height(18.dp).clip(RoundedCornerShape(4.dp)).background(c.surfaceContainerHighest)) }
                    }
                }
                LayoutStyle.TIMELINE -> {
                    Box(Modifier.fillMaxWidth().height(22.dp).clip(RoundedCornerShape(4.dp)).background(c.surfaceContainerHighest))
                    repeat(4) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Box(Modifier.size(9.dp).clip(CircleShape).background(g.first()))
                            Spacer(Modifier.width(4.dp))
                            Box(Modifier.weight(1f).height(9.dp).clip(RoundedCornerShape(3.dp)).background(c.surfaceContainerHighest))
                        }
                    }
                }
                LayoutStyle.COMPACT -> {
                    Row(horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                        repeat(3) { Box(Modifier.weight(1f).height(16.dp).clip(RoundedCornerShape(3.dp)).background(c.surfaceContainerHighest)) }
                    }
                    Box(Modifier.fillMaxWidth().height(4.dp).clip(CircleShape).background(Brush.horizontalGradient(g)))
                    repeat(4) { Box(Modifier.fillMaxWidth().height(9.dp).clip(RoundedCornerShape(2.dp)).background(c.surfaceContainerHighest)) }
                }
            }
        }
        Spacer(Modifier.height(6.dp))
        Text(l.label, style = MaterialTheme.typography.labelLarge)
        Text(l.description, style = MaterialTheme.typography.labelSmall, color = c.onSurfaceVariant, minLines = 2, maxLines = 2)
    }
}

// ---------------------------------------------------------------------- pasta de busca

@Composable
private fun FolderPicker(s: Settings, list: suspend () -> List<String>?, onChange: (String) -> Unit) {
    val scope = rememberCoroutineScope()
    var version by remember { mutableIntStateOf(0) }
    var local by remember(version) { mutableStateOf(s.mailFolder) }
    var loading by remember { mutableStateOf(false) }
    var folders by remember { mutableStateOf<List<String>?>(null) }
    val google = s.provider == MailProvider.GOOGLE

    Text("Onde procurar", style = MaterialTheme.typography.titleSmall)
    Spacer(Modifier.height(8.dp))
    OutlinedTextField(
        value = local,
        onValueChange = { local = it; onChange(it) },
        label = { Text((if (google) "Marcador" else "Pasta") + " · vazio = todos os e-mails") },
        placeholder = { Text("Todos os e-mails") },
        singleLine = true,
        modifier = Modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.medium,
        trailingIcon = {
            if (local.isNotEmpty()) IconButton(onClick = { local = ""; onChange(""); version++ }) {
                Icon(Icons.Outlined.Close, "Limpar (todos os e-mails)")
            }
        },
    )
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(
            if (local.isBlank()) "Vazio = todos os e-mails (inclui arquivados e marcadores; ignora spam e lixeira)."
            else "Procurando somente em \"$local\".",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.weight(1f).padding(top = 6.dp),
        )
        TextButton(
            enabled = !loading && s.isMailConfigured,
            onClick = {
                scope.launch {
                    loading = true
                    folders = list()
                    loading = false
                }
            },
        ) {
            if (loading) CircularProgressIndicator(Modifier.size(16.dp), strokeWidth = 2.dp)
            else Icon(Icons.Outlined.FolderOpen, null, Modifier.size(18.dp))
            Spacer(Modifier.width(6.dp))
            Text("Escolher")
        }
    }

    folders?.let { list ->
        AlertDialog(
            onDismissRequest = { folders = null },
            title = { Text(if (google) "Escolher marcador" else "Escolher pasta") },
            text = {
                LazyColumn(Modifier.heightIn(max = 420.dp)) {
                    item {
                        FolderOption("Todos os e-mails", "Recomendado", local.isBlank()) {
                            local = ""; onChange(""); version++; folders = null
                        }
                    }
                    items(list) { f ->
                        FolderOption(folderLabel(f), f.takeIf { folderLabel(it) != it }, local == f) {
                            local = f; onChange(f); version++; folders = null
                        }
                    }
                }
            },
            confirmButton = { TextButton(onClick = { folders = null }) { Text("Fechar") } },
        )
    }
}

private fun folderLabel(f: String) = if (f.equals("INBOX", true)) "Caixa de entrada" else f

@Composable
private fun FolderOption(title: String, subtitle: String?, selected: Boolean, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().clip(MaterialTheme.shapes.small).clickable(onClick = onClick).padding(vertical = 10.dp, horizontal = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        RadioButton(selected = selected, onClick = onClick)
        Column(Modifier.padding(start = 6.dp)) {
            Text(title, style = MaterialTheme.typography.bodyLarge)
            subtitle?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant) }
        }
    }
}

// ---------------------------------------------------------------------- permissões

@Composable
private fun PermissionsSection(requestNotifications: () -> Unit) {
    val ctx = LocalContext.current
    var tick by remember { mutableIntStateOf(0) }
    val owner = LocalLifecycleOwner.current
    DisposableEffect(owner) {
        val obs = LifecycleEventObserver { _, e -> if (e == Lifecycle.Event.ON_RESUME) tick++ }
        owner.lifecycle.addObserver(obs)
        onDispose { owner.lifecycle.removeObserver(obs) }
    }
    @Suppress("UNUSED_EXPRESSION") tick
    val notif = Build.VERSION.SDK_INT < 33 ||
        ContextCompat.checkSelfPermission(ctx, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED
    val exact = runCatching { PontoApp.instance.scheduler.canScheduleExact() }.getOrDefault(true)
    val battery = runCatching {
        ctx.getSystemService(PowerManager::class.java).isIgnoringBatteryOptimizations(ctx.packageName)
    }.getOrDefault(true)

    Section("Permissões") {
        PermRow("Notificações", "Para os lembretes aparecerem", notif) { requestNotifications() }
        PermRow("Alarmes exatos", "Lembretes no minuto certo", exact) {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                ctx.startActivity(Intent(AndroidSettings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM, Uri.parse("package:${ctx.packageName}")))
            }
        }
        PermRow("Sem restrição de bateria", "Evita atrasos na busca automática", battery) {
            ctx.startActivity(Intent(AndroidSettings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS))
        }
    }
}

@Composable
private fun PermRow(title: String, subtitle: String, ok: Boolean, onFix: () -> Unit) {
    val e = LocalExtra.current
    Row(Modifier.fillMaxWidth().padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(10.dp).clip(CircleShape).background(if (ok) e.success else e.warning))
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.bodyLarge)
            Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        if (ok) Text("OK", color = e.success, fontWeight = FontWeight.Bold)
        else TextButton(onClick = onFix) { Text("Permitir") }
    }
}

// ---------------------------------------------------------------------- diagnóstico

@Composable
private fun DiagnoseDialog(run: suspend () -> List<String>, onDismiss: () -> Unit) {
    var lines by remember { mutableStateOf<List<String>?>(null) }
    LaunchedEffect(Unit) { lines = runCatching { run() }.getOrElse { listOf("✗ ${it.message}") } }
    val clipboard = LocalClipboardManager.current
    val e = LocalExtra.current
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Diagnóstico da busca") },
        text = {
            val l = lines
            if (l == null) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    CircularProgressIndicator(Modifier.size(20.dp), strokeWidth = 2.dp)
                    Spacer(Modifier.width(12.dp))
                    Text("Conectando e lendo os e-mails…")
                }
            } else {
                LazyColumn(Modifier.heightIn(max = 480.dp)) {
                    items(l) { line ->
                        Text(
                            line,
                            style = if (line.startsWith("■")) MaterialTheme.typography.labelLarge else MaterialTheme.typography.bodySmall,
                            fontWeight = if (line.startsWith("■")) FontWeight.Bold else FontWeight.Normal,
                            color = when {
                                line.startsWith("✗") -> e.danger
                                line.startsWith("✓") -> e.success
                                line.startsWith("■") -> MaterialTheme.colorScheme.primary
                                else -> MaterialTheme.colorScheme.onSurface
                            },
                            modifier = Modifier.padding(vertical = 1.dp, horizontal = 0.dp)
                                .then(if (line.startsWith("■")) Modifier.padding(top = 6.dp) else Modifier),
                        )
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("Fechar") } },
        dismissButton = {
            lines?.let { l ->
                TextButton(onClick = { clipboard.setText(AnnotatedString(l.joinToString("\n"))) }) { Text("Copiar") }
            }
        },
    )
}

// ---------------------------------------------------------------------- folgas

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun DaysOffSection(s: Settings, up: ((Settings) -> Settings) -> Unit) {
    var picking by remember { mutableStateOf(false) }
    if (picking) DaysOffPicker("Folga ou feriado", onDismiss = { picking = false }) { start, end ->
        val days = generateSequence(start) { it.plusDays(1) }.takeWhile { !it.isAfter(end) }.take(366).toSet()
        up { it.copy(daysOff = it.daysOff + days) }
    }
    val today = java.time.LocalDate.now()
    val upcoming = s.daysOff.filter { !it.isBefore(today) }.sorted()
    val fmt = remember { java.time.format.DateTimeFormatter.ofPattern("EEE dd/MM", java.util.Locale("pt", "BR")) }
    Section("Folgas e feriados") {
        Text(
            "Nos dias marcados o app não toca lembretes nem alertas, e o dia não conta horas negativas.",
            style = MaterialTheme.typography.bodyMedium,
        )
        Spacer(Modifier.height(10.dp))
        if (upcoming.isEmpty()) {
            Hint("Nenhuma folga marcada a partir de hoje.")
        } else {
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                upcoming.forEach { d ->
                    androidx.compose.material3.InputChip(
                        selected = false,
                        onClick = { up { it.copy(daysOff = it.daysOff - d) } },
                        label = { Text(d.format(fmt).replaceFirstChar { c -> c.uppercase() }) },
                        trailingIcon = { Icon(androidx.compose.material.icons.Icons.Outlined.Close, "Remover", Modifier.size(16.dp)) },
                    )
                }
            }
        }
        Spacer(Modifier.height(10.dp))
        androidx.compose.material3.OutlinedButton(onClick = { picking = true }, modifier = Modifier.fillMaxWidth()) {
            Icon(androidx.compose.material.icons.Icons.Outlined.BeachAccess, null, Modifier.size(18.dp))
            Spacer(Modifier.width(8.dp))
            Text("Adicionar folga ou feriado")
        }
        Hint("Toque numa data para marcar um dia, ou em duas para um período. Dias passados podem ser marcados no Histórico.")
    }
}

@Composable
private fun VacationSection(s: Settings, up: ((Settings) -> Settings) -> Unit) {
    var picking by remember { mutableStateOf(false) }
    var removing by remember { mutableStateOf<app.pontocerto.data.Vacation?>(null) }
    if (picking) DaysOffPicker("Período de férias", onDismiss = { picking = false }) { start, end ->
        up { st ->
            // Junta com férias que se sobrepõem ou encostam no novo período.
            val (touch, rest) = st.vacations.partition { !it.end.isBefore(start.minusDays(1)) && !it.start.isAfter(end.plusDays(1)) }
            val merged = app.pontocerto.data.Vacation(
                (touch.map { it.start } + start).min(),
                (touch.map { it.end } + end).max(),
            )
            st.copy(vacations = (rest + merged).sortedBy { it.start })
        }
    }
    removing?.let { v ->
        AlertDialog(
            onDismissRequest = { removing = null },
            title = { Text("Remover férias?") },
            text = { Text("${vacationLabel(v)}. Os lembretes voltam a tocar nesses dias.") },
            confirmButton = { TextButton(onClick = { up { it.copy(vacations = it.vacations - v) }; removing = null }) { Text("Remover") } },
            dismissButton = { TextButton(onClick = { removing = null }) { Text("Cancelar") } },
        )
    }
    val today = java.time.LocalDate.now()
    val upcoming = s.vacations.filter { !it.end.isBefore(today) }.sortedBy { it.start }
    Section("Férias") {
        Text(
            "Marque o período inteiro de uma vez: durante as férias o app não toca lembretes nem alertas, e os dias não contam horas negativas.",
            style = MaterialTheme.typography.bodyMedium,
        )
        Spacer(Modifier.height(10.dp))
        if (upcoming.isEmpty()) {
            Hint("Nenhuma férias marcada.")
        } else {
            upcoming.forEach { v ->
                val now = today in v
                androidx.compose.material3.Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = if (now) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceVariant,
                    modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
                ) {
                    Row(Modifier.padding(start = 14.dp, top = 6.dp, bottom = 6.dp, end = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                        Icon(androidx.compose.material.icons.Icons.Outlined.BeachAccess, null, Modifier.size(20.dp))
                        Spacer(Modifier.width(10.dp))
                        Column(Modifier.weight(1f)) {
                            Text(vacationLabel(v), style = MaterialTheme.typography.bodyLarge)
                            Text(
                                if (now) "Em andamento · ${v.days} dias" else "${v.days} dias",
                                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        IconButton(onClick = { removing = v }) {
                            Icon(androidx.compose.material.icons.Icons.Outlined.Close, "Remover férias")
                        }
                    }
                }
            }
        }
        Spacer(Modifier.height(10.dp))
        androidx.compose.material3.OutlinedButton(onClick = { picking = true }, modifier = Modifier.fillMaxWidth()) {
            Icon(androidx.compose.material.icons.Icons.Outlined.BeachAccess, null, Modifier.size(18.dp))
            Spacer(Modifier.width(8.dp))
            Text("Marcar férias")
        }
        Hint("Toque no primeiro e no último dia das férias.")
    }
}

private fun vacationLabel(v: app.pontocerto.data.Vacation): String {
    val f = java.time.format.DateTimeFormatter.ofPattern("dd/MM", java.util.Locale("pt", "BR"))
    val y = java.time.format.DateTimeFormatter.ofPattern("dd/MM/yyyy", java.util.Locale("pt", "BR"))
    val sameYear = v.start.year == v.end.year && v.start.year == java.time.LocalDate.now().year
    return if (sameYear) "${v.start.format(f)} a ${v.end.format(f)}" else "${v.start.format(y)} a ${v.end.format(y)}"
}

@OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)
@Composable
private fun DaysOffPicker(title: String, onDismiss: () -> Unit, onConfirm: (java.time.LocalDate, java.time.LocalDate) -> Unit) {
    val state = androidx.compose.material3.rememberDateRangePickerState()
    fun toDate(ms: Long) = java.time.Instant.ofEpochMilli(ms).atZone(java.time.ZoneOffset.UTC).toLocalDate()
    androidx.compose.material3.DatePickerDialog(
        onDismissRequest = onDismiss,
        confirmButton = {
            TextButton(
                enabled = state.selectedStartDateMillis != null,
                onClick = {
                    val start = toDate(state.selectedStartDateMillis!!)
                    val end = state.selectedEndDateMillis?.let(::toDate) ?: start
                    onConfirm(start, end)
                    onDismiss()
                },
            ) { Text("Marcar") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancelar") } },
    ) {
        RangePickerBody(state, title)
    }
}

/** Calendário de período usado nas folgas e nas férias (separado para os testes de print). */
@OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)
@Composable
internal fun RangePickerBody(state: androidx.compose.material3.DateRangePickerState, title: String) {
    fun toDate(ms: Long) = java.time.Instant.ofEpochMilli(ms).atZone(java.time.ZoneOffset.UTC).toLocalDate()
    androidx.compose.material3.DateRangePicker(
        state = state,
        modifier = Modifier.heightIn(max = 520.dp),
        title = { Text(title, Modifier.padding(start = 24.dp, top = 16.dp)) },
        // Cabeçalho próprio e compacto: o padrão usa fonte enorme e quebra "Data de término"
        // letra por letra em telas estreitas.
        headline = {
            val f = remember { java.time.format.DateTimeFormatter.ofPattern("EEE, dd/MM/yyyy", java.util.Locale("pt", "BR")) }
            val start = state.selectedStartDateMillis?.let { toDate(it).format(f) }
            val end = state.selectedEndDateMillis?.let { toDate(it).format(f) }
            Column(Modifier.padding(start = 24.dp, end = 12.dp, bottom = 8.dp)) {
                Text(
                    if (start == null) "Toque no primeiro dia" else "De $start",
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                Text(
                    when {
                        start == null -> "e depois no último (ou só em um dia)"
                        end == null -> "Toque no último dia, ou em Marcar para um dia só"
                        else -> "até $end"
                    },
                    style = if (end != null) MaterialTheme.typography.titleMedium else MaterialTheme.typography.bodyMedium,
                    color = if (end != null) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        },
        showModeToggle = false,
    )
}

// ---------------------------------------------------------------------- batidas excluídas

@Composable
private fun DeletedDialog(
    load: suspend () -> List<app.pontocerto.data.Punch>,
    restore: (app.pontocerto.data.Punch) -> Unit,
    onDismiss: () -> Unit,
) {
    var items by remember { mutableStateOf<List<app.pontocerto.data.Punch>?>(null) }
    LaunchedEffect(Unit) { items = runCatching { load() }.getOrDefault(emptyList()) }
    val fmt = remember { java.time.format.DateTimeFormatter.ofPattern("EEE dd/MM 'às' HH:mm", java.util.Locale("pt", "BR")) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Batidas excluídas") },
        text = {
            val l = items
            when {
                l == null -> CircularProgressIndicator(Modifier.size(20.dp), strokeWidth = 2.dp)
                l.isEmpty() -> Text("Nenhuma batida de comprovante excluída nos últimos 30 dias.")
                else -> LazyColumn(Modifier.heightIn(max = 420.dp)) {
                    items(l, key = { it.id }) { p ->
                        Row(Modifier.fillMaxWidth().padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                            Column(Modifier.weight(1f)) {
                                Text(p.timestamp.toLocalDateTime().format(fmt), style = MaterialTheme.typography.bodyLarge)
                                p.nsr?.let { Text("NSR $it", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant) }
                            }
                            TextButton(onClick = { restore(p); items = l - p }) { Text("Restaurar") }
                        }
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("Fechar") } },
    )
}

// ---------------------------------------------------------------------- testador do parser

@Composable
private fun ParserTestDialog(s: Settings, onDismiss: () -> Unit) {
    var text by remember { mutableStateOf("") }
    val result = remember(text) {
        if (text.isBlank()) emptyList()
        else PunchEmailParser.parseAll("", listOf(text), LocalDateTime.now(), allowReceivedFallback = false)
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Testar leitor de comprovante") },
        text = {
            Column {
                Text(
                    "Cole aqui o texto de um e-mail de comprovante para ver o que o app entende.",
                    style = MaterialTheme.typography.bodySmall,
                )
                Spacer(Modifier.height(8.dp))
                OutlinedTextField(text, { text = it }, Modifier.fillMaxWidth().height(160.dp), placeholder = { Text("Comprovante de registro de ponto…") })
                Spacer(Modifier.height(10.dp))
                when {
                    text.isBlank() -> {}
                    result.isEmpty() -> Text("Nenhuma data/hora reconhecida.", color = LocalExtra.current.danger)
                    else -> Text(
                        result.joinToString("\n") { r ->
                            "✓ ${r.dateTime.toLocalDate().format(BR_DATE)} às ${r.dateTime.hhmm()}" + (r.nsr?.let { " · NSR $it" } ?: "")
                        },
                        color = LocalExtra.current.success, fontWeight = FontWeight.SemiBold,
                    )
                }
                if (s.subjectFilter.isNotBlank()) {
                    Text("Filtro de assunto ativo: \"${s.subjectFilter}\"", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(top = 8.dp))
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("Fechar") } },
    )
}

private fun fmtHours(h: Double) = if (h % 1.0 == 0.0) h.toInt().toString() else "%.1f".format(h).replace('.', ',')
