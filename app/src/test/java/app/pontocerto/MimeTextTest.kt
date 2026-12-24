package app.pontocerto

import app.pontocerto.email.MimeText
import app.pontocerto.email.PunchEmailParser
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Properties
import javax.mail.Session
import javax.mail.internet.MimeMessage

/** E-mail da Carol como chega por IMAP (quoted-printable, HTML), com dados trocados. */
class MimeTextTest {
    private val session = Session.getInstance(Properties())

    private fun parse(raw: String) = MimeMessage(session, raw.replace("\n", "\r\n").byteInputStream())

    private val html = """<div style=3D"background-color:#f6ffc4"><p>COMPROVANTE DE REGISTRO DE PONTO DO TRABALHADOR</p>=
<p style=3D"margin:4px 0;display:flex">CNPJ: 12345678000199 NSR: 100003</p><p>NOME: Fulano</p>=
<p style=3D"margin:4px 0;display:flex">DATA: 17/12/2026 HORA: 19:58</p><p>Atenciosamente, Time Carol</p></div>"""

    @Test fun htmlSimplesQuotedPrintable() {
        val msg = parse("""From: Carol <naoresponda@carol.ai>
Subject: Carol: Comprovante Clock-In
MIME-Version: 1.0
Content-Type: text/html; charset="UTF-8"
Content-Transfer-Encoding: quoted-printable

$html
""")
        val out = mutableListOf<String>()
        MimeText.collect(msg, out) { null }
        assertEquals(1, out.size)
        val r = PunchEmailParser.parseAll(msg.subject, out, null, false)
        assertEquals("100003", r.single().nsr)
        assertEquals("2026-12-17T19:58", r.single().dateTime.toString())
    }

    @Test fun multipartAlternativoBase64ELatin1() {
        val plain = java.util.Base64.getMimeEncoder().encodeToString("Marcação — NSR: 100003 DATA: 17/12/2026 HORA: 19:58".toByteArray(Charsets.ISO_8859_1))
        val msg = parse("""From: Carol <naoresponda@carol.ai>
Subject: Carol: Comprovante Clock-In
MIME-Version: 1.0
Content-Type: multipart/alternative; boundary="BB"

--BB
Content-Type: text/plain; charset=ISO-8859-1
Content-Transfer-Encoding: base64

$plain
--BB
Content-Type: text/html; charset="UTF-8"
Content-Transfer-Encoding: quoted-printable

$html
--BB--
""")
        val out = mutableListOf<String>()
        MimeText.collect(msg, out) { null }
        assertEquals(2, out.size)
        assertTrue(out[0].contains("Marcação"))
        val r = PunchEmailParser.parseAll(msg.subject, out, null, false)
        // Mesmo comprovante em texto e em HTML: vira uma batida só.
        assertEquals(listOf("100003"), r.map { it.nsr })
    }
}

/** E-mail real da Carol com dois comprovantes (dados pessoais trocados): "DATA: 23/12/2026&emsp;HORA: 18:15". */
class CarolEmlTest {
    @org.junit.Test fun leOsDoisComprovantesDoEmlReal() {
        val stream = javaClass.classLoader!!.getResourceAsStream("carol-dois-comprovantes.eml")
        val msg = javax.mail.internet.MimeMessage(javax.mail.Session.getInstance(java.util.Properties()), stream)
        val texts = mutableListOf<String>()
        app.pontocerto.email.MimeText.collect(msg, texts) { null }
        val r = app.pontocerto.email.PunchEmailParser.parseAll(msg.subject, texts, null, false)
        org.junit.Assert.assertEquals(listOf("100001", "100002"), r.map { it.nsr })
        org.junit.Assert.assertEquals(java.time.LocalDateTime.of(2026, 12, 23, 17, 25), r[0].dateTime)
        org.junit.Assert.assertEquals(java.time.LocalDateTime.of(2026, 12, 23, 18, 15), r[1].dateTime)
        org.junit.Assert.assertEquals(2, app.pontocerto.email.PunchEmailParser.countBlocks(msg.subject, texts))
    }
}
