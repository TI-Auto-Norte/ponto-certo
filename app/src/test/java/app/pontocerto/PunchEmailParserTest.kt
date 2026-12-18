package app.pontocerto

import app.pontocerto.email.MailFilter
import app.pontocerto.email.PunchEmailParser
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDateTime

class PunchEmailParserTest {
    private val received = LocalDateTime.of(2026, 12, 18, 8, 3)

    @Test fun dataEHoraSeparadas() {
        val r = PunchEmailParser.parse(
            "Comprovante de Registro de Ponto",
            listOf("<p>Colaborador: Fulano</p><p>Data: 18/12/2026</p><p>Hora: 08:01</p><p>NSR: 000123456</p>"),
            received, false,
        )!!
        assertEquals(LocalDateTime.of(2026, 12, 18, 8, 1), r.dateTime)
        assertEquals("000123456", r.nsr)
    }

    @Test fun dataComAs() {
        val r = PunchEmailParser.parse("Ponto", listOf("Sua marcação foi registrada em 18/12/2026 às 12:04:33."), received, false)!!
        assertEquals(LocalDateTime.of(2026, 12, 18, 12, 4, 33), r.dateTime)
    }

    @Test fun ignoraDataDeEmissao() {
        val r = PunchEmailParser.parse(
            "Ponto",
            listOf("Marcação: 18/12/2026 13:02\nDocumento emitido em 18/12/2026 13:05"),
            received, false,
        )!!
        assertEquals(LocalDateTime.of(2026, 12, 18, 13, 2), r.dateTime)
    }

    @Test fun iso() {
        val r = PunchEmailParser.parse("x", listOf("clockin 2026-12-18T17:59:10-03:00"), received, false)!!
        assertEquals(LocalDateTime.of(2026, 12, 18, 17, 59, 10), r.dateTime)
    }

    @Test fun soHoraUsaDataDoRecebimento() {
        val r = PunchEmailParser.parse("x", listOf("Horário da batida 07:58"), received, false)!!
        assertEquals(LocalDateTime.of(2026, 12, 18, 7, 58), r.dateTime)
    }

    @Test fun fallbackRecebimento() {
        assertNull(PunchEmailParser.parse("x", listOf("sem nada"), received, false))
        val r = PunchEmailParser.parse("x", listOf("sem nada"), received, true)!!
        assertTrue(r.fromReceivedTime)
        assertEquals(received, r.dateTime)
    }

    @Test fun filtroSemAcento() {
        val f = MailFilter("carol, totvs", "marcacao, ponto")
        assertTrue(f.matches("TOTVS Carol <no-reply@carol.ai>", "Comprovante de Marcação"))
        assertTrue(!f.matches("outro@x.com", "Comprovante de Marcação"))
    }
}
