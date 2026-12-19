package com.example.service

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import androidx.core.app.NotificationCompat
import com.example.MainActivity
import com.example.data.local.entity.Match
import com.example.data.local.entity.Team

object MatchNotificationScheduler {

    const val CHANNEL_ID = "thebig_match_reminders"
    const val EXTRA_MATCH_ID = "thebig_extra_match_id"

    fun createNotificationChannel(context: Context) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                CHANNEL_ID,
                "Recordatorios de Partidos TheBiG",
                NotificationManager.IMPORTANCE_HIGH
            ).apply {
                description = "Avisos 1 hora antes del inicio de los partidos oficiales"
                enableVibration(true)
            }
            val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            manager.createNotificationChannel(channel)
        }
    }

    /**
     * Posts a notification for an upcoming match that opens MatchLiveSheetScreen via MainActivity.
     */
    fun showMatchReminder(
        context: Context,
        match: Match,
        homeTeam: Team?,
        awayTeam: Team?,
        tournamentName: String = "Torneo TheBiG"
    ) {
        createNotificationChannel(context)

        val intent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
            putExtra(EXTRA_MATCH_ID, match.id)
        }

        val pendingIntent = PendingIntent.getActivity(
            context,
            match.id.toInt(),
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val homeName = homeTeam?.name ?: "Local"
        val awayName = awayTeam?.name ?: "Visitante"

        val notification = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.ic_dialog_info)
            .setContentTitle("Próximo Partido en 1 Hora - $tournamentName")
            .setContentText("$homeName vs $awayName • ${match.roundName}")
            .setStyle(NotificationCompat.BigTextStyle().bigText("El encuentro entre $homeName y $awayName (${match.roundName}) está programado para comenzar en 1 hora. Toca aquí para abrir el acta arbitral en vivo."))
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setAutoCancel(true)
            .setContentIntent(pendingIntent)
            .build()

        val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        manager.notify(match.id.toInt() + 1000, notification)
    }

    const val EXTRA_TITLE = "thebig_reminder_title"
    const val EXTRA_HOME = "thebig_reminder_home"
    const val EXTRA_AWAY = "thebig_reminder_away"
    const val EXTRA_ROUND = "thebig_reminder_round"

    /**
     * Schedules a pre-match reminder (default 60 min before kickoff) using Play-Policy safe
     * `AlarmManager.setAndAllowWhileIdle` (no restricted SCHEDULE_EXACT_ALARM needed).
     */
    fun scheduleMatchReminder(
        context: Context,
        match: Match,
        homeTeamName: String,
        awayTeamName: String,
        tournamentName: String,
        minutesBefore: Int = 60
    ) {
        val triggerAt = match.scheduledTimestamp - (minutesBefore * 60_000L)
        if (triggerAt <= System.currentTimeMillis() + 5_000L) return

        createNotificationChannel(context)
        val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as? android.app.AlarmManager ?: return
        val intent = Intent(context, MatchReminderReceiver::class.java).apply {
            putExtra(EXTRA_MATCH_ID, match.id)
            putExtra(EXTRA_TITLE, tournamentName)
            putExtra(EXTRA_HOME, homeTeamName)
            putExtra(EXTRA_AWAY, awayTeamName)
            putExtra(EXTRA_ROUND, match.roundName)
        }
        val pi = PendingIntent.getBroadcast(
            context,
            (match.id.toInt() + 5000),
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        try {
            alarmManager.setAndAllowWhileIdle(android.app.AlarmManager.RTC_WAKEUP, triggerAt, pi)
        } catch (_: Exception) {
            alarmManager.set(android.app.AlarmManager.RTC_WAKEUP, triggerAt, pi)
        }
    }

    fun cancelMatchReminder(context: Context, matchId: Long) {
        val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as? android.app.AlarmManager ?: return
        val intent = Intent(context, MatchReminderReceiver::class.java)
        val pi = PendingIntent.getBroadcast(
            context,
            (matchId.toInt() + 5000),
            intent,
            PendingIntent.FLAG_NO_CREATE or PendingIntent.FLAG_IMMUTABLE
        ) ?: return
        alarmManager.cancel(pi)
    }
}

class MatchReminderReceiver : android.content.BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val matchId = intent.getLongExtra(MatchNotificationScheduler.EXTRA_MATCH_ID, -1L)
        if (matchId <= 0L) return
        val tournamentName = intent.getStringExtra(MatchNotificationScheduler.EXTRA_TITLE) ?: "Torneo TheBiG"
        val home = intent.getStringExtra(MatchNotificationScheduler.EXTRA_HOME) ?: "Local"
        val away = intent.getStringExtra(MatchNotificationScheduler.EXTRA_AWAY) ?: "Visitante"
        val round = intent.getStringExtra(MatchNotificationScheduler.EXTRA_ROUND) ?: "Partido"

        MatchNotificationScheduler.createNotificationChannel(context)
        val openIntent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
            putExtra(MatchNotificationScheduler.EXTRA_MATCH_ID, matchId)
        }
        val pendingIntent = PendingIntent.getActivity(
            context,
            matchId.toInt(),
            openIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val notif = NotificationCompat.Builder(context, MatchNotificationScheduler.CHANNEL_ID)
            .setSmallIcon(android.R.drawable.ic_dialog_info)
            .setContentTitle("Próximo Partido — $tournamentName")
            .setContentText("$home vs $away • $round")
            .setStyle(NotificationCompat.BigTextStyle().bigText("$home vs $away ($round) inicia pronto. Toca para abrir el acta en vivo."))
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setAutoCancel(true)
            .setContentIntent(pendingIntent)
            .build()
        val mgr = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        mgr.notify(matchId.toInt() + 1000, notif)
    }
}
