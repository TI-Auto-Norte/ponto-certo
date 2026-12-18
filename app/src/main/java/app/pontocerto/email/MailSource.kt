package app.pontocerto.email

import android.app.PendingIntent
import java.time.Instant

data class MailMessage(
    val id: String,
    val from: String,
    val subject: String,
    val received: Instant,
    /** Corpo do e-mail e textos extraídos de PDFs anexos. */
    val texts: List<String>,
)

/** Lançada quando a conta Google precisa que o usuário conceda acesso (tela de consentimento). */
class ConsentRequiredException(val intent: PendingIntent) :
    Exception("É preciso autorizar o acesso ao Gmail")

class MailConfigException(message: String) : Exception(message)

interface MailSource {
    /** Busca e-mails recebidos a partir de [since] que passam pelos filtros. */
    suspend fun fetch(since: Instant, filter: MailFilter, limit: Int = 500): List<MailMessage>

    /** Pasta (IMAP) ou consulta (Gmail) usada na última busca — para o diagnóstico. */
    val searchedIn: String?

    /** Pastas (IMAP) ou marcadores (Gmail) disponíveis na conta. */
    suspend fun listFolders(): List<String>
}

/**
 * @param folder pasta/marcador onde procurar; vazio = todos os e-mails.
 */
data class MailFilter(val sender: String, val subject: String, val folder: String = "") {
    private fun terms(s: String) = s.split(',', ';').map { it.trim() }.filter { it.isNotEmpty() }
    val senderTerms get() = terms(sender)
    val subjectTerms get() = terms(subject)

    fun matches(from: String, subj: String): Boolean {
        val okFrom = senderTerms.isEmpty() || senderTerms.any { from.contains(it, ignoreCase = true) }
        val okSubj = subjectTerms.isEmpty() || subjectTerms.any { stripAccents(subj).contains(stripAccents(it), ignoreCase = true) }
        return okFrom && okSubj
    }

    companion object {
        fun stripAccents(s: String): String =
            java.text.Normalizer.normalize(s, java.text.Normalizer.Form.NFD).replace(Regex("\\p{M}+"), "")
    }
}
