package br.com.nossacasa

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import android.Manifest
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.util.Calendar

internal object AgendaReminderNotifications {
    private const val EXTRA_TITLE = "agenda_reminder_title"
    private const val EXTRA_ID = "agenda_reminder_id"
    private const val EXTRA_DATE = "agenda_reminder_date"
    private const val EXTRA_RECURRENCE = "agenda_reminder_recurrence"
    private const val EXTRA_TIME = "agenda_reminder_time"
    private const val EXTRA_OFFSET = "agenda_reminder_offset"
    private const val EXTRA_WEEKDAYS = "agenda_reminder_weekdays"
    private const val SCHEDULE_PREFS = "nossa_casa_agenda_alarm_signatures"
    private val BRAZIL_ZONE = ZoneId.of("America/Sao_Paulo")

    fun schedule(context: Context, id: String, title: String, date: String, time: String, recurrence: String = "none", minutesBefore: Int = 60, customRecurrence: String? = null) {
        var day = runCatching { LocalDate.parse(date) }.getOrNull() ?: return
        val eventTime = runCatching { LocalTime.parse(time) }.getOrNull() ?: return
        val today = LocalDate.now(BRAZIL_ZONE)
        if (recurrence == "daily") while (day < today) day = day.plusDays(1)
        val weekdays = customRecurrence?.takeIf { it.startsWith("days:") }
            ?.removePrefix("days:")?.split(",")?.mapNotNull { it.toIntOrNull()?.takeIf { value -> value in 1..7 } }?.toSet().orEmpty()
        if (recurrence == "weekly" && weekdays.isNotEmpty()) {
            if (day < today) day = today
            while (day.dayOfWeek.value !in weekdays) day = day.plusDays(1)
        } else if (recurrence == "weekly") while (day < today) day = day.plusWeeks(1)
        if (recurrence == "monthly") while (day < today) day = day.plusMonths(1)
        if (recurrence == "none" && day < today) return

        var trigger = day.atTime(eventTime).minusMinutes(minutesBefore.toLong())
            .atZone(BRAZIL_ZONE).toInstant().toEpochMilli()
        val now = System.currentTimeMillis()
        if (trigger <= now) {
            if (recurrence == "daily") day = day.plusDays(1)
            else if (recurrence == "weekly" && weekdays.isNotEmpty()) {
                day = day.plusDays(1)
                while (day.dayOfWeek.value !in weekdays) day = day.plusDays(1)
            } else if (recurrence == "weekly") day = day.plusWeeks(1)
            else if (recurrence == "monthly") day = day.plusMonths(1)
            else return
            trigger = day.atTime(eventTime).minusMinutes(minutesBefore.toLong())
                .atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()
        }

        val intent = Intent(context, NossaCasaAgendaReminderReceiver::class.java).apply {
            putExtra(EXTRA_TITLE, title)
            putExtra(EXTRA_ID, id)
            putExtra(EXTRA_DATE, day.toString())
            putExtra(EXTRA_RECURRENCE, recurrence)
            putExtra(EXTRA_TIME, eventTime.toString())
            putExtra(EXTRA_OFFSET, minutesBefore)
            putExtra(EXTRA_WEEKDAYS, weekdays.sorted().joinToString(","))
        }
        val signature = "$title|$day|$eventTime|$recurrence|$minutesBefore|" + weekdays.sorted().joinToString(",")
        val prefs = context.getSharedPreferences(SCHEDULE_PREFS, Context.MODE_PRIVATE)
        val existing = PendingIntent.getBroadcast(
            context,
            id.hashCode(),
            intent,
            PendingIntent.FLAG_NO_CREATE or PendingIntent.FLAG_IMMUTABLE
        )
        if (existing != null && prefs.getString(id, null) == signature) return
        if (existing != null) {
            (context.getSystemService(Context.ALARM_SERVICE) as AlarmManager).cancel(existing)
            existing.cancel()
        }
        val pending = PendingIntent.getBroadcast(
            context,
            id.hashCode(),
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val alarm = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        alarm.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, trigger, pending)
        prefs.edit().putString(id, signature).apply()
    }

    fun cancel(context: Context, id: String) {
        val intent = Intent(context, NossaCasaAgendaReminderReceiver::class.java)
        val pending = PendingIntent.getBroadcast(
            context,
            id.hashCode(),
            intent,
            PendingIntent.FLAG_NO_CREATE or PendingIntent.FLAG_IMMUTABLE
        )
        if (pending != null) {
            (context.getSystemService(Context.ALARM_SERVICE) as AlarmManager).cancel(pending)
            pending.cancel()
        }
        context.getSharedPreferences(SCHEDULE_PREFS, Context.MODE_PRIVATE).edit().remove(id).apply()
    }

    internal fun show(context: Context, id: String, title: String, date: String, time: String) {
        if (Build.VERSION.SDK_INT >= 33 &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) return
        PushNotifications.createChannel(context)
        val openApp = Intent(context, MainActivity::class.java)
        val contentIntent = PendingIntent.getActivity(
            context,
            id.hashCode(),
            openApp,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val formattedDate = runCatching {
            LocalDate.parse(date).format(java.time.format.DateTimeFormatter.ofPattern("dd/MM/yyyy"))
        }.getOrDefault(date)
        val formattedTime = runCatching {
            LocalTime.parse(time).format(java.time.format.DateTimeFormatter.ofPattern("HH:mm"))
        }.getOrDefault(time)
        val notification = NotificationCompat.Builder(context, PushNotifications.CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_notification_nossa_casa)
            .setContentTitle("Lembrete • Nossa Casa")
            .setContentText("$title • $formattedDate às $formattedTime")
            .setStyle(NotificationCompat.BigTextStyle().bigText("$title\\n$formattedDate às $formattedTime"))
            .setContentIntent(contentIntent)
            .setAutoCancel(true)
            .setPriority(NotificationCompat.PRIORITY_DEFAULT)
            .build()
        NotificationManagerCompat.from(context).notify(id.hashCode(), notification)
    }

    internal const val titleExtra = EXTRA_TITLE
    internal const val idExtra = EXTRA_ID
    internal const val dateExtra = EXTRA_DATE
    internal const val recurrenceExtra = EXTRA_RECURRENCE
    internal const val timeExtra = EXTRA_TIME
    internal const val offsetExtra = EXTRA_OFFSET
    internal const val weekdaysExtra = EXTRA_WEEKDAYS
}

class NossaCasaAgendaReminderReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val title = intent.getStringExtra(AgendaReminderNotifications.titleExtra) ?: return
        val id = intent.getStringExtra(AgendaReminderNotifications.idExtra) ?: return
        AgendaReminderNotifications.cancel(context, id)
        val recurrence = intent.getStringExtra(AgendaReminderNotifications.recurrenceExtra) ?: "none"
        val time = intent.getStringExtra(AgendaReminderNotifications.timeExtra) ?: return
        val offset = intent.getIntExtra(AgendaReminderNotifications.offsetExtra, 60)
        val date = intent.getStringExtra(AgendaReminderNotifications.dateExtra) ?: return
        AgendaReminderNotifications.show(context, id, title, date, time)
        val currentDate = runCatching { LocalDate.parse(date) }.getOrNull() ?: return
        val weekdays = intent.getStringExtra(AgendaReminderNotifications.weekdaysExtra)
            ?.split(",")?.mapNotNull { it.toIntOrNull() }?.toSet().orEmpty()
        val nextDate = when (recurrence) {
            "daily" -> currentDate.plusDays(1)
            "weekly" -> if (weekdays.isNotEmpty()) {
                var next = currentDate.plusDays(1)
                while (next.dayOfWeek.value !in weekdays) next = next.plusDays(1)
                next
            } else currentDate.plusWeeks(1)
            "monthly" -> currentDate.plusMonths(1)
            else -> null
        }
        if (nextDate != null) AgendaReminderNotifications.schedule(context, id, title, nextDate.toString(), time, recurrence, offset, if (weekdays.isNotEmpty()) "days:" + weekdays.sorted().joinToString(",") else null)
    }
}
