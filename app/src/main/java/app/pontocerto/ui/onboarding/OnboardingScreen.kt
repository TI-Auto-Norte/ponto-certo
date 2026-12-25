package app.pontocerto.ui.onboarding

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AlarmOn
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.ErrorOutline
import androidx.compose.material.icons.outlined.MarkEmailRead
import androidx.compose.material.icons.outlined.OpenInNew
import androidx.compose.material.icons.outlined.Visibility
import androidx.compose.material.icons.outlined.VisibilityOff
import androidx.compose.material.icons.outlined.Widgets
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import app.pontocerto.data.ConnectionTest
import app.pontocerto.data.MailProvider
import app.pontocerto.data.Settings
import app.pontocerto.domain.formatMinutes
import app.pontocerto.domain.hhmm
import app.pontocerto.health.SystemFix
import app.pontocerto.health.SystemStatus
import app.pontocerto.health.rememberSystemStatus
import app.pontocerto.ui.components.SurfaceCard
import app.pontocerto.ui.components.TimePickerDialog
import app.pontocerto.ui.theme.LocalExtra
import kotlinx.coroutines.launch
import java.time.DayOfWeek
import java.time.LocalTime
import java.time.format.DateTimeFormatter
import java.util.Locale

data class OnboardingActions(
    val update: ((Settings) -> Settings) -> Unit,
    val imapPassword: () -> String,
    val setImapPassword: (String) -> Unit,
    /** Testa a conexão procurando comprovantes dos últimos N dias. */
    val testConnection: suspend (days: Int) -> ConnectionTest,
    val requestNotifications: () -> Unit,
    /** Conclui (ou pula) o assistente; [sync] = buscar as batidas em seguida. */
    val finish: (sync: Boolean) -> Unit,
)

private const val STEPS = 6

/** Assistente de primeira configuração: e-mail, teste, jornada e permissões. */
@Composable
fun OnboardingScreen(
    s: Settings,
    actions: OnboardingActions,
    startStep: Int = 0,
    status: SystemStatus = rememberSystemStatus(),
) {
    var step by rememberSaveable { mutableIntStateOf(startStep) }
    var password by remember { mutableStateOf(actions.imapPassword()) }
    var test by remember { mutableStateOf<ConnectionTest?>(null) }
    var testing by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    var testDays by rememberSaveable { mutableIntStateOf(3) }
    val runTest: () -> Unit = {
        if (!testing) scope.launch {
            testing = true; test = null
            test = runCatching { actions.testConnection(testDays) }.getOrElse { ConnectionTest(false, it.message) }
            testing = false
        }
    }
    // Garante o modo IMAP (o único que funciona sem configuração extra no Google).
    LaunchedEffect(Unit) { if (s.provider != MailProvider.IMAP) actions.update { it.copy(provider = MailProvider.IMAP) } }

    Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background).safeDrawingPadding().imePadding(), contentAlignment = Alignment.TopCenter) {
        Column(Modifier.widthIn(max = 640.dp).fillMaxSize()) {
            Row(Modifier.fillMaxWidth().padding(start = 20.dp, end = 8.dp, top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                LinearProgressIndicator(
                    progress = { (step + 1f) / STEPS },
                    modifier = Modifier.weight(1f).height(6.dp).clip(CircleShape),
                )
                if (step < STEPS - 1) TextButton(onClick = { actions.finish(false) }) { Text("Pular") }
                else Spacer(Modifier.height(48.dp))
            }
            AnimatedContent(
                step, label = "passo", modifier = Modifier.weight(1f),
                transitionSpec = { fadeIn() togetherWith fadeOut() },
            ) { st ->
                Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 22.dp, vertical = 12.dp)) {
                    when (st) {
                        0 -> Welcome()
                        1 -> MailStep(s, actions, password) { password = it; actions.setImapPassword(it) }
                        2 -> TestStep(test, testing, testDays, { testDays = it }, runTest)
                        3 -> WorkdayStep(s, actions.update)
                        4 -> PermissionsStep(status, actions.requestNotifications)
                        else -> DoneStep(s, test, status)
                    }
                }
            }
            // Navegação
            val canNext = when (step) {
                1 -> s.email.contains('@') && password.length == 16
                3 -> s.workDays.isNotEmpty()
                else -> true
            }
            Row(Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                if (step > 0) OutlinedButton(onClick = { step-- }) { Text("Voltar") }
                Spacer(Modifier.weight(1f))
                when (step) {
                    0 -> Button(onClick = { step = 1 }) { Text("Começar") }
                    STEPS - 1 -> Button(onClick = { actions.finish(true) }) { Text("Concluir e buscar batidas") }
                    else -> Button(enabled = canNext, onClick = { step++ }) {
                        Text(
                            when {
                                step != 2 || testing || test?.ok == true -> "Continuar"
                                test == null -> "Pular o teste"
                                else -> "Continuar mesmo assim"
                            }
                        )
                    }
                }
            }
        }
    }
}

// ---------------------------------------------------------------------- etapas

@Composable
private fun StepTitle(title: String, subtitle: String) {
    Text(title, style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onBackground)
    Spacer(Modifier.height(6.dp))
    Text(subtitle, style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
    Spacer(Modifier.height(20.dp))
}

@Composable
private fun Welcome() {
    Spacer(Modifier.height(24.dp))
    Text("Bem-vindo ao", style = MaterialTheme.typography.titleLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
    Text("Ponto Certo", style = MaterialTheme.typography.displaySmall, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary)
    Spacer(Modifier.height(12.dp))
    Text(
        "Vamos deixar tudo pronto em uns 3 minutos. Tenha à mão o seu e-mail do Gmail que recebe os comprovantes da Carol.",
        style = MaterialTheme.typography.bodyLarge,
    )
    Spacer(Modifier.height(24.dp))
    Feature(Icons.Outlined.MarkEmailRead, "Lê os comprovantes sozinho", "Cada batida da Carol vira um registro no app, com o NSR.")
    Feature(Icons.Outlined.AlarmOn, "Avisa a hora de bater", "Lembrete antes de cada batida e alerta se o comprovante não chegar.")
    Feature(Icons.Outlined.Widgets, "Saldo do dia na tela", "Horas trabalhadas, saída prevista e widget na tela inicial.")
}

@Composable
private fun Feature(icon: ImageVector, title: String, text: String) {
    Row(Modifier.padding(vertical = 8.dp), verticalAlignment = Alignment.Top) {
        Box(Modifier.size(44.dp).clip(CircleShape).background(MaterialTheme.colorScheme.primaryContainer), contentAlignment = Alignment.Center) {
            Icon(icon, null, tint = MaterialTheme.colorScheme.onPrimaryContainer)
        }
        Spacer(Modifier.width(14.dp))
        Column {
            Text(title, style = MaterialTheme.typography.titleMedium)
            Text(text, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
private fun MailStep(s: Settings, actions: OnboardingActions, pass: String, onPass: (String) -> Unit) {
    val ctx = LocalContext.current
    StepTitle("Seu e-mail", "O app lê só os e-mails da Carol, direto no celular. A senha fica criptografada no aparelho.")
    var email by remember { mutableStateOf(s.email) }
    OutlinedTextField(
        value = email,
        onValueChange = { v -> email = v.trim(); actions.update { it.copy(email = email) } },
        label = { Text("E-mail do Gmail") },
        placeholder = { Text("nome@gmail.com") },
        singleLine = true,
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email),
        modifier = Modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.medium,
    )
    Spacer(Modifier.height(20.dp))
    SurfaceCard(Modifier.fillMaxWidth()) {
        Text("Senha de app", style = MaterialTheme.typography.titleMedium)
        Spacer(Modifier.height(4.dp))
        Text(
            "Não é a senha normal do Gmail. É uma senha de 16 letras criada só para este app:",
            style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(Modifier.height(10.dp))
        Numbered(1, "Toque em Criar senha de app e entre na sua conta Google.")
        Numbered(2, "Se pedir, ative a verificação em 2 etapas.")
        Numbered(3, "Dê o nome \"Ponto Certo\", toque em Criar e copie as 16 letras.")
        Numbered(4, "Volte aqui e cole no campo abaixo.")
        Spacer(Modifier.height(10.dp))
        FilledTonalButton(onClick = { SystemFix.appPasswords(ctx) }, modifier = Modifier.fillMaxWidth()) {
            Icon(Icons.Outlined.OpenInNew, null, Modifier.size(18.dp))
            Spacer(Modifier.width(8.dp))
            Text("Criar senha de app")
        }
        Spacer(Modifier.height(12.dp))
        var show by remember { mutableStateOf(false) }
        OutlinedTextField(
            value = pass,
            onValueChange = { v -> onPass(v.replace(" ", "")) },
            label = { Text("Cole a senha de app") },
            singleLine = true,
            visualTransformation = if (show) VisualTransformation.None else PasswordVisualTransformation(),
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
            trailingIcon = {
                IconButton(onClick = { show = !show }) {
                    Icon(if (show) Icons.Outlined.VisibilityOff else Icons.Outlined.Visibility, "Mostrar senha")
                }
            },
            supportingText = {
                if (pass.isNotEmpty() && pass.length != 16) Text("A senha de app tem 16 letras (você colou ${pass.length}).")
            },
            modifier = Modifier.fillMaxWidth(),
            shape = MaterialTheme.shapes.medium,
        )
    }
}

@Composable
private fun Numbered(n: Int, text: String) {
    Row(Modifier.padding(vertical = 3.dp), verticalAlignment = Alignment.Top) {
        Box(Modifier.size(22.dp).clip(CircleShape).background(MaterialTheme.colorScheme.primary), contentAlignment = Alignment.Center) {
            Text("$n", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onPrimary)
        }
        Spacer(Modifier.width(10.dp))
        Text(text, style = MaterialTheme.typography.bodyMedium)
    }
}

@Composable
private fun TestStep(test: ConnectionTest?, testing: Boolean, days: Int, onDays: (Int) -> Unit, run: () -> Unit) {
    val e = LocalExtra.current
    StepTitle("Testar o e-mail", "O app conecta na sua caixa e procura comprovantes da Carol. Quanto mais dias, mais demora.")
    SurfaceCard(Modifier.fillMaxWidth()) {
        Text("Procurar nos últimos ${if (days == 1) "1 dia" else "$days dias"}", style = MaterialTheme.typography.titleMedium)
        Spacer(Modifier.height(8.dp))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            listOf(1, 3, 7, 15, 30).forEach { d ->
                Chip("$d", days == d, Modifier.weight(1f)) { if (!testing) onDays(d) }
            }
        }
        Spacer(Modifier.height(12.dp))
        Button(onClick = run, enabled = !testing, modifier = Modifier.fillMaxWidth()) {
            Text(if (test == null) "Testar" else "Testar de novo")
        }
    }
    Spacer(Modifier.height(12.dp))
    if (testing || test != null) SurfaceCard(Modifier.fillMaxWidth()) {
        when {
            testing || test == null -> Row(verticalAlignment = Alignment.CenterVertically) {
                CircularProgressIndicator(Modifier.size(28.dp), strokeWidth = 3.dp)
                Spacer(Modifier.width(16.dp))
                Text("Procurando nos últimos ${if (days == 1) "1 dia" else "$days dias"}…", style = MaterialTheme.typography.titleMedium)
            }
            test.ok -> {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Outlined.CheckCircle, null, tint = e.success, modifier = Modifier.size(32.dp))
                    Spacer(Modifier.width(12.dp))
                    Text("Conectado!", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                }
                Spacer(Modifier.height(10.dp))
                if (test.receipts > 0) {
                    val f = DateTimeFormatter.ofPattern("EEE dd/MM 'às' HH:mm", Locale("pt", "BR"))
                    Text("${test.receipts} comprovante(s) encontrado(s) em ${test.emails} e-mail(s).", style = MaterialTheme.typography.bodyLarge)
                    test.latest?.let { Text("O mais recente: ${it.format(f)}.", style = MaterialTheme.typography.bodyLarge) }
                } else {
                    Text(
                        "A conexão funcionou, mas nenhum comprovante da Carol apareceu nesse período. " +
                            "Tente mais dias, ou, se ainda não bateu o ponto com este e-mail, pode seguir.",
                        style = MaterialTheme.typography.bodyLarge,
                    )
                }
            }
            else -> {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Outlined.ErrorOutline, null, tint = e.danger, modifier = Modifier.size(32.dp))
                    Spacer(Modifier.width(12.dp))
                    Text("Não conectou", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                }
                Spacer(Modifier.height(10.dp))
                Text(test.error ?: "Erro desconhecido.", style = MaterialTheme.typography.bodyLarge)
                Spacer(Modifier.height(6.dp))
                Text(
                    "Volte e confira o e-mail e a senha de app. Você também pode continuar e corrigir depois em Ajustes.",
                    style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

@Composable
private fun WorkdayStep(s: Settings, up: ((Settings) -> Settings) -> Unit) {
    StepTitle("Sua jornada", "Usada para os lembretes, a saída prevista e o saldo de horas.")
    var edit by remember { mutableStateOf<Triple<String, LocalTime, (LocalTime) -> Unit>?>(null) }
    var lunchEdit by remember { mutableStateOf(false) }
    if (lunchEdit) app.pontocerto.ui.components.LunchDurationDialog(s.lunchMinutes, { m -> up { it.copy(lunchMinutes = m) } }) { lunchEdit = false }
    edit?.let { (t, v, set) -> TimePickerDialog(t, v, set) { edit = null } }
    SurfaceCard(Modifier.fillMaxWidth()) {
        Text("Dias de trabalho", style = MaterialTheme.typography.titleMedium)
        Spacer(Modifier.height(10.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            listOf("S", "T", "Q", "Q", "S", "S", "D").forEachIndexed { i, n ->
                val d = DayOfWeek.entries[i]
                val on = d in s.workDays
                Box(
                    Modifier.size(40.dp).clip(CircleShape)
                        .background(if (on) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceVariant)
                        .clickable { up { it.copy(workDays = if (on) it.workDays - d else it.workDays + d) } },
                    contentAlignment = Alignment.Center,
                ) { Text(n, color = if (on) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant, fontWeight = FontWeight.Bold) }
            }
        }
        Spacer(Modifier.height(16.dp))
        TimeLine("Entrada", s.entryTime) { edit = Triple("Entrada", s.entryTime) { t -> up { it.copy(entryTime = t) } } }
        TimeLine("Saída para o almoço", s.lunchStart) { edit = Triple("Saída para o almoço", s.lunchStart) { t -> up { it.copy(lunchStart = t) } } }
        Text("Tempo de almoço", style = MaterialTheme.typography.bodyLarge, modifier = Modifier.padding(top = 4.dp))
        Row(Modifier.fillMaxWidth().padding(top = 6.dp, bottom = 4.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            val presets = listOf(60, 75, 90, 120)
            val custom = s.lunchMinutes !in presets
            presets.forEach { m ->
                Chip(app.pontocerto.ui.components.durationLabel(m), s.lunchMinutes == m) { up { it.copy(lunchMinutes = m) } }
            }
            Chip(if (custom) app.pontocerto.ui.components.durationLabel(s.lunchMinutes) else "Outro", custom) { lunchEdit = true }
        }
        TimeLine("Saída", s.exitTime) { edit = Triple("Saída", s.exitTime) { t -> up { it.copy(exitTime = t) } } }
        Spacer(Modifier.height(12.dp))
        Row(Modifier.fillMaxWidth().padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text("Carga semanal", style = MaterialTheme.typography.bodyLarge)
                Text("A do seu contrato (ex.: 44h)", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            FilledTonalButton(onClick = { up { it.copy(weeklyHours = (it.weeklyHours - 0.5).coerceAtLeast(1.0)) } }) { Text("−") }
            Text("${fmt(s.weeklyHours)}h", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, modifier = Modifier.padding(horizontal = 10.dp))
            FilledTonalButton(onClick = { up { it.copy(weeklyHours = (it.weeklyHours + 0.5).coerceAtMost(80.0)) } }) { Text("+") }
        }
        // Sugestão pelos horários: alguns contratos fecham exatamente, outros (44h com 5 dias) não.
        val weekly = s.scheduledMinutes * s.workDays.size / 60.0
        Text(
            "Pelos horários: ${formatMinutes(s.scheduledMinutes.toLong())} por dia · ${fmt(weekly)}h por semana",
            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        if (s.workDays.isNotEmpty() && kotlin.math.abs(s.weeklyHours - weekly) > 0.01) {
            TextButton(onClick = { up { it.copy(weeklyHours = weekly) } }) { Text("Usar ${fmt(weekly)}h") }
        }
    }
}

@Composable
private fun Chip(text: String, selected: Boolean, modifier: Modifier = Modifier, onClick: () -> Unit) {
    Surface(
        onClick = onClick, shape = RoundedCornerShape(10.dp), modifier = modifier,
        color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceVariant,
    ) {
        Text(
            text,
            color = if (selected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = androidx.compose.ui.text.style.TextAlign.Center, maxLines = 1,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
        )
    }
}

private fun fmt(h: Double) = if (h % 1.0 == 0.0) h.toInt().toString() else "%.1f".format(h).replace('.', ',')

@Composable
private fun TimeLine(label: String, t: LocalTime, onClick: () -> Unit) {
    Row(Modifier.fillMaxWidth().padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(label, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
        Surface(onClick = onClick, shape = RoundedCornerShape(12.dp), color = MaterialTheme.colorScheme.secondaryContainer) {
            Text(t.hhmm(), style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold, modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp))
        }
    }
}

@Composable
private fun PermissionsStep(status: SystemStatus, requestNotifications: () -> Unit) {
    val ctx = LocalContext.current
    StepTitle("Permissões", "Sem elas o Android pode esconder ou atrasar os lembretes. Toque em cada botão e volte para o app.")
    SurfaceCard(Modifier.fillMaxWidth()) {
        Perm("Notificações", "Para os lembretes e alertas aparecerem.", status.notifications) { requestNotifications() }
        if (status.notifications && !status.reminderChannel)
            Perm("Lembretes de ponto", "Esta categoria de notificação está desligada.", false) { SystemFix.reminderChannel(ctx) }
        Perm("Alarmes exatos", "Para o lembrete tocar no minuto certo.", status.exactAlarms) { SystemFix.exactAlarms(ctx) }
        Perm("Bateria sem restrição", "Toque em Permitir → Bateria → Sem restrições. Evita atraso na busca e no widget.", status.battery) { SystemFix.battery(ctx) }
    }
}

@Composable
private fun Perm(title: String, text: String, ok: Boolean, onFix: () -> Unit) {
    val e = LocalExtra.current
    Row(Modifier.fillMaxWidth().padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(12.dp).clip(CircleShape).background(if (ok) e.success else e.warning))
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleMedium)
            Text(text, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Spacer(Modifier.width(8.dp))
        if (ok) Icon(Icons.Outlined.CheckCircle, "Permitido", tint = e.success)
        else FilledTonalButton(onClick = onFix) { Text("Permitir") }
    }
}

@Composable
private fun DoneStep(s: Settings, test: ConnectionTest?, status: SystemStatus) {
    val e = LocalExtra.current
    Spacer(Modifier.height(12.dp))
    Icon(Icons.Outlined.CheckCircle, null, tint = e.success, modifier = Modifier.size(64.dp))
    Spacer(Modifier.height(12.dp))
    StepTitle("Tudo pronto!", "Ao concluir, o app busca as batidas de hoje e começa a lembrar você.")
    SurfaceCard(Modifier.fillMaxWidth()) {
        Summary("E-mail", if (test?.ok == true) "${s.email} · conectado" else "${s.email} · não testado com sucesso", test?.ok == true)
        val days = listOf("Seg", "Ter", "Qua", "Qui", "Sex", "Sáb", "Dom")
        Summary(
            "Jornada",
            DayOfWeek.entries.filter { it in s.workDays }.joinToString(", ") { days[it.ordinal] } +
                " · ${s.entryTime.hhmm()} às ${s.exitTime.hhmm()}",
            s.workDays.isNotEmpty(),
        )
        Summary("Permissões", if (status.allGranted) "todas permitidas" else "faltam permissões (veja em Ajustes → Saúde do app)", status.allGranted)
    }
    Spacer(Modifier.height(16.dp))
    Text(
        "Dica: segure o dedo na tela inicial do celular → Widgets → Ponto Certo para ver o saldo do dia sem abrir o app.",
        style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
}

@Composable
private fun Summary(title: String, text: String, ok: Boolean) {
    val e = LocalExtra.current
    Row(Modifier.fillMaxWidth().padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
        Icon(if (ok) Icons.Outlined.CheckCircle else Icons.Outlined.ErrorOutline, null, tint = if (ok) e.success else e.warning)
        Spacer(Modifier.width(12.dp))
        Column {
            Text(title, style = MaterialTheme.typography.titleSmall)
            Text(text, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}
