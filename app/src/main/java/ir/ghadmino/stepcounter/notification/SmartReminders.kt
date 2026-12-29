package ir.ghadmino.stepcounter.notification

import android.app.AlarmManager
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.Build
import androidx.core.app.NotificationCompat
import ir.ghadmino.stepcounter.MainActivity
import ir.ghadmino.stepcounter.R
import ir.ghadmino.stepcounter.profile.ProfileRepository
import ir.ghadmino.stepcounter.step.StepCounterService
import java.util.Calendar

/**
 * Smart local reminders (water + walk). Completely free: on-device
 * AlarmManager + notifications, no server or paid API.
 */
object SmartReminders {
    private const val PREFS = "ghadmino_smart_reminders"
    private const val WATER_REQUEST = 7080
    private const val WALK_REQUEST = 7081
    const val EXTRA_KIND = "kind"
    const val KIND_WATER = "water"
    const val KIND_WALK = "walk"

    fun waterEnabled(c: Context): Boolean =
        c.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getBoolean(KIND_WATER, false)

    fun walkEnabled(c: Context): Boolean =
        c.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getBoolean(KIND_WALK, false)

    fun setWater(c: Context, enabled: Boolean) {
        c.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit().putBoolean(KIND_WATER, enabled).apply()
        if (enabled) schedule(c, KIND_WATER, WATER_REQUEST, 2 * 60 * 60 * 1000L)
        else cancel(c, KIND_WATER, WATER_REQUEST)
    }

    fun setWalk(c: Context, enabled: Boolean) {
        c.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit().putBoolean(KIND_WALK, enabled).apply()
        if (enabled) schedule(c, KIND_WALK, WALK_REQUEST, 90 * 60 * 1000L)
        else cancel(c, KIND_WALK, WALK_REQUEST)
    }

    /** Re-arm after reboot / app update. */
    fun rescheduleAll(c: Context) {
        if (waterEnabled(c)) schedule(c, KIND_WATER, WATER_REQUEST, 2 * 60 * 60 * 1000L)
        if (walkEnabled(c)) schedule(c, KIND_WALK, WALK_REQUEST, 90 * 60 * 1000L)
    }

    private fun pendingIntent(c: Context, kind: String, request: Int): PendingIntent =
        PendingIntent.getBroadcast(
            c, request,
            Intent(c, SmartReminderReceiver::class.java).putExtra(EXTRA_KIND, kind),
            PendingIntent.FLAG_UPDATE_CURRENT or
                if (Build.VERSION.SDK_INT >= 23) PendingIntent.FLAG_IMMUTABLE else 0
        )

    private fun schedule(c: Context, kind: String, request: Int, intervalMs: Long) {
        val alarmManager = c.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        alarmManager.setInexactRepeating(
            AlarmManager.RTC_WAKEUP,
            System.currentTimeMillis() + intervalMs,
            intervalMs,
            pendingIntent(c, kind, request)
        )
    }

    private fun cancel(c: Context, kind: String, request: Int) {
        (c.getSystemService(Context.ALARM_SERVICE) as AlarmManager)
            .cancel(pendingIntent(c, kind, request))
    }
}

class SmartReminderReceiver : BroadcastReceiver() {
    override fun onReceive(c: Context, intent: Intent?) {
        // Quiet hours: no smart reminders at night.
        val hour = Calendar.getInstance().get(Calendar.HOUR_OF_DAY)
        if (hour < 8 || hour >= 22) return

        val kind = intent?.getStringExtra(SmartReminders.EXTRA_KIND) ?: return
        val (title, text) = when (kind) {
            SmartReminders.KIND_WATER -> {
                if (!SmartReminders.waterEnabled(c)) return
                "💧 وقت آب خوردن است" to "یک لیوان آب بنوش تا بدنت سرحال بماند."
            }
            SmartReminders.KIND_WALK -> {
                if (!SmartReminders.walkEnabled(c)) return
                val steps = maxOf(
                    StepCounterService.todaySteps,
                    StepCounterService.persistedTodaySteps(c)
                )
                val goal = ProfileRepository.load(c).dailyGoal
                if (steps >= goal) return
                "👟 کمی راه برو" to
                    ("هنوز " + (goal - steps) + " قدم تا هدف امروز باقی مانده؛ چند دقیقه پیاده‌روی کن.")
            }
            else -> return
        }

        val manager = c.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        if (Build.VERSION.SDK_INT >= 26) {
            manager.createNotificationChannel(
                NotificationChannel(
                    "ghadmino_smart",
                    "یادآوری هوشمند",
                    NotificationManager.IMPORTANCE_DEFAULT
                )
            )
        }
        val pendingIntent = PendingIntent.getActivity(
            c, 7082,
            Intent(c, MainActivity::class.java),
            PendingIntent.FLAG_UPDATE_CURRENT or
                if (Build.VERSION.SDK_INT >= 23) PendingIntent.FLAG_IMMUTABLE else 0
        )
        manager.notify(
            if (kind == SmartReminders.KIND_WATER) 7080 else 7081,
            NotificationCompat.Builder(c, "ghadmino_smart")
                .setSmallIcon(R.drawable.ic_launcher)
                .setContentTitle(title)
                .setContentText(text)
                .setContentIntent(pendingIntent)
                .setAutoCancel(true)
                .build()
        )
    }
}
