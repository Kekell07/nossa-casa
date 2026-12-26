package br.com.nossacasa

import android.app.AlarmManager
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.Build
import androidx.core.app.NotificationCompat
import java.util.Calendar

internal object CasaNotificationManager {
    private const val CHANNEL_ID = "nossa_casa_daily"
    private const val NOTIFICATION_ID = 19001
    private const val REQUEST_CODE = 19001
    private const val PREFS = "nossa_casa_notifications"
    private const val ENABLED = "daily_reminder_enabled"

    fun initialize(context: Context) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                CHANNEL_ID,
                "Lembretes da casa",
                NotificationManager.IMPORTANCE_DEFAULT
            ).apply {
                description = "Lembretes diários para acompanhar a organização da residência."
            }
            context.getSystemService(NotificationManager::class.java).createNotificationChannel(channel)
            val updates = NotificationChannel(
                "nossa_casa_updates",
                "Atualizações da casa",
                NotificationManager.IMPORTANCE_DEFAULT
            ).apply {
                description = "Avisos de tarefas, agenda, finanças, mensagens e compras."
            }
            context.getSystemService(NotificationManager::class.java).createNotificationChannel(updates)
        }
    }

    fun showRemoteNotification(context: Context, title: String, body: String) {
        if (Build.VERSION.SDK_INT >= 33 &&
            context.checkSelfPermission(android.Manifest.permission.POST_NOTIFICATIONS) != android.content.pm.PackageManager.PERMISSION_GRANTED
        ) return
        val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        val launchIntent = context.packageManager.getLaunchIntentForPackage(context.packageName)
        val contentIntent = launchIntent?.let {
            PendingIntent.getActivity(
                context, (System.currentTimeMillis() % Int.MAX_VALUE).toInt(), it,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
        }
        val notification = NotificationCompat.Builder(context, "nossa_casa_updates")
            .setSmallIcon(R.drawable.ic_nossa_casa)
            .setContentTitle(title.ifBlank { "Nossa Casa" })
            .setContentText(body)
            .setAutoCancel(true)
            .setPriority(NotificationCompat.PRIORITY_DEFAULT)
            .apply { if (contentIntent != null) setContentIntent(contentIntent) }
            .build()
        manager.notify((System.currentTimeMillis() % Int.MAX_VALUE).toInt(), notification)
    }

    fun scheduleDailyReminder(context: Context) {
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        if (!prefs.getBoolean(ENABLED, true)) return
        val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        val intent = Intent(context, CasaReminderReceiver::class.java)
        val pendingIntent = PendingIntent.getBroadcast(
            context, REQUEST_CODE, intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val next = Calendar.getInstance().apply {
            set(Calendar.HOUR_OF_DAY, 19)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
            if (timeInMillis <= System.currentTimeMillis()) add(Calendar.DAY_OF_YEAR, 1)
        }
        alarmManager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, next.timeInMillis, pendingIntent)
    }

    fun showDailyReminder(context: Context) {
        val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        if (Build.VERSION.SDK_INT >= 33 &&
            context.checkSelfPermission(android.Manifest.permission.POST_NOTIFICATIONS) != android.content.pm.PackageManager.PERMISSION_GRANTED
        ) return
        val launchIntent = context.packageManager.getLaunchIntentForPackage(context.packageName)
        val contentIntent = launchIntent?.let {
            PendingIntent.getActivity(
                context, REQUEST_CODE, it,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
        }
        val notification = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_nossa_casa)
            .setContentTitle("Hora de cuidar da Nossa Casa")
            .setContentText("Confira as tarefas, a agenda e o que ainda precisa ser resolvido hoje.")
            .setStyle(NotificationCompat.BigTextStyle().bigText("Confira as tarefas, a agenda, as compras e os compromissos da sua residência. Um pequeno acompanhamento ajuda a manter tudo em ordem."))
            .setPriority(NotificationCompat.PRIORITY_DEFAULT)
            .setAutoCancel(true)
            .apply { if (contentIntent != null) setContentIntent(contentIntent) }
            .build()
        manager.notify(NOTIFICATION_ID, notification)
    }

    fun cancelDailyReminder(context: Context) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putBoolean(ENABLED, false).apply()
        val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        val pendingIntent = PendingIntent.getBroadcast(
            context, REQUEST_CODE, Intent(context, CasaReminderReceiver::class.java),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        alarmManager.cancel(pendingIntent)
    }
}

class CasaReminderReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent?) {
        CasaNotificationManager.initialize(context)
        CasaNotificationManager.showDailyReminder(context)
        CasaNotificationManager.scheduleDailyReminder(context)
    }
}

class CasaBootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent?) {
        if (intent?.action == Intent.ACTION_BOOT_COMPLETED) {
            CasaNotificationManager.initialize(context)
            CasaNotificationManager.scheduleDailyReminder(context)
        }
    }
}
