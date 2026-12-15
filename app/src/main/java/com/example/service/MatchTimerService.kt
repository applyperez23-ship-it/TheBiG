package com.example.service

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.IBinder
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import androidx.core.app.NotificationCompat
import com.example.MainActivity
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

data class LiveTimerState(
    val matchId: Long = 0,
    val homeTeamName: String = "",
    val awayTeamName: String = "",
    val elapsedSeconds: Int = 0, // Total match seconds across periods
    val totalDurationMinutes: Int = 20,
    val isRunning: Boolean = false,
    val currentPeriod: String = "1er Tiempo", // "1er Tiempo", "Descanso", "2do Tiempo", "Finalizado"
    val addedTimeSeconds: Int = 0, // Configured stoppage time for the active period
    val addedTimeRemainingSeconds: Int = 0, // Countdown during stoppage time
    val isInAddedTime: Boolean = false,
    val periodEndSignalId: Long = 0L, // Incremented on period / added-time end for vibration + UI alert
    val periodAlertMessage: String? = null
) {
    val halfTimeSeconds: Int
        get() = ((totalDurationMinutes.coerceAtLeast(2) * 60) / 2).coerceAtLeast(60)

    val periodTotalSeconds: Int
        get() = halfTimeSeconds

    val periodElapsedSeconds: Int
        get() = when (currentPeriod) {
            "2do Tiempo" -> (elapsedSeconds - halfTimeSeconds).coerceIn(0, halfTimeSeconds)
            "Descanso" -> halfTimeSeconds
            "Finalizado" -> halfTimeSeconds
            else -> elapsedSeconds.coerceIn(0, halfTimeSeconds)
        }

    val periodRemainingSeconds: Int
        get() = (periodTotalSeconds - periodElapsedSeconds).coerceAtLeast(0)

    val formattedPeriodElapsed: String
        get() = "%02d:%02d".format(periodElapsedSeconds / 60, periodElapsedSeconds % 60)

    val formattedPeriodTotal: String
        get() = "%02d:%02d".format(periodTotalSeconds / 60, periodTotalSeconds % 60)

    val formattedPeriodRemaining: String
        get() = "%02d:%02d".format(periodRemainingSeconds / 60, periodRemainingSeconds % 60)

    val formattedAddedTimeTotal: String
        get() = "+${addedTimeSeconds / 60}'"

    val formattedAddedTimeRemaining: String
        get() = "%02d:%02d".format(addedTimeRemainingSeconds / 60, addedTimeRemainingSeconds % 60)

    val primaryClockDisplay: String
        get() = "$formattedPeriodElapsed / $formattedPeriodTotal"

    val remainingClockDisplay: String
        get() = if (isInAddedTime && addedTimeRemainingSeconds > 0) {
            "Añadido: $formattedAddedTimeRemaining"
        } else {
            "Restan $formattedPeriodRemaining"
        }

    val fullClockDisplay: String
        get() = if (isInAddedTime && addedTimeRemainingSeconds > 0) {
            "$primaryClockDisplay (+$formattedAddedTimeRemaining)"
        } else {
            "$primaryClockDisplay • $remainingClockDisplay"
        }
}

class MatchTimerService : Service() {

    private val scope = CoroutineScope(Dispatchers.Default + Job())
    private var timerJob: Job? = null
    private val notificationManager by lazy { getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        createNotificationChannel()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val action = intent?.action ?: return START_NOT_STICKY

        when (action) {
            ACTION_START -> {
                val matchId = intent.getLongExtra(EXTRA_MATCH_ID, 0)
                val home = intent.getStringExtra(EXTRA_HOME_NAME) ?: ""
                val away = intent.getStringExtra(EXTRA_AWAY_NAME) ?: ""
                val duration = intent.getIntExtra(EXTRA_DURATION, 20).coerceAtLeast(2)
                val elapsed = intent.getIntExtra(EXTRA_ELAPSED, 0).coerceAtLeast(0)
                val halfTime = (duration * 60) / 2
                val savedPeriod = intent.getStringExtra(EXTRA_PERIOD)
                val period = when {
                    elapsed >= duration * 60 -> "Finalizado"
                    savedPeriod == "SECOND_HALF" || elapsed > halfTime -> "2do Tiempo"
                    savedPeriod == "HALF_TIME" || elapsed == halfTime -> "Descanso"
                    else -> "1er Tiempo"
                }

                _timerState.value = LiveTimerState(
                    matchId = matchId,
                    homeTeamName = home,
                    awayTeamName = away,
                    totalDurationMinutes = duration,
                    elapsedSeconds = elapsed,
                    isRunning = period != "Descanso" && period != "Finalizado",
                    currentPeriod = period,
                    addedTimeSeconds = 0,
                    addedTimeRemainingSeconds = 0,
                    isInAddedTime = false,
                    periodAlertMessage = null
                )
                startForeground(NOTIFICATION_ID, buildNotification(_timerState.value))
                if (_timerState.value.isRunning) {
                    startTimer()
                }
            }
            ACTION_PAUSE -> {
                pauseTimer()
            }
            ACTION_RESUME -> {
                resumeTimer()
            }
            ACTION_START_SECOND_HALF -> {
                val current = _timerState.value
                val halfTime = current.halfTimeSeconds
                _timerState.value = current.copy(
                    elapsedSeconds = halfTime,
                    currentPeriod = "2do Tiempo",
                    isRunning = true,
                    addedTimeSeconds = 0,
                    addedTimeRemainingSeconds = 0,
                    isInAddedTime = false,
                    periodAlertMessage = null
                )
                notificationManager.notify(NOTIFICATION_ID, buildNotification(_timerState.value))
                startTimer()
            }
            ACTION_ADD_TIME -> {
                val secondsDelta = intent.getIntExtra(EXTRA_SECONDS_TO_ADD, 60)
                val current = _timerState.value
                val newAddedTotal = (current.addedTimeSeconds + secondsDelta).coerceAtLeast(0)
                val newAddedRemaining = if (current.isInAddedTime) {
                    (current.addedTimeRemainingSeconds + secondsDelta).coerceAtLeast(0)
                } else {
                    newAddedTotal
                }
                _timerState.value = current.copy(
                    addedTimeSeconds = newAddedTotal,
                    addedTimeRemainingSeconds = newAddedRemaining,
                    periodAlertMessage = null
                )
                notificationManager.notify(NOTIFICATION_ID, buildNotification(_timerState.value))
            }
            ACTION_DISMISS_ALERT -> {
                _timerState.value = _timerState.value.copy(periodAlertMessage = null)
            }
            ACTION_STOP -> {
                stopTimer()
                stopForeground(STOP_FOREGROUND_REMOVE)
                stopSelf()
            }
        }

        return START_NOT_STICKY
    }

    private fun startTimer() {
        timerJob?.cancel()
        timerJob = scope.launch {
            while (_timerState.value.isRunning) {
                delay(1000)
                val current = _timerState.value
                if (!current.isRunning) break

                val halfTime = current.halfTimeSeconds
                val fullTime = halfTime * 2

                if (current.isInAddedTime) {
                    val nextAddedRem = (current.addedTimeRemainingSeconds - 1).coerceAtLeast(0)
                    if (nextAddedRem <= 0) {
                        vibratePeriodEnd()
                        val nextPeriod = if (current.currentPeriod == "1er Tiempo") "Descanso" else "Finalizado"
                        val msg = if (nextPeriod == "Descanso") {
                            "Fin del 1er Tiempo (+${current.addedTimeSeconds / 60}' añadido completado)"
                        } else {
                            "Fin del Partido (+${current.addedTimeSeconds / 60}' añadido completado)"
                        }
                        _timerState.value = current.copy(
                            isRunning = false,
                            isInAddedTime = false,
                            addedTimeRemainingSeconds = 0,
                            addedTimeSeconds = 0,
                            currentPeriod = nextPeriod,
                            periodEndSignalId = System.currentTimeMillis(),
                            periodAlertMessage = msg
                        )
                        notificationManager.notify(NOTIFICATION_ID, buildNotification(_timerState.value))
                        break
                    } else {
                        _timerState.value = current.copy(addedTimeRemainingSeconds = nextAddedRem)
                        notificationManager.notify(NOTIFICATION_ID, buildNotification(_timerState.value))
                    }
                    continue
                }

                val newElapsed = current.elapsedSeconds + 1

                // End of 1st Half regulation time
                if (current.currentPeriod == "1er Tiempo" && newElapsed >= halfTime) {
                    vibratePeriodEnd()
                    if (current.addedTimeSeconds > 0) {
                        _timerState.value = current.copy(
                            elapsedSeconds = halfTime,
                            isInAddedTime = true,
                            addedTimeRemainingSeconds = current.addedTimeSeconds,
                            periodEndSignalId = System.currentTimeMillis(),
                            periodAlertMessage = "Tiempo reglamentario del 1er Tiempo cumplido • Corriendo +${current.addedTimeSeconds / 60}' añadido"
                        )
                        notificationManager.notify(NOTIFICATION_ID, buildNotification(_timerState.value))
                    } else {
                        _timerState.value = current.copy(
                            elapsedSeconds = halfTime,
                            currentPeriod = "Descanso",
                            isRunning = false,
                            periodEndSignalId = System.currentTimeMillis(),
                            periodAlertMessage = "¡Fin del 1er Tiempo! Pulsa 'Iniciar 2do Tiempo' cuando estés listo."
                        )
                        notificationManager.notify(NOTIFICATION_ID, buildNotification(_timerState.value))
                        break
                    }
                    continue
                }

                // End of 2nd Half regulation time
                if (current.currentPeriod == "2do Tiempo" && newElapsed >= fullTime) {
                    vibratePeriodEnd()
                    if (current.addedTimeSeconds > 0) {
                        _timerState.value = current.copy(
                            elapsedSeconds = fullTime,
                            isInAddedTime = true,
                            addedTimeRemainingSeconds = current.addedTimeSeconds,
                            periodEndSignalId = System.currentTimeMillis(),
                            periodAlertMessage = "Tiempo reglamentario del 2do Tiempo cumplido • Corriendo +${current.addedTimeSeconds / 60}' añadido"
                        )
                        notificationManager.notify(NOTIFICATION_ID, buildNotification(_timerState.value))
                    } else {
                        _timerState.value = current.copy(
                            elapsedSeconds = fullTime,
                            currentPeriod = "Finalizado",
                            isRunning = false,
                            periodEndSignalId = System.currentTimeMillis(),
                            periodAlertMessage = "¡Tiempo reglamentario finalizado!"
                        )
                        notificationManager.notify(NOTIFICATION_ID, buildNotification(_timerState.value))
                        break
                    }
                    continue
                }

                _timerState.value = current.copy(elapsedSeconds = newElapsed)
                notificationManager.notify(NOTIFICATION_ID, buildNotification(_timerState.value))
            }
        }
    }

    private fun vibratePeriodEnd() {
        try {
            val vibrator = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                val vm = getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as? VibratorManager
                vm?.defaultVibrator
            } else {
                @Suppress("DEPRECATION")
                getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
            }
            if (vibrator != null && vibrator.hasVibrator()) {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                    val pattern = longArrayOf(0, 300, 150, 300, 150, 450)
                    vibrator.vibrate(VibrationEffect.createWaveform(pattern, -1))
                } else {
                    @Suppress("DEPRECATION")
                    vibrator.vibrate(longArrayOf(0, 300, 150, 300), -1)
                }
            }
        } catch (_: Exception) {
        }
    }

    private fun pauseTimer() {
        timerJob?.cancel()
        _timerState.value = _timerState.value.copy(isRunning = false)
        notificationManager.notify(NOTIFICATION_ID, buildNotification(_timerState.value))
    }

    private fun resumeTimer() {
        val current = _timerState.value
        val period = if (current.currentPeriod == "Descanso") "2do Tiempo" else current.currentPeriod
        _timerState.value = current.copy(
            isRunning = period != "Finalizado",
            currentPeriod = period,
            periodAlertMessage = null
        )
        notificationManager.notify(NOTIFICATION_ID, buildNotification(_timerState.value))
        if (_timerState.value.isRunning) startTimer()
    }

    private fun stopTimer() {
        timerJob?.cancel()
        _timerState.value = _timerState.value.copy(isRunning = false)
    }

    private fun createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                CHANNEL_ID,
                "TheBiG Cronómetro de Partido",
                NotificationManager.IMPORTANCE_LOW
            ).apply {
                description = "Cronómetro oficial de partido en vivo de TheBiG"
            }
            notificationManager.createNotificationChannel(channel)
        }
    }

    private fun buildNotification(state: LiveTimerState): Notification {
        val title = "${state.homeTeamName} vs ${state.awayTeamName}"
        val content = "${state.fullClockDisplay} • ${state.currentPeriod}"

        val openIntent = Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
            putExtra(MatchNotificationScheduler.EXTRA_MATCH_ID, state.matchId)
        }
        val contentPendingIntent = PendingIntent.getActivity(
            this,
            state.matchId.toInt().coerceAtLeast(1),
            openIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val builder = NotificationCompat.Builder(this, CHANNEL_ID)
            .setContentTitle(title)
            .setContentText(content)
            .setSmallIcon(android.R.drawable.ic_media_play)
            .setContentIntent(contentPendingIntent)
            .setOngoing(state.isRunning)
            .setSilent(true)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setCategory(NotificationCompat.CATEGORY_STATUS)
            .setOnlyAlertOnce(true)

        if (state.currentPeriod != "Finalizado" && state.currentPeriod != "Descanso") {
            val toggleAction = if (state.isRunning) ACTION_PAUSE else ACTION_RESUME
            val toggleLabel = if (state.isRunning) "Pausar" else "Reanudar"
            val toggleIcon = if (state.isRunning) android.R.drawable.ic_media_pause else android.R.drawable.ic_media_play
            val actionIntent = Intent(this, MatchTimerService::class.java).apply { action = toggleAction }
            val actionPendingIntent = PendingIntent.getService(
                this,
                if (state.isRunning) 201 else 202,
                actionIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            builder.addAction(toggleIcon, toggleLabel, actionPendingIntent)
        } else if (state.currentPeriod == "Descanso") {
            val secondHalfIntent = Intent(this, MatchTimerService::class.java).apply {
                action = ACTION_START_SECOND_HALF
            }
            val secondHalfPendingIntent = PendingIntent.getService(
                this,
                203,
                secondHalfIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            builder.addAction(android.R.drawable.ic_media_play, "2do Tiempo", secondHalfPendingIntent)
        }

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            builder.setForegroundServiceBehavior(NotificationCompat.FOREGROUND_SERVICE_IMMEDIATE)
        }

        return builder.build()
    }

    companion object {
        const val CHANNEL_ID = "thebig_match_timer_channel"
        const val NOTIFICATION_ID = 1001

        const val ACTION_START = "com.example.service.ACTION_START"
        const val ACTION_PAUSE = "com.example.service.ACTION_PAUSE"
        const val ACTION_RESUME = "com.example.service.ACTION_RESUME"
        const val ACTION_START_SECOND_HALF = "com.example.service.ACTION_START_SECOND_HALF"
        const val ACTION_ADD_TIME = "com.example.service.ACTION_ADD_TIME"
        const val ACTION_DISMISS_ALERT = "com.example.service.ACTION_DISMISS_ALERT"
        const val ACTION_STOP = "com.example.service.ACTION_STOP"

        const val EXTRA_MATCH_ID = "extra_match_id"
        const val EXTRA_HOME_NAME = "extra_home_name"
        const val EXTRA_AWAY_NAME = "extra_away_name"
        const val EXTRA_DURATION = "extra_duration"
        const val EXTRA_ELAPSED = "extra_elapsed"
        const val EXTRA_PERIOD = "extra_period"
        const val EXTRA_SECONDS_TO_ADD = "extra_seconds_to_add"

        private val _timerState = MutableStateFlow(LiveTimerState())
        val timerState: StateFlow<LiveTimerState> = _timerState.asStateFlow()
    }
}
