package app.pontocerto.scheduling

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import app.pontocerto.PontoApp
import app.pontocerto.domain.Slot
import app.pontocerto.domain.formatMinutes
import app.pontocerto.domain.hhmm
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.GlobalScope
import kotlinx.coroutines.launch
import java.time.LocalDate

class AlarmReceiver : BroadcastReceiver() {

    companion object {
        const val ACTION_EVENT = "app.pontocerto.EVENT"
        const val ACTION_SYNC_NOW = "app.pontocerto.SYNC_NOW"
        const val EXTRA_TYPE = "type"
        const val EXTRA_SLOT = "slot"
    }

    @OptIn(kotlinx.coroutines.DelicateCoroutinesApi::class)
    override fun onReceive(context: Context, intent: Intent) {
        val pending = goAsync()
        GlobalScope.launch(Dispatchers.Default) {
            try {
                handle(context, intent)
            } finally {
                pending.finish()
            }
        }
    }

    private suspend fun handle(context: Context, intent: Intent) {
        val app = PontoApp.instance
        if (intent.action == ACTION_SYNC_NOW) {
            AutoSearchWorker.runNow(context)
            return
        }
        val type = intent.getStringExtra(EXTRA_TYPE)?.let { EventType.valueOf(it) } ?: return
        val slot = intent.getStringExtra(EXTRA_SLOT)?.let { Slot.valueOf(it) } ?: return
        val s = app.settingsStore.current()
        val today = LocalDate.now()
        val punches = app.repository.day(today)
        val stillPending = punches.size <= slot.ordinal
        val expected = app.scheduler.effectiveExpected(s, today, punches)[slot]

        when (type) {
            EventType.REMINDER -> if (stillPending) {
                Notifications.show(
                    context, 1000 + slot.ordinal, Notifications.CH_REMINDER,
                    "⏰ Hora de bater o ponto: ${slot.label}",
                    "Batida prevista para ${expected?.hhmm()} (tolerância de ${s.toleranceMinutes} min).",
                    withSyncAction = true,
                )
            }
            EventType.SEARCH_START -> if (stillPending) AutoSearchWorker.ensureRunning(context)
            EventType.LATE -> if (stillPending) {
                Notifications.show(
                    context, Notifications.ID_ALERT + slot.ordinal, Notifications.CH_ALERT,
                    "⚠️ ${slot.label} ainda não encontrada",
                    "Esperada às ${expected?.hhmm()}. Já passou da tolerância — confira se o ponto foi registrado.",
                    withSyncAction = true,
                )
            }
            EventType.WIDGET_DUE, EventType.WIDGET_LATE, EventType.WIDGET_FURIOUS -> Unit // só redesenha
            EventType.OVERTIME -> if (punches.size % 2 == 1) {
                Notifications.show(
                    context, Notifications.ID_ALERT + 9, Notifications.CH_ALERT,
                    "Você está há 2h além da jornada",
                    "O limite de horas extras diárias está sendo atingido. Saldo do dia acima de ${formatMinutes(120, true)}.",
                )
            }
        }
        app.scheduler.rescheduleAll()
    }
}
