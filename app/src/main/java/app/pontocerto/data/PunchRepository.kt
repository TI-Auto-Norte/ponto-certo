package app.pontocerto.data

import android.app.PendingIntent
import android.content.Context
import app.pontocerto.domain.endMillis
import app.pontocerto.domain.startMillis
import app.pontocerto.domain.toEpochMillis
import app.pontocerto.domain.toLocalDateTime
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

data class ConnectionTest(
    val ok: Boolean,
    val error: String?,
    val emails: Int = 0,
    val receipts: Int = 0,
    val latest: LocalDateTime? = null,
)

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

    companion object {
        /** Distância máxima para considerar que a batida manual e o comprovante são a mesma marcação. */
        const val MANUAL_MATCH_MS = 20 * 60_000L
    }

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

    /** Batidas de comprovante excluídas nos últimos [days] dias, para o usuário restaurar. */
    suspend fun deletedRecent(days: Long = 30): List<Punch> =
        dao.deletedSince(LocalDate.now().minusDays(days).startMillis())

    private fun source(s: Settings): MailSource = when (s.provider) {
        MailProvider.GOOGLE -> GmailApiSource(context, s.email)
        MailProvider.IMAP -> ImapSource(context, s.imapHost, s.email, settingsStore.imapPassword())
    }

    suspend fun lastReceipt(): LocalDateTime? = dao.lastEmail()?.timestamp?.toLocalDateTime()

    /**
     * Teste do assistente: conecta com a configuração atual e conta os comprovantes dos
     * últimos [days] dias, sem gravar nada.
     */
    suspend fun testConnection(days: Long = 30): ConnectionTest = mutex.withLock {
        val s = settingsStore.current()
        if (!s.isMailConfigured) return ConnectionTest(false, "Informe o e-mail.")
        val since = LocalDate.now().minusDays(days).atStartOfDay(zone).toInstant()
        try {
            val messages = source(s).fetch(since, MailFilter(s.senderFilter, s.subjectFilter, s.mailFolder), limit = 200)
            val punches = messages.flatMap { m ->
                PunchEmailParser.parseAll(m.subject, m.texts, LocalDateTime.ofInstant(m.received, zone), s.useReceivedTimeFallback)
            }
            ConnectionTest(true, null, emails = messages.size, receipts = punches.size, latest = punches.maxOfOrNull { it.dateTime })
        } catch (e: ConsentRequiredException) {
            ConnectionTest(false, "Falta autorizar o acesso ao Gmail.")
        } catch (e: Exception) {
            ConnectionTest(false, app.pontocerto.health.HealthCheck.friendlyError(e.message ?: e.javaClass.simpleName))
        }
    }

    /** Lista pastas/marcadores da conta configurada. */
    suspend fun listFolders(): Result<List<String>> = runCatching {
        val s = settingsStore.current()
        if (!s.isMailConfigured) throw IllegalStateException("Configure a conta de e-mail primeiro")
        source(s).listFolders()
    }

    /**
     * Diagnóstico da busca: repete o caminho da sincronização sem gravar nada e explica,
     * e-mail por e-mail, o que foi encontrado e por que algo foi descartado.
     */
    suspend fun diagnose(): List<String> = mutex.withLock {
        val out = mutableListOf<String>()
        val s = settingsStore.current()
        val fmt = java.time.format.DateTimeFormatter.ofPattern("dd/MM HH:mm")
        out += "■ CONFIGURAÇÃO"
        out += "Conta: ${s.email.ifBlank { "(não informada)" }} via ${s.provider.label}"
        out += "Onde procurar: ${s.mailFolder.ifBlank { "todos os e-mails" }}"
        out += "Remetente contém: ${s.senderFilter.ifBlank { "(qualquer)" }}"
        out += "Assunto contém: ${s.subjectFilter.ifBlank { "(qualquer)" }}"
        val back = s.daysBack.coerceIn(0, 60)
        val since = LocalDate.now().minusDays(back.toLong()).atStartOfDay(zone).toInstant()
        out += "Período: desde ${LocalDateTime.ofInstant(since, zone).format(fmt)} (${if (back == 0) "somente hoje" else "hoje + $back dias"})"
        if (!s.isMailConfigured) return out + "✗ Informe o e-mail nas configurações."

        val src = source(s)
        out += ""
        out += "■ BUSCA (filtro de assunto desligado para ver tudo do remetente)"
        val messages = try {
            src.fetch(since, MailFilter(s.senderFilter, "", s.mailFolder), limit = 40)
        } catch (e: ConsentRequiredException) {
            return out + "✗ Falta autorizar o acesso ao Gmail: toque em \"Conectar e autorizar Gmail\"."
        } catch (e: Exception) {
            return out + "✗ Erro ao acessar o e-mail: ${e.message ?: e.javaClass.simpleName}"
        }
        out += "✓ Conectado. Procurado em: ${src.searchedIn ?: "?"}"
        out += "E-mails do remetente no período: ${messages.size}"

        if (messages.isEmpty()) {
            out += ""
            out += "■ NENHUM E-MAIL DO REMETENTE. Últimos e-mails do período (sem filtro):"
            val any = runCatching { src.fetch(since, MailFilter("", "", s.mailFolder), limit = 15) }
            any.onFailure { out += "✗ ${it.message}" }
            any.getOrNull()?.let { list ->
                if (list.isEmpty()) out += "(nenhum e-mail no período — aumente \"Buscar dias anteriores\" ou confira a pasta)"
                list.forEach { m -> out += "• ${LocalDateTime.ofInstant(m.received, zone).format(fmt)} | ${m.from} | ${m.subject}" }
            }
            out += "Dica: ajuste \"Remetente contém\" para algo que apareça no remetente acima."
            return out
        }

        val filter = MailFilter(s.senderFilter, s.subjectFilter, s.mailFolder)
        messages.sortedByDescending { it.received }.forEachIndexed { i, m ->
            out += ""
            out += "■ E-MAIL ${i + 1}: ${LocalDateTime.ofInstant(m.received, zone).format(fmt)}"
            out += "De: ${m.from}"
            out += "Assunto: ${m.subject}"
            if (!filter.matches(m.from, m.subject)) {
                out += "✗ DESCARTADO pelo filtro de assunto \"${s.subjectFilter}\""
                return@forEachIndexed
            }
            out += "Conteúdo lido: ${m.texts.size} parte(s), ${m.texts.sumOf { it.length }} caracteres"
            val parsed = PunchEmailParser.parseAll(m.subject, m.texts, LocalDateTime.ofInstant(m.received, zone), s.useReceivedTimeFallback)
            if (parsed.isEmpty()) {
                out += "✗ Nenhuma data/hora reconhecida. Trecho do texto:"
                val text = m.texts.joinToString(" ") { PunchEmailParser.normalize(it) }
                val idx = text.indexOf("DATA", ignoreCase = true).takeIf { it >= 0 } ?: 0
                out += "  \"" + text.substring(idx, (idx + 160).coerceAtMost(text.length)).replace('\n', ' ') + "\""
            }
            parsed.forEachIndexed { k, pp ->
                val key = pp.nsr?.let { "nsr:$it" } ?: if (k == 0) m.id else "${m.id}#$k"
                val existing = dao.byMessage(key)
                val status = when {
                    existing == null -> "NOVA (será lançada ao atualizar)"
                    existing.deleted -> "já importada e EXCLUÍDA por você (restaure em Ajustes → Batidas excluídas)"
                    else -> "já lançada"
                }
                out += "✓ Batida ${pp.dateTime.format(java.time.format.DateTimeFormatter.ofPattern("dd/MM/yyyy HH:mm"))}" +
                    (pp.nsr?.let { " · NSR $it" } ?: "") + " → $status"
            }
            // Comprovantes presentes no texto mas não lidos: mostra o trecho para corrigir o leitor.
            val blocks = PunchEmailParser.countBlocks(m.subject, m.texts)
            if (blocks > parsed.size) {
                out += "⚠ O e-mail tem $blocks comprovante(s), mas só ${parsed.size} foram lidos. Trecho não lido:"
                PunchEmailParser.unreadableBlocks(m.subject, m.texts).forEach { b ->
                    out += "  \"" + b.replace('\n', ' ') + "\""
                }
            }
        }
        out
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
                    if (id > 0) {
                        added += punch.copy(id = id)
                        // O comprovante substitui a batida manual lançada para o mesmo horário.
                        val t = punch.timestamp
                        dao.manualBetween(t - MANUAL_MATCH_MS, t + MANUAL_MATCH_MS).forEach { dao.hardDeleteManual(it.id) }
                    }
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
