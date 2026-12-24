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

/** Estrutura real do e-mail "Carol: Comprovante Clock-In" (dados pessoais trocados). */
class ClockInFormatTest {
    private fun block(nsr: String, data: String, hora: String) = """
        <div style="background-color:#f6ffc4"><p style="margin-bottom:35px;text-align:center">COMPROVANTE DE REGISTRO DE PONTO DO TRABALHADOR</p>
        <p style="margin:4px 0">EMPREGADOR: Empresa Exemplo</p><p style="margin:4px 0;display:flex">CNPJ: 12345678000199 NSR: $nsr</p>
        <p style="margin:4px 0">CEI/CNO/CAEPF: N/A</p><p style="margin:4px 0">LOCAL: <a href="https://maps">Rua Exemplo, 100</a></p>
        <p style="margin:4px 0">DISPOSITIVO: 2a4e44a2786181bc</p><p style="margin:4px 0">NOME: Fulano de Tal</p>
        <p style="margin:4px 0">CPF: 12345678900</p><p style="margin:4px 0;display:flex">DATA: $data HORA: $hora</p></div>
    """

    private val header = """<p style="font-size:20px">Mensagem TOTVS RH Clock-In:</p><p>Olá Fulano,</p>
        <p>Estamos enviando abaixo as imagens dos comprovantes de suas marcações. </p>"""
    private val footer = """<p>**Este e-mail é automatico e não deve ser respondido.**</p><p>Time Carol</p>
        <a href="https://maps">Av. Braz Leme, 1000 - Santana,</a> São Paulo - SP, 02511-000"""
    private val received = LocalDateTime.of(2026, 12, 17, 20, 13)

    @Test fun umComprovante() {
        val r = PunchEmailParser.parseAll("Carol: Comprovante Clock-In", listOf(header + block("100003", "17/12/2026", "19:58") + footer), received, true)
        assertEquals(1, r.size)
        assertEquals(LocalDateTime.of(2026, 12, 17, 19, 58), r[0].dateTime)
        assertEquals("100003", r[0].nsr)
    }

    @Test fun variosComprovantesNoMesmoEmail() {
        val body = header + block("100004", "17/12/2026", "07:59") + block("100005", "17/12/2026", "12:01") + footer
        val r = PunchEmailParser.parseAll("Carol: Comprovante Clock-In", listOf(body), received, true)
        assertEquals(listOf("100004", "100005"), r.map { it.nsr })
        assertEquals(LocalDateTime.of(2026, 12, 17, 12, 1), r[1].dateTime)
    }

    /** Caso real de 23/12: dois comprovantes no mesmo e-mail, o segundo formatado diferente. */
    @Test fun segundoComprovanteComFormatoDiferente() {
        val second = block("100002", "23/12/2026", "18:15")
            .replace("DATA: 23/12/2026 HORA: 18:15", "DATA:</span> <span>23/12/2026</span>&#x20;&#x20;<b>HORA</b>&#8203;: 18:15")
        val body = header + block("100001", "23/12/2026", "17:25") + second + footer
        val r = PunchEmailParser.parseAll("Carol: Comprovante Clock-In", listOf(body), received, true)
        assertEquals(listOf("100001", "100002"), r.map { it.nsr })
        assertEquals(LocalDateTime.of(2026, 12, 23, 18, 15), r[1].dateTime)
    }

    @Test fun blocoSemRotuloHoraUsaDataEHora() {
        val second = block("100002", "23/12/2026", "18:15").replace("DATA: 23/12/2026 HORA: 18:15", "Marcação em 23/12/2026 às 18:15")
        val body = header + block("100001", "23/12/2026", "17:25") + second + footer
        val r = PunchEmailParser.parseAll("Carol: Comprovante Clock-In", listOf(body), received, true)
        assertEquals(2, r.size)
        assertEquals(LocalDateTime.of(2026, 12, 23, 18, 15), r[1].dateTime)
    }

    @Test fun quotedPrintableSemDecodificar() {
        val body = (header + block("100001", "23/12/2026", "17:25") + block("100002", "23/12/2026", "18:15") + footer)
            .replace("=", "=3D").replace("DATA: 23/12/2026 HORA: 18:15", "DATA: 23/12/20=\r\n26 HORA: 18:15")
        val r = PunchEmailParser.parseAll("Carol: Comprovante Clock-In", listOf(body), received, true)
        assertEquals(listOf("100001", "100002"), r.map { it.nsr })
    }

    @Test fun diagnosticoContaBlocos() {
        val body = header + block("1", "23/12/2026", "17:25") + block("2", "23/12/2026", "xx") + footer
        assertEquals(2, PunchEmailParser.countBlocks("", listOf(body)))
        assertEquals(1, PunchEmailParser.unreadableBlocks("", listOf(body)).size)
    }

    @Test fun filtroPadraoAceitaCarol() {
        val d = app.pontocerto.data.Settings()
        assertTrue(MailFilter(d.senderFilter, d.subjectFilter).matches("Carol <naoresponda@carol.ai>", "Carol: Comprovante Clock-In"))
    }
}
