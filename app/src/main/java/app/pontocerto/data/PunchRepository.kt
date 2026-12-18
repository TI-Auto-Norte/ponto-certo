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
            val messages = source(s).fetch(since, MailFilter(s.senderFilter, s.subjectFilter))
            val added = mutableListOf<Punch>()
            for (m in messages) {
                if (dao.countByMessage(m.id) > 0) continue // já importado (ou excluído pelo usuário)
                val received = LocalDateTime.ofInstant(m.received, zone)
                val parsed = PunchEmailParser.parse(m.subject, m.texts, received, s.useReceivedTimeFallback) ?: continue
                val punch = Punch(
                    timestamp = parsed.dateTime.toEpochMillis(),
                    source = PunchSource.EMAIL,
                    messageId = m.id,
                    nsr = parsed.nsr,
                    note = if (parsed.fromReceivedTime) "Horário de recebimento do e-mail" else null,
                )
                val id = dao.insert(punch)
                if (id > 0) added += punch.copy(id = id)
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
