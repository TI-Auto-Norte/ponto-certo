package app.pontocerto.data

import android.app.PendingIntent
import android.content.Context
import app.pontocerto.domain.endMillis
import app.pontocerto.domain.startMillis
import app.pontocerto.domain.toEpochMillis
import app.pontocerto.domain.zone
import app.pontocerto.email.ConsentRequiredException
import app.pontocerto.email.GmailApiSource
import app.pontocerto.email.ImapSource
import app.pontocerto.email.MailFilter
import app.pontocerto.email.MailSource
import app.pontocerto.email.PunchEmailParser
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.time.LocalDate
import java.time.LocalDateTime

data class SyncResult(
    val newPunches: List<Punch> = emptyList(),
    val scanned: Int = 0,
    val error: String? = null,
    val consent: PendingIntent? = null,
)

class PunchRepository(
    private val context: Context,
    private val dao: PunchDao,
    private val settingsStore: SettingsStore,
) {
    private val mutex = Mutex()

    fun observeRange(from: LocalDate, toInclusive: LocalDate): Flow<List<Punch>> =
        dao.observeBetween(from.startMillis(), toInclusive.endMillis())

    suspend fun day(date: LocalDate): List<Punch> = dao.between(date.startMillis(), date.endMillis())
    suspend fun range(from: LocalDate, toInclusive: LocalDate) = dao.between(from.startMillis(), toInclusive.endMillis())
    suspend fun all() = dao.all()

    suspend fun addManual(at: LocalDateTime, note: String? = null): Long =
        dao.insert(Punch(timestamp = at.withSecond(0).withNano(0).toEpochMillis(), source = PunchSource.MANUAL, note = note))

    /** Exclusão manual: e-mails viram "tombstone" para não voltarem na próxima busca. */
    suspend fun delete(punch: Punch) = dao.softDelete(punch.id)
    suspend fun restore(punch: Punch) = dao.restore(punch.id)

    private fun source(s: Settings): MailSource = when (s.provider) {
        MailProvider.GOOGLE -> GmailApiSource(context, s.email)
        MailProvider.IMAP -> ImapSource(context, s.imapHost, s.email, settingsStore.imapPassword())
    }

    /** Lista pastas/marcadores da conta configurada. */
    suspend fun listFolders(): Result<List<String>> = runCatching {
        val s = settingsStore.current()
        if (!s.isMailConfigured) throw IllegalStateException("Configure a conta de e-mail primeiro")
        source(s).listFolders()
    }

    /**
     * Busca os comprovantes no e-mail e lança as batidas novas.
     * @param daysBack 0 = somente hoje; N = hoje e os N dias anteriores.
     */
    suspend fun sync(daysBack: Int? = null): SyncResult = mutex.withLock {
        val s = settingsStore.current()
        if (!s.isMailConfigured) {
            return SyncResult(error = "Configure a conta de e-mail nas configurações")
        }
        val back = (daysBack ?: s.daysBack).coerceIn(0, 60)
        val since = LocalDate.now().minusDays(back.toLong()).atStartOfDay(zone).toInstant()
        val result = try {
            val messages = source(s).fetch(since, MailFilter(s.senderFilter, s.subjectFilter, s.mailFolder))
            val added = mutableListOf<Punch>()
            for (m in messages) {
                val received = LocalDateTime.ofInstant(m.received, zone)
                val parsed = PunchEmailParser.parseAll(m.subject, m.texts, received, s.useReceivedTimeFallback)
                parsed.forEachIndexed { i, pp ->
                    // Chave única por comprovante: NSR quando houver; senão e-mail + posição.
                    val key = pp.nsr?.let { "nsr:$it" } ?: if (i == 0) m.id else "${m.id}#$i"
                    if (dao.countByMessage(key) > 0) return@forEachIndexed // já importado ou excluído
                    val punch = Punch(
                        timestamp = pp.dateTime.toEpochMillis(),
                        source = PunchSource.EMAIL,
                        messageId = key,
                        nsr = pp.nsr,
                        note = if (pp.fromReceivedTime) "Horário de recebimento do e-mail" else null,
                    )
                    val id = dao.insert(punch)
                    if (id > 0) added += punch.copy(id = id)
                }
            }
            SyncResult(newPunches = added, scanned = messages.size)
        } catch (e: ConsentRequiredException) {
            SyncResult(error = e.message, consent = e.intent)
        } catch (e: Exception) {
            SyncResult(error = e.message ?: e.javaClass.simpleName)
        }
        settingsStore.markSync(result.error)
        result
    }
}
