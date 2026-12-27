package com.sonora.player.player

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.Build
import androidx.datastore.preferences.core.stringPreferencesKey
import com.sonora.player.domain.nextAlarmTime
import com.sonora.player.preferences
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

object AlarmScheduler {
    const val ACTION_TRIGGER = "com.sonora.player.action.TRIGGER_ALARM"
    const val ACTION_RESCHEDULE = "com.sonora.player.action.RESCHEDULE_ALARM"

    const val KEY_ENABLED = "alarmEnabled"
    const val KEY_HOUR = "alarmHour"
    const val KEY_MINUTE = "alarmMinute"
    const val KEY_RAMP = "alarmRamp"

    private const val REQUEST_CODE = 4201

    fun canScheduleExact(context: Context): Boolean {
        if (Build.VERSION.SDK_INT < 31) return true
        val manager = context.getSystemService(AlarmManager::class.java) ?: return false
        return runCatching { manager.canScheduleExactAlarms() }.getOrDefault(false)
    }

    private fun pendingIntent(
        context: Context,
        hour: Int = 0,
        minute: Int = 0,
        rampSeconds: Int = 60,
    ): PendingIntent =
        PendingIntent.getBroadcast(
            context,
            REQUEST_CODE,
            Intent(context, AlarmReceiver::class.java)
                .setAction(ACTION_TRIGGER)
                .putExtra(KEY_HOUR, hour)
                .putExtra(KEY_MINUTE, minute)
                .putExtra(KEY_RAMP, rampSeconds),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

    fun schedule(
        context: Context,
        hour: Int,
        minute: Int,
        rampSeconds: Int,
        after: Long = System.currentTimeMillis(),
    ): Long {
        val manager = context.getSystemService(AlarmManager::class.java) ?: return 0L
        val safeHour = hour.coerceIn(0, 23)
        val safeMinute = minute.coerceIn(0, 59)
        val safeRamp = rampSeconds.coerceIn(5, 600)
        val triggerAt = nextAlarmTime(safeHour, safeMinute, after)
        val operation = pendingIntent(context, safeHour, safeMinute, safeRamp)
        try {
            if (canScheduleExact(context))
                manager.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAt, operation)
            else manager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAt, operation)
        } catch (_: SecurityException) {
            manager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAt, operation)
        }
        return triggerAt
    }

    fun cancel(context: Context) {
        val manager = context.getSystemService(AlarmManager::class.java) ?: return
        manager.cancel(pendingIntent(context))
    }

    suspend fun rescheduleFromPreferences(context: Context) {
        val prefs = context.preferences.data.first()
        val enabled = prefs[stringPreferencesKey(KEY_ENABLED)] == "true"
        if (!enabled) return
        val hour = prefs[stringPreferencesKey(KEY_HOUR)]?.toIntOrNull() ?: return
        val minute = prefs[stringPreferencesKey(KEY_MINUTE)]?.toIntOrNull() ?: return
        val ramp = prefs[stringPreferencesKey(KEY_RAMP)]?.toIntOrNull() ?: 60
        schedule(context, hour, minute, ramp)
    }
}

class AlarmReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        when (intent.action) {
            AlarmScheduler.ACTION_TRIGGER -> trigger(context, intent)
            Intent.ACTION_BOOT_COMPLETED,
            Intent.ACTION_MY_PACKAGE_REPLACED,
            AlarmScheduler.ACTION_RESCHEDULE -> reschedule(context)
        }
    }

    private fun trigger(context: Context, intent: Intent) {
        val pending = goAsync()
        CoroutineScope(Dispatchers.IO).launch {
            try {
                val prefs = context.preferences.data.first()
                if (prefs[stringPreferencesKey(AlarmScheduler.KEY_ENABLED)] != "true") return@launch
                val hour =
                    prefs[stringPreferencesKey(AlarmScheduler.KEY_HOUR)]?.toIntOrNull()
                        ?: intent.getIntExtra(AlarmScheduler.KEY_HOUR, 7)
                val minute =
                    prefs[stringPreferencesKey(AlarmScheduler.KEY_MINUTE)]?.toIntOrNull()
                        ?: intent.getIntExtra(AlarmScheduler.KEY_MINUTE, 0)
                val ramp =
                    prefs[stringPreferencesKey(AlarmScheduler.KEY_RAMP)]?.toIntOrNull()
                        ?: intent.getIntExtra(AlarmScheduler.KEY_RAMP, 60)
                val service =
                    Intent(context, PlaybackService::class.java)
                        .setAction(PlaybackService.ACTION_ALARM)
                        .putExtra(PlaybackService.EXTRA_ALARM_RAMP, ramp)
                if (Build.VERSION.SDK_INT >= 26) context.startForegroundService(service)
                else context.startService(service)
                AlarmScheduler.schedule(
                    context,
                    hour,
                    minute,
                    ramp,
                    System.currentTimeMillis() + 60_000L,
                )
            } catch (_: Exception) {
                // The alarm can be retried from settings if the system rejects the service start.
            } finally {
                pending.finish()
            }
        }
    }

    private fun reschedule(context: Context) {
        val pending = goAsync()
        CoroutineScope(Dispatchers.IO).launch {
            try {
                AlarmScheduler.rescheduleFromPreferences(context.applicationContext)
            } catch (_: Exception) {
            } finally {
                pending.finish()
            }
        }
    }
}
