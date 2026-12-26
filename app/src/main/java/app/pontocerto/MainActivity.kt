package app.pontocerto

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.BarChart
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.outlined.BarChart
import androidx.compose.material.icons.outlined.Schedule
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.setValue
import app.pontocerto.health.HealthCheck
import app.pontocerto.health.HealthFix
import app.pontocerto.health.HealthInputs
import app.pontocerto.health.HealthItem
import app.pontocerto.health.HealthLevel
import app.pontocerto.health.SystemFix
import app.pontocerto.health.rememberSystemStatus
import app.pontocerto.ui.health.HealthScreen
import app.pontocerto.ui.onboarding.OnboardingActions
import app.pontocerto.ui.onboarding.OnboardingScreen
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import app.pontocerto.data.Settings
import app.pontocerto.domain.formatMinutes
import app.pontocerto.domain.hhmm
import app.pontocerto.domain.toLocalDateTime
import app.pontocerto.ui.MainViewModel
import app.pontocerto.ui.TodayState
import app.pontocerto.ui.UiEvent
import app.pontocerto.ui.history.HistoryScreen
import app.pontocerto.ui.home.HomeActions
import app.pontocerto.ui.home.HomeScreen
import app.pontocerto.ui.home.Warning
import app.pontocerto.ui.settings.SettingsActions
import app.pontocerto.ui.settings.SettingsScreen
import app.pontocerto.ui.theme.PontoTheme
import app.pontocerto.ui.theme.LocalExtra
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import kotlinx.coroutines.launch
import java.io.File

private enum class Dest(val route: String, val label: String, val icon: ImageVector, val selectedIcon: ImageVector) {
    HOME("home", "Hoje", Icons.Outlined.Schedule, Icons.Filled.Schedule),
    HISTORY("history", "Histórico", Icons.Outlined.BarChart, Icons.Filled.BarChart),
    SETTINGS("settings", "Ajustes", Icons.Outlined.Tune, Icons.Filled.Tune),
}

class MainActivity : ComponentActivity() {
    private val vm: MainViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        installSplashScreen().setKeepOnScreenCondition { vm.settings.value == null }
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        setContent {
            val settings by vm.settings.collectAsStateWithLifecycle()
            val s = settings ?: return@setContent
            PontoTheme(s.themeId, s.themeMode) { AppRoot(vm, s) }
        }
    }

    override fun onResume() {
        super.onResume()
        PontoApp.instance.appScope.launch { PontoApp.instance.scheduler.rescheduleAll() }
    }
}

@Composable
private fun AppRoot(vm: MainViewModel, s: Settings) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val nav = rememberNavController()
    val snackbar = remember { SnackbarHostState() }

    val notifLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {}
    val requestNotifications = {
        if (Build.VERSION.SDK_INT >= 33) notifLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
    }
    // Na primeira abertura quem pede a permissão é o assistente, na etapa de permissões.
    LaunchedEffect(s.onboardingDone) {
        if (s.onboardingDone && Build.VERSION.SDK_INT >= 33 &&
            ContextCompat.checkSelfPermission(ctx, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) requestNotifications()
    }

    LaunchedEffect(Unit) {
        vm.events.collect { e ->
            when (e) {
                is UiEvent.Message -> scope.launch {
                    val r = snackbar.showSnackbar(
                        e.text,
                        actionLabel = if (e.undo != null) "Desfazer" else null,
                        duration = if (e.undo != null) SnackbarDuration.Long else SnackbarDuration.Short,
                    )
                    if (r == SnackbarResult.ActionPerformed && e.undo != null) vm.restore(e.undo)
                }
            }
        }
    }

    // ---- Assistente de primeira configuração
    if (!s.onboardingDone) {
        OnboardingScreen(
            s,
            OnboardingActions(
                update = { vm.update(it) },
                imapPassword = vm::imapPassword,
                setImapPassword = vm::setImapPassword,
                testConnection = { vm.testConnection(it) },
                requestNotifications = requestNotifications,
                finish = { sync ->
                    vm.update { it.copy(onboardingDone = true) }
                    if (sync) vm.refresh(1)
                },
            ),
        )
        return
    }

    val today by vm.todayState.collectAsStateWithLifecycle()
    val now by vm.now.collectAsStateWithLifecycle()
    val syncing by vm.syncing.collectAsStateWithLifecycle()
    val history by vm.history.collectAsStateWithLifecycle()
    val period by vm.historyDays.collectAsState()
    val update by vm.update.collectAsStateWithLifecycle()
    // Download da atualização: null = parado; -1 = baixando sem tamanho conhecido; 0–100 = progresso.
    var downloading by remember { mutableStateOf<Int?>(null) }
    val startUpdate: (app.pontocerto.update.Release) -> Unit = { r ->
        val inst = app.pontocerto.update.ApkInstaller
        if (!inst.canInstall(ctx)) {
            vm.message("Permita instalar apps do Ponto Certo e toque em Atualizar de novo")
            inst.openInstallPermission(ctx)
        } else if (downloading == null) {
            val ready = inst.pending(ctx)
            if (ready != null) runCatching { inst.install(ctx, ready) }
            else scope.launch {
                downloading = 0
                runCatching { inst.download(ctx, r.apkUrl) { downloading = it } }
                    .onSuccess { f -> runCatching { inst.install(ctx, f) }.onFailure { vm.message("Não foi possível abrir o instalador") } }
                    .onFailure { vm.message("Falha ao baixar a atualização: ${it.message}") }
                downloading = null
            }
        }
    }

    // ---- Saúde do app
    val system = rememberSystemStatus()
    var healthTick by remember { mutableIntStateOf(0) }
    val healthData by produceState<Pair<java.time.LocalDateTime?, java.time.LocalDateTime?>>(
        null to null, s, today?.day?.punches?.size, healthTick,
    ) { value = runCatching { vm.lastReceipt() to vm.nextReminder() }.getOrDefault(null to null) }
    val health = HealthCheck.evaluate(
        HealthInputs(
            now = java.time.LocalDateTime.now(),
            notificationsAllowed = system.notifications,
            reminderChannelOn = system.reminderChannel,
            exactAlarmsAllowed = system.exactAlarms,
            batteryUnrestricted = system.battery,
            provider = s.provider,
            email = s.email,
            passwordSet = remember(s, healthTick) { vm.imapPassword().isNotBlank() },
            lastSyncAt = s.lastSyncAt,
            lastSyncError = s.lastSyncError,
            lastReceipt = healthData.first,
            autoSearchEnabled = s.autoSearchEnabled,
            alarmsEnabled = s.alarmsEnabled,
            hasWorkDays = s.workDays.isNotEmpty(),
            nextReminder = healthData.second,
            currentVersion = BuildConfig.VERSION_NAME,
            updateVersion = update?.version,
        )
    )

    val backStack by nav.currentBackStackEntryAsState()
    val current = backStack?.destination?.route ?: Dest.HOME.route
    val go: (Dest) -> Unit = { d ->
        nav.navigate(d.route) {
            popUpTo(nav.graph.findStartDestination().id) { saveState = true }
            launchSingleTop = true
            restoreState = true
        }
    }

    val backdrop = LocalExtra.current.backdrop
    BoxWithConstraints(
        Modifier.fillMaxSize().background(
            if (backdrop != null) Brush.linearGradient(backdrop, start = Offset.Zero, end = Offset(0f, Float.POSITIVE_INFINITY))
            else SolidColor(MaterialTheme.colorScheme.background)
        )
    ) {
        val wide = maxWidth >= 600.dp
        Scaffold(
            snackbarHost = { SnackbarHost(snackbar) },
            containerColor = Color.Transparent,
            contentColor = MaterialTheme.colorScheme.onBackground,
            bottomBar = {
                if (!wide) NavigationBar(containerColor = MaterialTheme.colorScheme.surfaceContainer) {
                    Dest.entries.forEach { d ->
                        val sel = current == d.route
                        NavigationBarItem(
                            selected = sel, onClick = { go(d) },
                            icon = { Icon(if (sel) d.selectedIcon else d.icon, null) },
                            label = { Text(d.label) },
                        )
                    }
                }
            },
        ) { padding ->
            Row(Modifier.fillMaxSize().padding(padding)) {
                if (wide) NavigationRail(containerColor = MaterialTheme.colorScheme.surfaceContainer) {
                    Dest.entries.forEach { d ->
                        val sel = current == d.route
                        NavigationRailItem(
                            selected = sel, onClick = { go(d) },
                            icon = { Icon(if (sel) d.selectedIcon else d.icon, null) },
                            label = { Text(d.label) },
                        )
                    }
                }
                Box(Modifier.weight(1f).fillMaxSize(), contentAlignment = Alignment.TopCenter) {
                    NavHost(
                        nav, startDestination = Dest.HOME.route,
                        modifier = Modifier.widthIn(max = 1100.dp),
                        enterTransition = { fadeIn() }, exitTransition = { fadeOut() },
                    ) {
                        composable(Dest.HOME.route) {
                            HomeScreen(
                                settings = s, state = today, now = now, syncing = syncing, wide = wide,
                                warnings = updateWarning(update, downloading, startUpdate) + warnings(s, today, onSettings = { go(Dest.SETTINGS) }) +
                                    healthWarning(health) { nav.navigate(HEALTH_ROUTE) },
                                actions = HomeActions(
                                    refresh = { vm.refresh() },
                                    addManual = vm::addManual,
                                    delete = vm::delete,
                                    openSettings = { go(Dest.SETTINGS) },
                                    toggleDayOff = { vm.toggleDayOff(java.time.LocalDate.now()) },
                                    endVacation = { vm.endVacation(java.time.LocalDate.now()) },
                                ),
                            )
                        }
                        composable(Dest.HISTORY.route) {
                            HistoryScreen(
                                state = history, period = period, wide = wide,
                                onPeriod = { vm.historyDays.value = it },
                                onDelete = vm::delete,
                                onAddManual = vm::addManual,
                                onExport = { scope.launch { exportCsv(ctx, vm) } },
                                onToggleDayOff = { vm.toggleDayOff(it) },
                            )
                        }
                        composable(Dest.SETTINGS.route) {
                            SettingsScreen(
                                s, wide,
                                SettingsActions(
                                    update = { vm.update(it) },
                                    imapPassword = vm::imapPassword,
                                    setImapPassword = vm::setImapPassword,
                                    syncNow = { vm.refresh(it) },
                                    requestNotifications = requestNotifications,
                                    listFolders = { vm.listFolders() },
                                    diagnose = { vm.diagnose() },
                                    deletedPunches = { vm.deletedPunches() },
                                    restorePunch = { vm.restore(it) },
                                    health = health,
                                    openHealth = { nav.navigate(HEALTH_ROUTE) },
                                    openWizard = { vm.update { it.copy(onboardingDone = false) } },
                                ),
                            )
                        }
                        composable(HEALTH_ROUTE) {
                            HealthScreen(
                                items = health,
                                onFix = { fix ->
                                    when (fix) {
                                        HealthFix.NOTIFICATIONS -> if (Build.VERSION.SDK_INT >= 33 && !system.notifications) {
                                            requestNotifications(); SystemFix.notificationSettings(ctx)
                                        } else SystemFix.notificationSettings(ctx)
                                        HealthFix.REMINDER_CHANNEL -> SystemFix.reminderChannel(ctx)
                                        HealthFix.EXACT_ALARMS -> SystemFix.exactAlarms(ctx)
                                        HealthFix.BATTERY -> SystemFix.battery(ctx)
                                        HealthFix.MAIL_SETTINGS -> go(Dest.SETTINGS)
                                        HealthFix.SYNC_NOW -> { vm.refresh(); healthTick++ }
                                        HealthFix.AUTO_SEARCH -> vm.update { it.copy(autoSearchEnabled = true) }
                                        HealthFix.ALARMS -> vm.update { it.copy(alarmsEnabled = true) }
                                        HealthFix.UPDATE -> update?.let { r -> startUpdate(r) }
                                        HealthFix.NONE -> Unit
                                    }
                                },
                                onBack = { nav.popBackStack() },
                                onRecheck = { healthTick++ },
                                onWizard = { vm.update { it.copy(onboardingDone = false) } },
                            )
                        }
                    }
                }
            }
        }
    }
}

private const val HEALTH_ROUTE = "health"

/** Aviso na tela Hoje quando algo impede o app de funcionar (o e-mail já tem aviso próprio). */
private fun healthWarning(items: List<HealthItem>, open: () -> Unit): List<Warning> {
    val errors = items.filter { it.level == HealthLevel.ERROR && it.id != "mail" }
    if (errors.isEmpty()) return emptyList()
    return listOf(
        Warning(
            if (errors.size == 1) errors[0].title else "${errors.size} problemas no app",
            if (errors.size == 1) errors[0].detail else errors.joinToString(" · ") { it.title },
            "Corrigir", open, severe = true,
        )
    )
}

private fun updateWarning(
    r: app.pontocerto.update.Release?,
    downloading: Int?,
    start: (app.pontocerto.update.Release) -> Unit,
): List<Warning> =
    if (r == null) emptyList() else listOf(
        Warning(
            "Nova versão ${r.version} disponível",
            when (downloading) {
                null -> "Você está na ${BuildConfig.VERSION_NAME}. Toque em Atualizar e confirme a instalação. Suas batidas são mantidas, e o arquivo baixado é apagado sozinho."
                -1 -> "Baixando a atualização…"
                else -> "Baixando a atualização… $downloading%"
            },
            if (downloading == null) "Atualizar" else null,
            if (downloading == null) ({ start(r) }) else null,
        )
    )

private fun warnings(s: Settings, t: TodayState?, onSettings: () -> Unit): List<Warning> {
    val out = mutableListOf<Warning>()
    if (!s.isMailConfigured) {
        out += Warning("Conecte seu e-mail", "Informe a conta que recebe os comprovantes do ponto.", "Configurar", onSettings, severe = true)
    }
    if (t != null && s.restAlertEnabled) {
        t.restMinutes?.let { r ->
            if (r < 11 * 60) out += Warning(
                "Interjornada curta",
                "Apenas ${formatMinutes(r)} de descanso desde a última batida de ontem (mínimo legal: 11h).",
            )
        }
        t.day.lunchMinutesTaken?.let { l ->
            if (l < 60 && t.day.targetMinutes > 6 * 60) out += Warning(
                "Intervalo menor que 1h",
                "Seu almoço hoje teve $l min. Para jornadas acima de 6h o mínimo é 1h.",
            )
        }
    }
    return out
}

private suspend fun exportCsv(ctx: android.content.Context, vm: MainViewModel) {
    val punches = vm.allPunches()
    val dir = File(ctx.cacheDir, "exports").apply { mkdirs() }
    val file = File(dir, "batidas.csv")
    file.writeText(buildString {
        appendLine("data;hora;origem;nsr;observacao")
        punches.forEach { p ->
            val dt = p.timestamp.toLocalDateTime()
            appendLine("${dt.toLocalDate()};${dt.hhmm()};${p.source};${p.nsr ?: ""};${p.note ?: ""}")
        }
    })
    val uri = FileProvider.getUriForFile(ctx, "${ctx.packageName}.files", file)
    val share = Intent(Intent.ACTION_SEND).setType("text/csv").putExtra(Intent.EXTRA_STREAM, uri)
        .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    ctx.startActivity(Intent.createChooser(share, "Exportar batidas").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
}
