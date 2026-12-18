package app.pontocerto.scheduling

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.media.AudioAttributes
import android.media.RingtoneManager
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import app.pontocerto.MainActivity
import app.pontocerto.R

object Notifications {
    const val CH_REMINDER = "lembretes"
    const val CH_DETECTED = "batidas"
    const val CH_ALERT = "alertas"

    const val ID_DETECTED = 2000
    const val ID_CONSENT = 3000
    const val ID_ALERT = 4000

    fun createChannels(context: Context) {
        val nm = context.getSystemService(NotificationManager::class.java)
        val alarmSound = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM)
        val attrs = AudioAttributes.Builder()
            .setUsage(AudioAttributes.USAGE_ALARM)
            .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
            .build()
        nm.createNotificationChannels(
            listOf(
                NotificationChannel(CH_REMINDER, "Lembretes de ponto", NotificationManager.IMPORTANCE_HIGH).apply {
                    description = "Avisa antes de cada horário de batida"
                    enableVibration(true)
                    vibrationPattern = longArrayOf(0, 400, 200, 400, 200, 600)
                    setSound(alarmSound, attrs)
                },
                NotificationChannel(CH_DETECTED, "Batidas detectadas", NotificationManager.IMPORTANCE_DEFAULT).apply {
                    description = "Confirma quando um comprovante é encontrado no e-mail"
                },
                NotificationChannel(CH_ALERT, "Alertas da jornada", NotificationManager.IMPORTANCE_HIGH).apply {
                    description = "Atrasos, horas extras e problemas de conexão"
                },
            )
        )
    }

    private fun openApp(context: Context): PendingIntent = PendingIntent.getActivity(
        context, 0,
        Intent(context, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP),
        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
    )

    private fun syncNowAction(context: Context): NotificationCompat.Action {
        val pi = PendingIntent.getBroadcast(
            context, 99,
            Intent(context, AlarmReceiver::class.java).setAction(AlarmReceiver.ACTION_SYNC_NOW),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        return NotificationCompat.Action(0, "Buscar batida agora", pi)
    }

    fun show(
        context: Context,
        id: Int,
        channel: String,
        title: String,
        text: String,
        withSyncAction: Boolean = false,
        contentIntent: PendingIntent? = null,
    ) {
        if (ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED &&
            android.os.Build.VERSION.SDK_INT >= 33
        ) return
        val b = NotificationCompat.Builder(context, channel)
            .setSmallIcon(R.drawable.ic_stat_ponto)
            .setContentTitle(title)
            .setContentText(text)
            .setStyle(NotificationCompat.BigTextStyle().bigText(text))
            .setAutoCancel(true)
            .setContentIntent(contentIntent ?: openApp(context))
            .setCategory(if (channel == CH_REMINDER) NotificationCompat.CATEGORY_REMINDER else NotificationCompat.CATEGORY_STATUS)
            .setPriority(if (channel == CH_DETECTED) NotificationCompat.PRIORITY_DEFAULT else NotificationCompat.PRIORITY_HIGH)
            .setColor(0xFF22E1FF.toInt())
        if (withSyncAction) b.addAction(syncNowAction(context))
        NotificationManagerCompat.from(context).notify(id, b.build())
    }
}
