package app.pontocerto.domain

import app.pontocerto.data.Punch
import app.pontocerto.data.Settings
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZoneId
import kotlin.math.abs

enum class Slot(val label: String, val short: String) {
    ENTRADA("Entrada", "Entrada"),
    SAIDA_ALMOCO("Saída almoço", "Almoço"),
    VOLTA_ALMOCO("Volta almoço", "Volta"),
    SAIDA("Saída", "Saída"),
}

enum class SlotStatus {
    /** Ainda não chegou a hora. */
    UPCOMING,
    /** Dentro da janela da batida, aguardando. */
    DUE,
    /** Passou da tolerância sem batida. */
    MISSED,
    /** Batida dentro da tolerância. */
    ON_TIME,
    /** Batida antes da tolerância. */
    EARLY,
    /** Batida depois da tolerância. */
    LATE,
}

data class SlotState(
    val slot: Slot,
    val expected: LocalDateTime,
    val punch: Punch?,
    val status: SlotStatus,
) {
    /** Diferença (min) entre batida real e esperada; positivo = atrasado. */
    val deltaMinutes: Long? get() = punch?.let {
        Duration.between(expected, it.timestamp.toLocalDateTime()).toMinutes()
    }
}

data class WorkDay(
    val date: LocalDate,
    val punches: List<Punch>,
    val slots: List<SlotState>,
    val extraPunches: List<Punch>,
    val workedMinutes: Long,
    val targetMinutes: Long,
    val isWorkDay: Boolean,
    val isOpen: Boolean,
    val predictedExit: LocalDateTime?,
    val lunchMinutesTaken: Long?,
    /** Marcado pelo usuário como folga/feriado/férias. */
    val isDayOff: Boolean = false,
    /** Férias que incluem este dia (também conta como [isDayOff]). */
    val vacation: app.pontocerto.data.Vacation? = null,
) {
    val balanceMinutes: Long get() = workedMinutes - targetMinutes
    val progress: Float get() = if (targetMinutes <= 0) 0f else (workedMinutes.toFloat() / targetMinutes).coerceIn(0f, 1.5f)
    val nextSlot: SlotState? get() = slots.firstOrNull { it.punch == null }
}

val zone: ZoneId get() = ZoneId.systemDefault()

fun Long.toLocalDateTime(): LocalDateTime = LocalDateTime.ofInstant(Instant.ofEpochMilli(this), zone)
fun LocalDateTime.toEpochMillis(): Long = atZone(zone).toInstant().toEpochMilli()
fun LocalDate.startMillis(): Long = atStartOfDay(zone).toInstant().toEpochMilli()
fun LocalDate.endMillis(): Long = plusDays(1).startMillis()

object WorkDayCalculator {

    fun expectedTimes(settings: Settings, date: LocalDate): Map<Slot, LocalDateTime> = mapOf(
        Slot.ENTRADA to date.atTime(settings.entryTime),
        Slot.SAIDA_ALMOCO to date.atTime(settings.lunchStart),
        Slot.VOLTA_ALMOCO to date.atTime(settings.lunchEnd),
        Slot.SAIDA to date.atTime(settings.exitTime),
    )

    fun compute(
        settings: Settings,
        date: LocalDate,
        punches: List<Punch>,
        now: LocalDateTime = LocalDateTime.now(),
        /** Horários esperados ajustados (ex.: volta do almoço e saída recalculadas). */
        expectedOverride: Map<Slot, LocalDateTime>? = null,
    ): WorkDay {
        val sorted = punches.filter { !it.deleted }.sortedBy { it.timestamp }
        val isWorkDay = settings.isWorkDay(date)
        val expected = expectedTimes(settings, date) + expectedOverride.orEmpty()
        val tol = settings.toleranceMinutes.toLong()

        val slots = Slot.entries.mapIndexed { i, slot ->
            val exp = expected.getValue(slot)
            val p = sorted.getOrNull(i)
            val status = if (p != null) {
                val delta = Duration.between(exp, p.timestamp.toLocalDateTime()).toMinutes()
                when {
                    abs(delta) <= tol -> SlotStatus.ON_TIME
                    delta < 0 -> SlotStatus.EARLY
                    else -> SlotStatus.LATE
                }
            } else {
                when {
                    !isWorkDay -> SlotStatus.UPCOMING // folga: nada fica "atrasado"
                    now.isBefore(exp.minusMinutes(settings.alarmMinutesBefore.toLong().coerceAtLeast(tol))) -> SlotStatus.UPCOMING
                    now.isAfter(exp.plusMinutes(tol)) -> SlotStatus.MISSED
                    else -> SlotStatus.DUE
                }
            }
            SlotState(slot, exp, p, status)
        }

        // Soma de intervalos trabalhados: (p0,p1) + (p2,p3) + ...
        var worked = 0L
        val isToday = date == now.toLocalDate()
        var open = false
        sorted.chunked(2).forEach { pair ->
            val start = pair[0].timestamp
            val end = pair.getOrNull(1)?.timestamp ?: if (isToday) {
                open = true
                now.toEpochMillis().coerceAtLeast(start)
            } else start
            worked += (end - start) / 60_000
        }

        val target = if (isWorkDay) settings.dailyTargetMinutes.toLong() else 0L
        val predicted = predictExit(settings, sorted, target)
        val lunch = if (sorted.size >= 3) (sorted[2].timestamp - sorted[1].timestamp) / 60_000 else null

        return WorkDay(
            date = date,
            punches = sorted,
            slots = slots,
            extraPunches = sorted.drop(4),
            workedMinutes = worked,
            targetMinutes = target,
            isWorkDay = isWorkDay,
            isOpen = open,
            predictedExit = predicted,
            lunchMinutesTaken = lunch,
            isDayOff = date in settings.daysOff || settings.vacationOn(date) != null,
            vacation = settings.vacationOn(date),
        )
    }

    /** Estima o horário de saída para cumprir a carga diária. */
    private fun predictExit(settings: Settings, p: List<Punch>, target: Long): LocalDateTime? {
        if (target <= 0) return null
        return when (p.size) {
            1 -> p[0].timestamp.toLocalDateTime().plusMinutes(target + settings.lunchMinutes)
            2 -> {
                val morning = (p[1].timestamp - p[0].timestamp) / 60_000
                p[1].timestamp.toLocalDateTime()
                    .plusMinutes(settings.lunchMinutes.toLong())
                    .plusMinutes((target - morning).coerceAtLeast(0))
            }
            3 -> {
                val morning = (p[1].timestamp - p[0].timestamp) / 60_000
                p[2].timestamp.toLocalDateTime().plusMinutes((target - morning).coerceAtLeast(0))
            }
            else -> null
        }
    }

    /** Horas entre a última batida de ontem e a primeira de hoje (interjornada, CLT art. 66 = 11h). */
    fun restBetween(previous: List<Punch>, today: List<Punch>): Long? {
        val last = previous.maxOfOrNull { it.timestamp } ?: return null
        val first = today.minOfOrNull { it.timestamp } ?: return null
        return (first - last) / 60_000
    }
}

/** Humor do widget conforme a próxima batida. */
enum class Mood { HAPPY, SERIOUS, ANGRY, FURIOUS }

data class MoodState(val mood: Mood, val lateMinutes: Long = 0)

fun WorkDay.mood(now: LocalDateTime): MoodState {
    val next = nextSlot ?: return MoodState(Mood.HAPPY)
    if (!isWorkDay || date != now.toLocalDate()) return MoodState(Mood.HAPPY)
    return when (next.status) {
        SlotStatus.DUE -> MoodState(Mood.SERIOUS)
        SlotStatus.MISSED -> {
            val late = Duration.between(next.expected, now).toMinutes()
            MoodState(if (late > 30) Mood.FURIOUS else Mood.ANGRY, late)
        }
        else -> MoodState(Mood.HAPPY)
    }
}

/** Minutos trabalhados com precisão de milissegundos (para o cronômetro do widget). */
fun WorkDay.workedMillis(now: LocalDateTime): Long {
    var ms = 0L
    punches.chunked(2).forEach { pair ->
        val end = pair.getOrNull(1)?.timestamp ?: if (date == now.toLocalDate()) now.toEpochMillis() else pair[0].timestamp
        ms += (end - pair[0].timestamp).coerceAtLeast(0)
    }
    return ms
}

fun formatMinutes(min: Long, signed: Boolean = false): String {
    val sign = when {
        min < 0 -> "-"
        signed && min > 0 -> "+"
        else -> ""
    }
    val a = abs(min)
    return "%s%dh%02d".format(sign, a / 60, a % 60)
}

fun LocalTime.hhmm(): String = "%02d:%02d".format(hour, minute)
fun LocalDateTime.hhmm(): String = toLocalTime().hhmm()
