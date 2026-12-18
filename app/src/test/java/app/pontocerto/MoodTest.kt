package app.pontocerto

import app.pontocerto.data.Punch
import app.pontocerto.data.PunchSource
import app.pontocerto.data.Settings
import app.pontocerto.domain.Mood
import app.pontocerto.domain.WorkDayCalculator
import app.pontocerto.domain.mood
import app.pontocerto.domain.toEpochMillis
import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.LocalDate

class MoodTest {
    private val date = LocalDate.of(2026, 12, 18) // sexta
    private val s = Settings(toleranceMinutes = 10, alarmMinutesBefore = 5)
    private fun p(h: Int, m: Int) = Punch(timestamp = date.atTime(h, m).toEpochMillis(), source = PunchSource.EMAIL)
    private fun mood(h: Int, m: Int, vararg ps: Punch) =
        WorkDayCalculator.compute(s, date, ps.toList(), date.atTime(h, m)).mood(date.atTime(h, m))

    @Test fun antesDaHoraFeliz() = assertEquals(Mood.HAPPY, mood(7, 40).mood)
    @Test fun naJanelaSerio() = assertEquals(Mood.SERIOUS, mood(7, 55).mood)
    @Test fun dentroDaToleranciaSerio() = assertEquals(Mood.SERIOUS, mood(8, 9).mood)
    @Test fun atrasadoIrritado() {
        val m = mood(8, 20)
        assertEquals(Mood.ANGRY, m.mood); assertEquals(20, m.lateMinutes)
    }
    @Test fun maisDe30MuitoIrritado() = assertEquals(Mood.FURIOUS, mood(8, 31).mood)
    @Test fun batidaFeitaVoltaFeliz() = assertEquals(Mood.HAPPY, mood(8, 31, p(8, 2)).mood)
    @Test fun diaCompletoFeliz() = assertEquals(Mood.HAPPY, mood(19, 0, p(8, 0), p(12, 0), p(13, 0), p(17, 48)).mood)
    @Test fun sabadoFeliz() {
        val sat = LocalDate.of(2026, 12, 19)
        assertEquals(Mood.HAPPY, WorkDayCalculator.compute(s, sat, emptyList(), sat.atTime(9, 0)).mood(sat.atTime(9, 0)).mood)
    }
}
