package app.pontocerto.scheduling

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import app.pontocerto.PontoApp
import app.pontocerto.widget.PontoWidgets
import app.pontocerto.data.Punch
import app.pontocerto.data.Settings
import app.pontocerto.domain.Slot
import app.pontocerto.domain.WorkDayCalculator
import app.pontocerto.domain.toEpochMillis
import app.pontocerto.domain.toLocalDateTime
import java.time.LocalDate
import java.time.LocalDateTime

enum class EventType {
    REMINDER, SEARCH_START, LATE, OVERTIME,
    /** Só atualizam o widget quando a carinha muda (hora de bater, atraso, atraso > 30 min). */
    WIDGET_DUE, WIDGET_LATE, WIDGET_FURIOUS,
}

class ReminderScheduler(private val context: Context) {

    private val alarmManager = context.getSystemService(AlarmManager::class.java)

    fun canScheduleExact(): Boolean =
        Build.VERSION.SDK_INT < Build.VERSION_CODES.S || alarmManager.canScheduleExactAlarms()

    /**
     * Horário esperado "inteligente" de cada batida: a volta do almoço considera a hora real
     * da saída para o almoço e a saída considera a previsão para fechar a carga diária.
     */
    fun effectiveExpected(s: Settings, date: LocalDate, punches: List<Punch>): Map<Slot, LocalDateTime> {
        val base = WorkDayCalculator.expectedTimes(s, date).toMutableMap()
        val day = WorkDayCalculator.compute(s, date, punches)
        punches.getOrNull(1)?.let { base[Slot.VOLTA_ALMOCO] = it.timestamp.toLocalDateTime().plusMinutes(s.lunchMinutes.toLong()) }
        if (punches.isNotEmpty()) day.predictedExit?.let { base[Slot.SAIDA] = it }
        return base
    }

    /** Quando toca o próximo lembrete (hoje ou no próximo dia de trabalho), se houver. */
    fun nextReminder(s: Settings, today: LocalDate, punches: List<Punch>, now: LocalDateTime): LocalDateTime? {
        if (!s.alarmsEnabled) return null
        val before = s.alarmMinutesBefore.toLong()
        if (s.isWorkDay(today)) {
            val expected = effectiveExpected(s, today, punches)
            Slot.entries.drop(punches.size).map { expected.getValue(it).minusMinutes(before) }
                .firstOrNull { it.isAfter(now) }?.let { return it }
        }
        return (1L..400L).asSequence().map { today.plusDays(it) }.firstOrNull { s.isWorkDay(it) }
            ?.atTime(s.entryTime)?.minusMinutes(before)
    }

    /** Próxima batida pendente de hoje e seu horário esperado. */
    fun pendingSlot(s: Settings, date: LocalDate, punches: List<Punch>): Pair<Slot, LocalDateTime>? {
        if (!s.isWorkDay(date)) return null
        val slot = Slot.entries.getOrNull(punches.size) ?: return null
        return slot to effectiveExpected(s, date, punches).getValue(slot)
    }

    suspend fun rescheduleAll() {
        val app = PontoApp.instance
        val s = app.settingsStore.current()
        cancelAll()
        val now = LocalDateTime.now()
        val today = now.toLocalDate()
        val punches = app.repository.day(today)

        var scheduledSomething = false
        if (s.isWorkDay(today)) {
            val expected = effectiveExpected(s, today, punches)
            Slot.entries.drop(punches.size).forEach { slot ->
                scheduledSomething = scheduleSlot(s, slot, expected.getValue(slot), now) || scheduledSomething
            }
            // Alerta de hora extra: 2h além da previsão de saída (limite legal diário de extras).
            if (s.overtimeAlertEnabled && punches.size % 2 == 1) {
                val exit = WorkDayCalculator.compute(s, today, punches, now).predictedExit
                exit?.plusMinutes(120)?.takeIf { it.isAfter(now) }?.let { set(EventType.OVERTIME, Slot.SAIDA, it) }
            }
        }
        if (!scheduledSomething) {
            // Agenda a entrada do próximo dia útil.
            (1L..400L).asSequence().map { today.plusDays(it) }.firstOrNull { s.isWorkDay(it) }?.let { d ->
                scheduleSlot(s, Slot.ENTRADA, d.atTime(s.entryTime), now)
            }
        }

        // Se já passou do horário de alguma batida e ela não veio, garante a busca automática.
        if (s.autoSearchEnabled && s.isMailConfigured) {
            pendingSlot(s, today, punches)?.let { (_, exp) ->
                if (!now.isBefore(exp) && now.isBefore(exp.plusMinutes(s.autoSearchWindowMin.toLong()))) {
                    AutoSearchWorker.ensureRunning(context)
                }
            }
        }

        // Momentos em que a carinha do widget muda + redesenho imediato.
        if (s.isWorkDay(today)) {
            pendingSlot(s, today, punches)?.let { (slot, exp) ->
                val tol = s.toleranceMinutes.toLong()
                val dueAt = exp.minusMinutes(maxOf(s.alarmMinutesBefore.toLong(), tol))
                listOf(
                    EventType.WIDGET_DUE to dueAt,
                    EventType.WIDGET_LATE to exp.plusMinutes(tol + 1),
                    EventType.WIDGET_FURIOUS to exp.plusMinutes(31),
                ).forEach { (t, at) -> if (at.isAfter(now)) set(t, slot, at) }
            }
        }
        PontoWidgets.updateAll(context)
    }

    private fun scheduleSlot(s: Settings, slot: Slot, expected: LocalDateTime, now: LocalDateTime): Boolean {
        var any = false
        if (s.alarmsEnabled) {
            val at = expected.minusMinutes(s.alarmMinutesBefore.toLong())
            if (at.isAfter(now)) { set(EventType.REMINDER, slot, at); any = true }
        }
        if (s.autoSearchEnabled && expected.isAfter(now)) { set(EventType.SEARCH_START, slot, expected); any = true }
        if (s.lateAlertEnabled) {
            val at = expected.plusMinutes(s.toleranceMinutes.toLong() + 1)
            if (at.isAfter(now)) { set(EventType.LATE, slot, at); any = true }
        }
        return any
    }

    private fun requestCode(type: EventType, slot: Slot) = 100 + type.ordinal * 10 + slot.ordinal

    private fun pending(type: EventType, slot: Slot, flags: Int): PendingIntent? =
        PendingIntent.getBroadcast(
            context, requestCode(type, slot),
            Intent(context, AlarmReceiver::class.java)
                .setAction(AlarmReceiver.ACTION_EVENT)
                .putExtra(AlarmReceiver.EXTRA_TYPE, type.name)
                .putExtra(AlarmReceiver.EXTRA_SLOT, slot.name),
            flags or PendingIntent.FLAG_IMMUTABLE,
        )

    private fun set(type: EventType, slot: Slot, at: LocalDateTime) {
        val pi = pending(type, slot, PendingIntent.FLAG_UPDATE_CURRENT) ?: return
        val millis = at.toEpochMillis()
        if (canScheduleExact()) {
            alarmManager.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, millis, pi)
        } else {
            alarmManager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, millis, pi)
        }
    }

    private fun cancelAll() {
        EventType.entries.forEach { t ->
            Slot.entries.forEach { s ->
                pending(t, s, PendingIntent.FLAG_NO_CREATE)?.let { alarmManager.cancel(it); it.cancel() }
            }
        }
    }
}
