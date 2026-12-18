package app.pontocerto.email

import java.nio.charset.Charset
import javax.mail.Message
import javax.mail.Multipart
import javax.mail.Part
import javax.mail.Session
import javax.mail.internet.ContentType
import javax.mail.internet.MimeMessage
import javax.mail.internet.MimeMultipart

/**
 * Extrai o texto de um e-mail MIME (IMAP).
 *
 * Lê os bytes já decodificados (base64 / quoted-printable) de cada parte e aplica o charset
 * do cabeçalho, sem depender de `Part.getContent()`: no Android, esse método pode devolver
 * um InputStream em vez de String quando os manipuladores do JavaMail (mailcap) não carregam,
 * e o corpo do comprovante seria descartado.
 */
object MimeText {

    fun collect(part: Part, out: MutableList<String>, pdf: (ByteArray) -> String?) {
        when {
            part.isMimeType("multipart/*") -> {
                val mp = (runCatching { part.content }.getOrNull() as? Multipart)
                    ?: MimeMultipart(part.dataHandler.dataSource)
                for (i in 0 until mp.count) collect(mp.getBodyPart(i), out, pdf)
            }
            part.isMimeType("message/rfc822") -> {
                val inner = (runCatching { part.content }.getOrNull() as? Message)
                    ?: MimeMessage(Session.getInstance(java.util.Properties()), part.inputStream)
                collect(inner, out, pdf)
            }
            part.isMimeType("application/pdf") || part.fileName?.endsWith(".pdf", true) == true -> {
                pdf(part.inputStream.use { it.readBytes() })?.let { out += it }
            }
            part.isMimeType("text/*") -> text(part)?.takeIf { it.isNotBlank() }?.let { out += it }
        }
    }

    fun text(part: Part): String? = runCatching {
        val bytes = part.inputStream.use { it.readBytes() }
        val charset = runCatching { ContentType(part.contentType).getParameter("charset") }.getOrNull()
            ?.let { name -> runCatching { Charset.forName(javax.mail.internet.MimeUtility.javaCharset(name)) }.getOrNull() }
            ?: Charsets.UTF_8
        String(bytes, charset)
    }.getOrNull()
}
