package app.pontocerto.email

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.time.Instant
import java.util.Date
import java.util.Properties
import javax.mail.Folder
import javax.mail.Message
import javax.mail.Multipart
import javax.mail.Part
import javax.mail.Session
import javax.mail.internet.InternetAddress
import javax.mail.search.ComparisonTerm
import javax.mail.search.ReceivedDateTerm

/**
 * Lê a caixa de entrada por IMAP. Para Gmail: ative a verificação em duas etapas e
 * crie uma "senha de app" em myaccount.google.com/apppasswords.
 */
class ImapSource(
    private val context: Context,
    private val host: String,
    private val email: String,
    private val password: String,
) : MailSource {

    override suspend fun fetch(since: Instant, filter: MailFilter): List<MailMessage> = withContext(Dispatchers.IO) {
        if (password.isBlank()) throw MailConfigException("Informe a senha de app nas configurações")
        val props = Properties().apply {
            put("mail.store.protocol", "imaps")
            put("mail.imaps.host", host)
            put("mail.imaps.port", "993")
            put("mail.imaps.ssl.enable", "true")
            put("mail.imaps.connectiontimeout", "20000")
            put("mail.imaps.timeout", "30000")
        }
        val session = Session.getInstance(props)
        val store = session.getStore("imaps")
        try {
            store.connect(host, email, password)
        } catch (e: javax.mail.AuthenticationFailedException) {
            throw MailConfigException("Falha de login IMAP: verifique e-mail e senha de app")
        }
        try {
            val inbox = store.getFolder("INBOX")
            inbox.open(Folder.READ_ONLY)
            // IMAP filtra por dia; o filtro fino por horário é feito abaixo.
            val msgs = inbox.search(ReceivedDateTerm(ComparisonTerm.GE, Date.from(since)))
            val result = msgs.mapNotNull { m ->
                runCatching {
                    val from = (m.from?.firstOrNull() as? InternetAddress)?.let { "${it.personal ?: ""} <${it.address}>" }
                        ?: m.from?.firstOrNull()?.toString().orEmpty()
                    val subject = m.subject.orEmpty()
                    val received = (m.receivedDate ?: m.sentDate)?.toInstant() ?: Instant.now()
                    if (received.isBefore(since) || !filter.matches(from, subject)) return@runCatching null
                    val texts = mutableListOf<String>()
                    collect(m, texts)
                    val id = m.getHeader("Message-ID")?.firstOrNull() ?: "imap:${inbox.fullName}:${m.messageNumber}:${received.toEpochMilli()}"
                    MailMessage(id, from, subject, received, texts)
                }.getOrNull()
            }
            inbox.close(false)
            result
        } finally {
            runCatching { store.close() }
        }
    }

    private fun collect(part: Part, out: MutableList<String>) {
        when {
            part.isMimeType("text/plain") || part.isMimeType("text/html") -> (part.content as? String)?.let { out += it }
            part.isMimeType("multipart/*") -> {
                val mp = part.content as Multipart
                for (i in 0 until mp.count) collect(mp.getBodyPart(i), out)
            }
            part.isMimeType("message/rfc822") -> (part.content as? Message)?.let { collect(it, out) }
            part.isMimeType("application/pdf") || part.fileName?.endsWith(".pdf", true) == true -> {
                val bytes = part.inputStream.use { it.readBytes() }
                PdfText.extract(context, bytes)?.let { out += it }
            }
        }
    }
}
