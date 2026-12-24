package app.pontocerto.data

import java.time.DayOfWeek
import java.time.LocalTime

enum class MailProvider(val label: String) {
    GOOGLE("Conta Google (OAuth)"),
    IMAP("IMAP + senha de app"),
}

enum class ThemeMode(val label: String) { SYSTEM("Sistema"), LIGHT("Claro"), DARK("Escuro") }

enum class LayoutStyle(val label: String, val description: String) {
    HERO("Arrojado", "Cartões grandes, anel de progresso e gradientes"),
    TIMELINE("Linha do tempo", "Batidas em uma linha do tempo vertical"),
    COMPACT("Compacto", "Denso, ideal para telas pequenas"),
}

data class Settings(
    // Jornada
    val weeklyHours: Double = 44.0,
    val workDays: Set<DayOfWeek> = setOf(
        DayOfWeek.MONDAY, DayOfWeek.TUESDAY, DayOfWeek.WEDNESDAY,
        DayOfWeek.THURSDAY, DayOfWeek.FRIDAY,
    ),
    val entryTime: LocalTime = LocalTime.of(8, 0),
    val lunchStart: LocalTime = LocalTime.of(12, 0),
    val lunchMinutes: Int = 60,
    val exitTime: LocalTime = LocalTime.of(18, 0),
    val toleranceMinutes: Int = 10,

    // E-mail
    val provider: MailProvider = MailProvider.IMAP,
    val email: String = "",
    val imapHost: String = "imap.gmail.com",
    /** Pasta (IMAP) ou marcador (Gmail) onde procurar. Vazio = todos os e-mails. */
    val mailFolder: String = "",
    val senderFilter: String = "carol",
    val subjectFilter: String = "comprovante, clock-in",
    val daysBack: Int = 0,
    val useReceivedTimeFallback: Boolean = true,

    // Busca automática
    val autoSearchEnabled: Boolean = true,
    val autoSearchIntervalMin: Int = 10,
    val autoSearchWindowMin: Int = 90,

    // Lembretes
    val alarmsEnabled: Boolean = true,
    val alarmMinutesBefore: Int = 5,
    val lateAlertEnabled: Boolean = true,
    val notifyOnDetected: Boolean = true,
    val overtimeAlertEnabled: Boolean = true,
    val restAlertEnabled: Boolean = true,

    // Aparência
    val themeId: String = "autonorte",
    val themeMode: ThemeMode = ThemeMode.SYSTEM,
    val layoutStyle: LayoutStyle = LayoutStyle.HERO,

    /** Folgas, feriados e férias marcados pelo usuário: sem lembretes e sem horas negativas. */
    val daysOff: Set<java.time.LocalDate> = emptySet(),

    // Estado
    val lastSyncAt: Long = 0L,
    val lastSyncError: String? = null,
) {
    val lunchEnd: LocalTime get() = lunchStart.plusMinutes(lunchMinutes.toLong())

    /** Minutos esperados por dia, derivados da carga semanal. */
    val dailyTargetMinutes: Int
        get() = if (workDays.isEmpty()) 0 else (weeklyHours * 60 / workDays.size).toInt()

    /** Minutos que os horários configurados realmente somam. */
    val scheduledMinutes: Int
        get() {
            val total = java.time.Duration.between(entryTime, exitTime).toMinutes().toInt()
            return (total - lunchMinutes).coerceAtLeast(0)
        }

    val isMailConfigured: Boolean get() = email.isNotBlank()

    /** Dia de trabalho: está nos dias da semana configurados e não foi marcado como folga. */
    fun isWorkDay(date: java.time.LocalDate): Boolean = date.dayOfWeek in workDays && date !in daysOff
}
