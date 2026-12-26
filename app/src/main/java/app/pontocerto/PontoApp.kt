package app.pontocerto

import android.app.Application
import app.pontocerto.data.AppDatabase
import app.pontocerto.data.PunchRepository
import app.pontocerto.data.SettingsStore
import app.pontocerto.scheduling.Notifications
import app.pontocerto.scheduling.ReminderScheduler
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch

class PontoApp : Application() {
    val appScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    val database by lazy { AppDatabase.build(this) }
    val settingsStore by lazy { SettingsStore(this) }
    val repository by lazy { PunchRepository(this, database.punchDao(), settingsStore) }
    val scheduler by lazy { ReminderScheduler(this) }

    @OptIn(kotlinx.coroutines.FlowPreview::class)
    override fun onCreate() {
        super.onCreate()
        instance = this
        Notifications.createChannels(this)
        // Apaga o APK de atualização depois que a versão nova foi instalada.
        appScope.launch(kotlinx.coroutines.Dispatchers.IO) { runCatching { app.pontocerto.update.ApkInstaller.cleanup(this@PontoApp) } }
        appScope.launch { settingsStore.migrate() }
        // Reagenda lembretes sempre que configurações relevantes mudarem.
        appScope.launch {
            settingsStore.settings
                .map { it.copy(lastSyncAt = 0, lastSyncError = null, themeId = "", layoutStyle = it.layoutStyle, themeMode = it.themeMode) }
                .distinctUntilChanged()
                .debounce(500)
                .collect { scheduler.rescheduleAll() }
        }
        // Tema/aparência: só redesenha os widgets (não precisa reagendar nada).
        appScope.launch {
            settingsStore.settings
                .map { Triple(it.themeId, it.themeMode, it.layoutStyle) }
                .distinctUntilChanged()
                .debounce(500)
                .collect { app.pontocerto.widget.PontoWidgets.updateAll(this@PontoApp) }
        }
        // Quem já tinha widget na tela antes desta versão também ganha a atualização periódica.
        appScope.launch {
            if (runCatching { app.pontocerto.widget.PontoWidgets.hasAny(this@PontoApp) }.getOrDefault(false)) {
                app.pontocerto.widget.WidgetRefreshWorker.schedule(this@PontoApp)
            }
        }
    }

    companion object {
        lateinit var instance: PontoApp
            private set
    }
}
