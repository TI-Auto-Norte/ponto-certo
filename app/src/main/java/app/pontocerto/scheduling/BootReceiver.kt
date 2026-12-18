package app.pontocerto.scheduling

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import app.pontocerto.PontoApp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.GlobalScope
import kotlinx.coroutines.launch

class BootReceiver : BroadcastReceiver() {
    @OptIn(kotlinx.coroutines.DelicateCoroutinesApi::class)
    override fun onReceive(context: Context, intent: Intent) {
        val pending = goAsync()
        GlobalScope.launch(Dispatchers.Default) {
            try { PontoApp.instance.scheduler.rescheduleAll() } finally { pending.finish() }
        }
    }
}
