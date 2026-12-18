package app.pontocerto

import app.pontocerto.data.Punch
import app.pontocerto.data.PunchSource
import app.pontocerto.data.Settings
import app.pontocerto.domain.SlotStatus
import app.pontocerto.domain.WorkDayCalculator
import app.pontocerto.domain.toEpochMillis
import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.LocalDate
import java.time.LocalDateTime

class WorkDayCalculatorTest {
    private val date = LocalDate.of(2026, 12, 18) // sexta
    private val s = Settings(weeklyHours = 40.0) // 8h/dia, 08-12 / 13-18 (9h - 1h almoço)
    private fun p(h: Int, m: Int) = Punch(timestamp = date.atTime(h, m).toEpochMillis(), source = PunchSource.MANUAL)

    @Test fun diaCompleto() {
        val d = WorkDayCalculator.compute(s, date, listOf(p(8, 0), p(12, 0), p(13, 0), p(17, 5)), LocalDateTime.of(date, java.time.LocalTime.of(20, 0)))
        assertEquals(485, d.workedMinutes)
        assertEquals(480, d.targetMinutes)
        assertEquals(5, d.balanceMinutes)
        assertEquals(SlotStatus.ON_TIME, d.slots[0].status)
        assertEquals(SlotStatus.EARLY, d.slots[3].status)
    }

    @Test fun previsaoDeSaida() {
        val now = date.atTime(14, 0)
        val d = WorkDayCalculator.compute(s, date, listOf(p(8, 10), p(12, 0), p(13, 5)), now)
        // manhã 3h50 → faltam 4h10 após 13:05 = 17:15
        assertEquals(date.atTime(17, 15), d.predictedExit)
        assertEquals(230 + 55, d.workedMinutes)
        assertEquals(SlotStatus.MISSED, WorkDayCalculator.compute(s, date, emptyList(), date.atTime(8, 30)).slots[0].status)
    }
}
