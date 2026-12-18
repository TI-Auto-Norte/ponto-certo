package app.pontocerto.scheduling

import android.content.Context
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import app.pontocerto.PontoApp
import app.pontocerto.domain.Slot
import app.pontocerto.domain.hhmm
import app.pontocerto.domain.toLocalDateTime
import java.time.LocalDate
import java.time.LocalDateTime
import java.util.concurrent.TimeUnit

/**
 * Busca a batida no e-mail e, enquanto a batida esperada não aparecer (dentro da janela
 * configurada), agenda a si mesmo de novo após o intervalo escolhido (padrão 10 min).
 */
class AutoSearchWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {

    companion object {
        private const val NAME = "auto_search"

        private fun request(delayMin: Long) = OneTimeWorkRequestBuilder<AutoSearchWorker>()
            .setInitialDelay(delayMin, TimeUnit.MINUTES)
            .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build())
            .build()

        /** Inicia a busca se ainda não houver uma agendada. */
        fun ensureRunning(context: Context) {
            WorkManager.getInstance(context).enqueueUniqueWork(NAME, ExistingWorkPolicy.KEEP, request(0))
        }

        fun runNow(context: Context) {
            WorkManager.getInstance(context).enqueueUniqueWork(NAME, ExistingWorkPolicy.REPLACE, request(0))
        }

        fun stop(context: Context) = WorkManager.getInstance(context).cancelUniqueWork(NAME)

        private fun scheduleNext(context: Context, delayMin: Long) {
            WorkManager.getInstance(context).enqueueUniqueWork(NAME, ExistingWorkPolicy.APPEND_OR_REPLACE, request(delayMin))
        }
    }

    override suspend fun doWork(): Result {
        val app = PontoApp.instance
        val s = app.settingsStore.current()
        if (!s.isMailConfigured) return Result.success()

        val result = app.repository.sync()

        if (result.newPunches.isNotEmpty() && s.notifyOnDetected) {
            val today = LocalDate.now()
            val all = app.repository.day(today)
            val text = result.newPunches.sortedBy { it.timestamp }.joinToString("\n") { p ->
                val dt = p.timestamp.toLocalDateTime()
                val idx = all.indexOfFirst { it.id == p.id }
                val label = if (dt.toLocalDate() == today) Slot.entries.getOrNull(idx)?.label ?: "Batida" else "Batida de ${dt.toLocalDate()}"
                "✓ $label às ${dt.hhmm()}"
            }
            Notifications.show(
                applicationContext, Notifications.ID_DETECTED, Notifications.CH_DETECTED,
                if (result.newPunches.size == 1) "Batida registrada" else "${result.newPunches.size} batidas registradas",
                text,
            )
        }
        if (result.consent != null) {
            Notifications.show(
                applicationContext, Notifications.ID_CONSENT, Notifications.CH_ALERT,
                "Autorize o acesso ao Gmail",
                "Abra o Ponto Certo e toque em Atualizar para conceder acesso à leitura dos comprovantes.",
            )
        }

        app.scheduler.rescheduleAll()

        // Continua buscando enquanto houver batida pendente dentro da janela.
        if (s.autoSearchEnabled && result.consent == null) {
            val now = LocalDateTime.now()
            val today = now.toLocalDate()
            val punches = app.repository.day(today)
            val pending = app.scheduler.pendingSlot(s, today, punches)
            if (pending != null) {
                val (_, exp) = pending
                val windowEnd = exp.plusMinutes(s.autoSearchWindowMin.toLong())
                if (!now.isBefore(exp.minusMinutes(1)) && now.isBefore(windowEnd)) {
                    scheduleNext(applicationContext, s.autoSearchIntervalMin.toLong().coerceAtLeast(1))
                }
            }
        }
        return Result.success()
    }
}
