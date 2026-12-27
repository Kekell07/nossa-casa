package br.com.nossacasa

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.google.firebase.FirebaseApp
import com.google.firebase.messaging.FirebaseMessaging
import com.google.firebase.messaging.FirebaseMessagingService
import com.google.firebase.messaging.RemoteMessage
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

internal object PushNotifications {
    const val CHANNEL_ID = "nossa_casa_updates"

    fun isConfigured(context: Context): Boolean = FirebaseApp.getApps(context).isNotEmpty()

    fun hasPermission(context: Context): Boolean =
        Build.VERSION.SDK_INT < 33 ||
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) ==
            PackageManager.PERMISSION_GRANTED

    suspend fun syncToken(context: Context, repository: NotificationRepository): Boolean {
        if (!hasPermission(context) || FirebaseApp.getApps(context).isEmpty()) return false
        return try {
            val token = suspendCancellableCoroutine { continuation ->
                FirebaseMessaging.getInstance().token.addOnCompleteListener { task ->
                    if (!continuation.isActive) return@addOnCompleteListener
                    if (task.isSuccessful && !task.result.isNullOrBlank()) {
                        continuation.resume(task.result)
                    } else {
                        continuation.resumeWithException(task.exception ?: IllegalStateException("FCM token unavailable"))
                    }
                }
            }
            repository.registerDeviceToken(token)
            context.getSharedPreferences("nossa_casa_push", Context.MODE_PRIVATE)
                .edit().putString("registered_token", token).apply()
            true
        } catch (_: Throwable) {
            false
        }
    }

    fun createChannel(context: Context) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                CHANNEL_ID,
                "Atualizações da casa",
                NotificationManager.IMPORTANCE_DEFAULT
            ).apply {
                description = "Avisos de tarefas, finanças, agenda, hábitos e atividades da casa."
            }
            context.getSystemService(NotificationManager::class.java).createNotificationChannel(channel)
        }
    }
}

class NossaCasaMessagingService : FirebaseMessagingService() {
    override fun onNewToken(token: String) {
        super.onNewToken(token)
        getSharedPreferences("nossa_casa_push", Context.MODE_PRIVATE)
            .edit().putString("pending_token", token).apply()
    }

    override fun onMessageReceived(message: RemoteMessage) {
        super.onMessageReceived(message)
        if (!PushNotifications.hasPermission(this)) return
        PushNotifications.createChannel(this)

        val title = message.notification?.title
            ?: message.data["title"]
            ?: "Nossa Casa"
        val body = message.notification?.body
            ?: message.data["body"]
            ?: "Você tem uma nova atualização da casa."

        val launchIntent = Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP
            message.data["screen"]?.let { putExtra("notification_screen", it) }
            message.data["item_id"]?.let { putExtra("notification_item_id", it) }
        }
        val pendingIntent = PendingIntent.getActivity(
            this,
            (message.messageId ?: System.currentTimeMillis().toString()).hashCode(),
            launchIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val notification = NotificationCompat.Builder(this, PushNotifications.CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_notification_nossa_casa)
            .setContentTitle(title)
            .setContentText(body)
            .setStyle(NotificationCompat.BigTextStyle().bigText(body))
            .setContentIntent(pendingIntent)
            .setAutoCancel(true)
            .setPriority(NotificationCompat.PRIORITY_DEFAULT)
            .build()

        NotificationManagerCompat.from(this).notify(
            (message.messageId ?: System.currentTimeMillis().toString()).hashCode(),
            notification
        )
    }
}
