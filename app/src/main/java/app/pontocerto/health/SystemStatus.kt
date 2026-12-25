package app.pontocerto.health

import android.Manifest
import android.app.NotificationManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.PowerManager
import android.provider.Settings as AndroidSettings
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import app.pontocerto.PontoApp
import app.pontocerto.scheduling.Notifications

/** Estado das permissões do Android que o app precisa. */
data class SystemStatus(
    val notifications: Boolean,
    val reminderChannel: Boolean,
    val exactAlarms: Boolean,
    val battery: Boolean,
) {
    val allGranted get() = notifications && reminderChannel && exactAlarms && battery

    companion object {
        fun read(ctx: Context): SystemStatus {
            val notif = Build.VERSION.SDK_INT < 33 ||
                ContextCompat.checkSelfPermission(ctx, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED
            val channel = runCatching {
                val nm = ctx.getSystemService(NotificationManager::class.java)
                nm.areNotificationsEnabled() &&
                    (nm.getNotificationChannel(Notifications.CH_REMINDER)?.importance ?: NotificationManager.IMPORTANCE_HIGH) != NotificationManager.IMPORTANCE_NONE
            }.getOrDefault(true)
            val exact = runCatching { PontoApp.instance.scheduler.canScheduleExact() }.getOrDefault(true)
            val battery = runCatching {
                ctx.getSystemService(PowerManager::class.java).isIgnoringBatteryOptimizations(ctx.packageName)
            }.getOrDefault(true)
            return SystemStatus(notif, channel, exact, battery)
        }
    }
}

/** Lê o estado de novo sempre que o usuário volta para o app (ex.: depois de permitir algo). */
@Composable
fun rememberSystemStatus(): SystemStatus {
    val ctx = LocalContext.current
    var tick by remember { mutableIntStateOf(0) }
    val owner = LocalLifecycleOwner.current
    DisposableEffect(owner) {
        val obs = LifecycleEventObserver { _, e -> if (e == Lifecycle.Event.ON_RESUME) tick++ }
        owner.lifecycle.addObserver(obs)
        onDispose { owner.lifecycle.removeObserver(obs) }
    }
    return remember(tick) { SystemStatus.read(ctx) }
}

/** Abre a tela do Android que resolve cada permissão. */
object SystemFix {
    fun exactAlarms(ctx: Context) = start(ctx) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S)
            Intent(AndroidSettings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM, Uri.parse("package:${ctx.packageName}"))
        else null
    }

    /**
     * Abre a página do app nas configurações do Android, onde fica "Bateria → Sem restrições"
     * (o pedido direto exigiria uma permissão que a Play Store restringe).
     */
    fun battery(ctx: Context) {
        val details = Intent(AndroidSettings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:${ctx.packageName}"))
        if (!tryStart(ctx, details)) tryStart(ctx, Intent(AndroidSettings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS))
    }

    fun notificationSettings(ctx: Context) = start(ctx) {
        Intent(AndroidSettings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(AndroidSettings.EXTRA_APP_PACKAGE, ctx.packageName)
    }

    fun reminderChannel(ctx: Context) = start(ctx) {
        Intent(AndroidSettings.ACTION_CHANNEL_NOTIFICATION_SETTINGS)
            .putExtra(AndroidSettings.EXTRA_APP_PACKAGE, ctx.packageName)
            .putExtra(AndroidSettings.EXTRA_CHANNEL_ID, Notifications.CH_REMINDER)
    }

    fun appPasswords(ctx: Context) = start(ctx) { Intent(Intent.ACTION_VIEW, Uri.parse("https://myaccount.google.com/apppasswords")) }

    private fun start(ctx: Context, build: () -> Intent?) { build()?.let { tryStart(ctx, it) } }

    private fun tryStart(ctx: Context, i: Intent): Boolean =
        runCatching { ctx.startActivity(i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)); true }.getOrDefault(false)
}
