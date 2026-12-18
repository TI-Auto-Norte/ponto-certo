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
import com.sun.mail.imap.IMAPFolder
import javax.mail.Store
import javax.mail.search.AndTerm
import javax.mail.search.ComparisonTerm
import javax.mail.search.FromStringTerm
import javax.mail.search.OrTerm
import javax.mail.search.SearchTerm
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

    override var searchedIn: String? = null
        private set

    override suspend fun fetch(since: Instant, filter: MailFilter, limit: Int): List<MailMessage> = withContext(Dispatchers.IO) {
        if (password.isBlank()) throw MailConfigException("Informe a senha de app nas configurações")
        val store = connect()
        try {
            val inbox = resolveFolder(store, filter.folder)
            inbox.open(Folder.READ_ONLY)
            // IMAP filtra por dia; o filtro fino por horário é feito abaixo.
            // O remetente também é filtrado no servidor para não baixar a pasta inteira.
            var term: SearchTerm = ReceivedDateTerm(ComparisonTerm.GE, Date.from(since))
            val senders = filter.senderTerms
            if (senders.isNotEmpty()) {
                val from: SearchTerm = if (senders.size == 1) FromStringTerm(senders[0])
                else OrTerm(senders.map { FromStringTerm(it) }.toTypedArray<SearchTerm>())
                term = AndTerm(term, from)
            }
            // Mais recentes primeiro, respeitando o limite.
            val msgs = inbox.search(term).reversed().take(limit)
            searchedIn = "pasta IMAP \"${inbox.fullName}\""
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

    override suspend fun listFolders(): List<String> = withContext(Dispatchers.IO) {
        withStore { store ->
            store.defaultFolder.list("*")
                .filter { (it.type and Folder.HOLDS_MESSAGES) != 0 }
                .map { it.fullName }
                .sortedWith(compareBy({ !it.equals("INBOX", true) }, { !it.startsWith("[Gmail]") }, { it.lowercase() }))
        }
    }

    /**
     * Pasta vazia = "Todos os e-mails" do Gmail, encontrada pelo atributo \All
     * (funciona com o nome em qualquer idioma); se não existir, usa a Caixa de entrada.
     */
    private fun resolveFolder(store: Store, name: String): Folder {
        val n = name.trim()
        if (n.isEmpty()) {
            val all = store.defaultFolder.list("*").firstOrNull { f ->
                (f as? IMAPFolder)?.attributes?.any { it.equals("\\All", ignoreCase = true) } == true
            }
            return all ?: store.getFolder("INBOX")
        }
        val folder = store.getFolder(n)
        if (!folder.exists()) {
            val available = store.defaultFolder.list("*").take(15).joinToString { it.fullName }
            throw MailConfigException("Pasta \"$n\" não encontrada. Disponíveis: $available")
        }
        return folder
    }

    private fun <T> withStore(block: (Store) -> T): T {
        if (password.isBlank()) throw MailConfigException("Informe a senha de app nas configurações")
        val store = connect()
        try { return block(store) } finally { runCatching { store.close() } }
    }

    private fun connect(): Store {
        val props = Properties().apply {
            put("mail.store.protocol", "imaps")
            put("mail.imaps.host", host)
            put("mail.imaps.port", "993")
            put("mail.imaps.ssl.enable", "true")
            put("mail.imaps.connectiontimeout", "20000")
            put("mail.imaps.timeout", "30000")
        }
        val store = Session.getInstance(props).getStore("imaps")
        try {
            store.connect(host, email, password)
        } catch (e: javax.mail.AuthenticationFailedException) {
            throw MailConfigException("Falha de login IMAP: verifique e-mail e senha de app")
        }
        return store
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
