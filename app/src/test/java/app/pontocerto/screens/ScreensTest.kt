package app.pontocerto.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import app.cash.paparazzi.DeviceConfig
import app.cash.paparazzi.Paparazzi
import app.pontocerto.data.LayoutStyle
import app.pontocerto.data.Punch
import app.pontocerto.data.PunchSource
import app.pontocerto.data.Settings
import app.pontocerto.data.ThemeMode
import app.pontocerto.domain.WorkDayCalculator
import app.pontocerto.domain.toEpochMillis
import app.pontocerto.ui.HistoryState
import app.pontocerto.ui.TodayState
import app.pontocerto.ui.history.HistoryScreen
import app.pontocerto.ui.home.HomeActions
import app.pontocerto.ui.home.HomeScreen
import app.pontocerto.ui.settings.SettingsActions
import app.pontocerto.ui.settings.SettingsScreen
import app.pontocerto.ui.theme.PontoTheme
import org.junit.Rule
import org.junit.Test
import java.time.LocalDate
import java.time.LocalDateTime

/** Capturas de tela geradas com `./gradlew recordPaparazziDebug`. */
class ScreensTest {
    @get:Rule
    val paparazzi = Paparazzi(deviceConfig = DeviceConfig.PIXEL_6, maxPercentDifference = 0.1)

    private val date = LocalDate.of(2026, 12, 18)
    private val now = date.atTime(15, 42)
    private fun p(h: Int, m: Int) = Punch(id = (h * 60 + m).toLong(), timestamp = date.atTime(h, m).toEpochMillis(), source = PunchSource.EMAIL)
    private val settings = Settings(email = "voce@empresa.com", lastSyncAt = date.atTime(15, 30).toEpochMillis())
    private val punches = listOf(p(7, 58), p(12, 3), p(13, 1))

    private fun today(s: Settings): TodayState {
        val exp = WorkDayCalculator.expectedTimes(s, date) +
            (app.pontocerto.domain.Slot.SAIDA to (WorkDayCalculator.compute(s, date, punches, now).predictedExit ?: date.atTime(18, 0)))
        return TodayState(
        day = WorkDayCalculator.compute(s, date, punches, now, exp),
        expected = exp,
        restMinutes = 13 * 60,
    )
    }

    private val noop = HomeActions({}, {}, {}, {})

    @Composable
    private fun Themed(s: Settings, content: @Composable () -> Unit) = PontoTheme(s.themeId, s.themeMode) {
        val bd = app.pontocerto.ui.theme.LocalExtra.current.backdrop
        Box(
            Modifier.fillMaxSize().background(
                if (bd != null) androidx.compose.ui.graphics.Brush.verticalGradient(bd)
                else androidx.compose.ui.graphics.SolidColor(MaterialTheme.colorScheme.background)
            )
        ) { content() }
    }

    private fun home(s: Settings) = paparazzi.snapshot {
        Themed(s) { HomeScreen(s, today(s), now, false, false, emptyList(), noop) }
    }

    @Test fun home_autonorte_light() = home(settings.copy(themeId = "autonorte", themeMode = ThemeMode.LIGHT))
    @Test fun home_autonorte_dark() = home(settings.copy(themeId = "autonorte", themeMode = ThemeMode.DARK))
    @Test fun home_halo_light() = home(settings.copy(themeId = "halo", themeMode = ThemeMode.LIGHT))
    @Test fun home_bemestar_light() = home(settings.copy(themeId = "bemestar", themeMode = ThemeMode.LIGHT))
    @Test fun home_halden_light() = home(settings.copy(themeId = "halden", themeMode = ThemeMode.LIGHT))
    @Test fun home_halo_dark() = home(settings.copy(themeId = "halo", themeMode = ThemeMode.DARK))
    @Test fun home_halden_dark() = home(settings.copy(themeId = "halden", themeMode = ThemeMode.DARK))
    @Test fun home_bemestar_timeline() = home(settings.copy(themeId = "bemestar", themeMode = ThemeMode.LIGHT, layoutStyle = LayoutStyle.TIMELINE))
    @Test fun home_neon_hero() = home(settings.copy(themeId = "neon", themeMode = ThemeMode.DARK))
    @Test fun home_aurora_timeline() = home(settings.copy(themeId = "aurora", themeMode = ThemeMode.DARK, layoutStyle = LayoutStyle.TIMELINE))
    @Test fun home_solar_light_compact() = home(settings.copy(themeId = "solar", themeMode = ThemeMode.LIGHT, layoutStyle = LayoutStyle.COMPACT))
    @Test fun home_oceano_light_hero() = home(settings.copy(themeId = "oceano", themeMode = ThemeMode.LIGHT))

    @Test fun history_floresta() = history(settings.copy(themeId = "floresta", themeMode = ThemeMode.DARK))
    @Test fun history_halo() = history(settings.copy(themeId = "halo", themeMode = ThemeMode.LIGHT))
    @Test fun history_bemestar() = history(settings.copy(themeId = "bemestar", themeMode = ThemeMode.LIGHT))

    private fun history(s: Settings) {
        val days = (0 until 10).map { i ->
            val d = date.minusDays(i.toLong())
            val off = (i * 7) % 25 - 8
            val ps = if (d.dayOfWeek.value >= 6) emptyList() else listOf(
                d.atTime(8, 0).plusMinutes(off.toLong()), d.atTime(12, 0), d.atTime(13, 0), d.atTime(17, 48).plusMinutes((i * 11 % 40).toLong()),
            ).mapIndexed { k, t -> Punch(id = i * 10L + k, timestamp = t.toEpochMillis(), source = PunchSource.EMAIL) }
            WorkDayCalculator.compute(s, d, ps, LocalDateTime.of(date, java.time.LocalTime.of(23, 0)))
        }.filter { it.isWorkDay || it.punches.isNotEmpty() }
        val st = HistoryState(days, days.sumOf { it.balanceMinutes }, days.sumOf { it.workedMinutes }, days.sumOf { it.targetMinutes })
        paparazzi.snapshot { Themed(s) { HistoryScreen(st, 30, false, {}, {}, {}, {}) } }
    }

    @Test fun settings_folgas() = settingsShot(
        settings.copy(themeId = "autonorte", themeMode = ThemeMode.LIGHT, daysOff = setOf(date.plusDays(7), date.plusDays(8), date.plusDays(14)))
    )
    @Test fun settings_ferias() = settingsShot(
        settings.copy(
            themeId = "autonorte", themeMode = ThemeMode.LIGHT,
            vacations = listOf(app.pontocerto.data.Vacation(date.minusDays(3), date.plusDays(11)), app.pontocerto.data.Vacation(date.plusDays(200), date.plusDays(209))),
        )
    )
    @Test fun home_ferias() = home(
        settings.copy(themeId = "autonorte", themeMode = ThemeMode.LIGHT, vacations = listOf(app.pontocerto.data.Vacation(date.minusDays(3), date.plusDays(11))))
    )
    @OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)
    @Test fun calendario_periodo() {
        val s = settings.copy(themeId = "autonorte", themeMode = ThemeMode.LIGHT)
        val ms = { d: LocalDate -> d.atStartOfDay(java.time.ZoneOffset.UTC).toInstant().toEpochMilli() }
        paparazzi.snapshot {
            Themed(s) {
                androidx.compose.material3.Surface {
                    val st = androidx.compose.material3.rememberDateRangePickerState(
                        initialSelectedStartDateMillis = ms(LocalDate.of(2027, 1, 4)),
                        initialSelectedEndDateMillis = ms(LocalDate.of(2027, 1, 22)),
                    )
                    app.pontocerto.ui.settings.RangePickerBody(st, "Período de férias")
                }
            }
        }
    }
    private fun onboarding(step: Int, s: Settings = settings.copy(themeId = "autonorte", themeMode = ThemeMode.LIGHT, email = "fulano@gmail.com")) =
        paparazzi.snapshot {
            Themed(s) {
                app.pontocerto.ui.onboarding.OnboardingScreen(
                    s,
                    app.pontocerto.ui.onboarding.OnboardingActions({}, { "abcdabcdabcdabcd" }, {}, { _ -> app.pontocerto.data.ConnectionTest(true, null) }, {}, {}),
                    startStep = step,
                    status = app.pontocerto.health.SystemStatus(notifications = true, reminderChannel = true, exactAlarms = false, battery = false),
                )
            }
        }
    @Test fun assistente_0_boasvindas() = onboarding(0)
    @Test fun assistente_1_email() = onboarding(1)
    @Test fun assistente_2_teste() = onboarding(2)
    @Test fun assistente_3_jornada() = onboarding(3, settings.copy(themeId = "autonorte", themeMode = ThemeMode.LIGHT, email = "fulano@gmail.com", lunchMinutes = 96))
    @Test fun assistente_4_permissoes() = onboarding(4)
    @Test fun assistente_5_pronto() = onboarding(5)

    private val healthInputs = app.pontocerto.health.HealthInputs(
        now = now, notificationsAllowed = true, reminderChannelOn = true, exactAlarmsAllowed = false,
        batteryUnrestricted = false, provider = app.pontocerto.data.MailProvider.IMAP, email = "fulano@gmail.com", passwordSet = true,
        lastSyncAt = now.minusMinutes(12).atZone(java.time.ZoneId.systemDefault()).toInstant().toEpochMilli(), lastSyncError = null,
        lastReceipt = now.minusHours(3), autoSearchEnabled = true, alarmsEnabled = true, hasWorkDays = true,
        nextReminder = now.plusMinutes(120), currentVersion = "1.3.0", updateVersion = null,
    )
    private fun health(i: app.pontocerto.health.HealthInputs, themeId: String = "autonorte", mode: ThemeMode = ThemeMode.LIGHT) {
        val s = settings.copy(themeId = themeId, themeMode = mode)
        paparazzi.snapshot {
            Themed(s) { app.pontocerto.ui.health.HealthScreen(app.pontocerto.health.HealthCheck.evaluate(i), {}, {}, {}, {}) }
        }
    }
    @Test fun saude_problemas() = health(healthInputs)
    @Test fun saude_ok_escuro() = health(healthInputs.copy(exactAlarmsAllowed = true, batteryUnrestricted = true), "grafite", ThemeMode.DARK)
    @Test fun settings_saude() = settingsShotWith(
        settings.copy(themeId = "autonorte", themeMode = ThemeMode.LIGHT),
        app.pontocerto.health.HealthCheck.evaluate(healthInputs),
    )

    @Test fun home_folga() = home(settings.copy(themeId = "autonorte", themeMode = ThemeMode.LIGHT, daysOff = setOf(date)))

    @Test fun settings_grafite() = settingsShot(settings.copy(themeId = "grafite", themeMode = ThemeMode.DARK))
    @Test fun settings_halden() = settingsShot(settings.copy(themeId = "halden", themeMode = ThemeMode.LIGHT))

    private fun settingsShotWith(s: Settings, health: List<app.pontocerto.health.HealthItem>) {
        paparazzi.snapshot {
            Themed(s) { SettingsScreen(s, false, SettingsActions({}, { "" }, {}, {}, {}, {}, { listOf("INBOX") }, { emptyList() }, health = health)) }
        }
    }

    private fun settingsShot(s: Settings) {
        paparazzi.snapshot {
            Themed(s) { SettingsScreen(s, false, SettingsActions({}, { "" }, {}, {}, {}, {}, { listOf("INBOX") }, { emptyList() })) }
        }
    }

    @Test fun home_tablet() {
        paparazzi.unsafeUpdateConfig(DeviceConfig.PIXEL_C)
        val s = settings.copy(themeId = "neon", themeMode = ThemeMode.DARK)
        paparazzi.snapshot { Themed(s) { HomeScreen(s, today(s), now, false, true, emptyList(), noop) } }
    }
}
