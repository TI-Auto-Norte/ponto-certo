package app.pontocerto

import app.pontocerto.data.Punch
import app.pontocerto.data.PunchSource
import app.pontocerto.data.Settings
import app.pontocerto.domain.SlotStatus
import app.pontocerto.domain.WorkDayCalculator
import app.pontocerto.domain.toEpochMillis
import app.pontocerto.domain.mood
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

class DayOffTest {
    private val date = LocalDate.of(2026, 12, 24) // quinta-feira
    private val s = Settings(daysOff = setOf(date))

    @Test fun folgaNaoContaHorasNegativas() {
        val d = WorkDayCalculator.compute(s, date, emptyList(), date.atTime(18, 0))
        org.junit.Assert.assertFalse(d.isWorkDay)
        org.junit.Assert.assertTrue(d.isDayOff)
        assertEquals(0L, d.balanceMinutes)
        // Widget fica "Em dia/Folga", sem carinha brava por batida "atrasada".
        assertEquals(app.pontocerto.domain.Mood.HAPPY, d.mood(date.atTime(18, 0)).mood)
    }

    @Test fun batidaEmDiaDeFolgaViraHoraAMais() {
        val p = listOf(
            Punch(id = 1, timestamp = date.atTime(9, 0).toEpochMillis(), source = PunchSource.MANUAL),
            Punch(id = 2, timestamp = date.atTime(11, 0).toEpochMillis(), source = PunchSource.MANUAL),
        )
        assertEquals(120L, WorkDayCalculator.compute(s, date, p, date.atTime(18, 0)).balanceMinutes)
    }

    @Test fun outrosDiasContinuamNormais() {
        org.junit.Assert.assertTrue(s.isWorkDay(date.plusDays(1)))   // sexta
        org.junit.Assert.assertFalse(s.isWorkDay(date.plusDays(2)))  // sábado (fora dos dias de trabalho)
    }
}

class VacationTest {
    private val start = LocalDate.of(2027, 1, 4) // segunda
    private val end = LocalDate.of(2027, 1, 22)  // sexta
    private val v = app.pontocerto.data.Vacation(start, end)
    private val s = Settings(vacations = listOf(v))

    @Test fun diasDentroDasFeriasNaoSaoDeTrabalho() {
        org.junit.Assert.assertFalse(s.isWorkDay(start))
        org.junit.Assert.assertFalse(s.isWorkDay(end))
        org.junit.Assert.assertFalse(s.isWorkDay(start.plusDays(9)))
        org.junit.Assert.assertTrue(s.isWorkDay(start.minusDays(4))) // quinta antes
        org.junit.Assert.assertTrue(s.isWorkDay(end.plusDays(3)))    // segunda depois
        assertEquals(19, v.days)
    }

    @Test fun diaDeFeriasSemSaldoNegativo() {
        val d = WorkDayCalculator.compute(s, start.plusDays(1), emptyList(), start.plusDays(1).atTime(18, 0))
        org.junit.Assert.assertTrue(d.isDayOff)
        assertEquals(v, d.vacation)
        assertEquals(0L, d.balanceMinutes)
        assertEquals(app.pontocerto.domain.Mood.HAPPY, d.mood(start.plusDays(1).atTime(18, 0)).mood)
    }

    @Test fun salvaELeOsPeriodos() {
        val list = listOf(app.pontocerto.data.Vacation(LocalDate.of(2027, 7, 1), LocalDate.of(2027, 7, 10)), v)
        val text = app.pontocerto.data.Vacation.encode(list)
        assertEquals("2027-01-04..2027-01-22;2027-07-01..2027-07-10", text)
        assertEquals(list.sortedBy { it.start }, app.pontocerto.data.Vacation.decode(text))
        assertEquals(emptyList<app.pontocerto.data.Vacation>(), app.pontocerto.data.Vacation.decode(""))
        assertEquals(emptyList<app.pontocerto.data.Vacation>(), app.pontocerto.data.Vacation.decode("lixo;2027-13-01..x"))
    }
}

class LunchMinutesTest {
    @Test fun almocoDe1h36() {
        val date = LocalDate.of(2027, 1, 13)
        val s = Settings(lunchMinutes = 96, entryTime = java.time.LocalTime.of(8, 0), weeklyHours = 44.0)
        val p = listOf(
            Punch(id = 1, timestamp = date.atTime(8, 0).toEpochMillis(), source = PunchSource.EMAIL),
            Punch(id = 2, timestamp = date.atTime(12, 0).toEpochMillis(), source = PunchSource.EMAIL),
        )
        // Volta prevista = saída para o almoço + 1h36.
        val exp = WorkDayCalculator.compute(s, date, p, date.atTime(12, 30))
        assertEquals("1h36", app.pontocerto.ui.components.durationLabel(96))
        assertEquals("1h", app.pontocerto.ui.components.durationLabel(60))
        assertEquals("45 min", app.pontocerto.ui.components.durationLabel(45))
        // Carga diária 8h48 → saída = 08:00 + 8h48 + 1h36 = 18:24.
        assertEquals(date.atTime(18, 24), exp.predictedExit)
    }
}
