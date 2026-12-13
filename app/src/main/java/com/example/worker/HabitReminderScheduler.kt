package com.example.worker

import android.app.AlarmManager
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import com.example.MainActivity
import com.example.R
import com.example.data.local.AppSettingsManager
import com.example.data.local.BachatDatabase
import com.example.data.model.Habit
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import java.util.Calendar

object HabitReminderScheduler {
  const val ACTION_HABIT_REMINDER = "com.example.ACTION_HABIT_REMINDER"
  const val ACTION_MARK_HABIT_DONE = "com.example.ACTION_MARK_HABIT_DONE"
  const val EXTRA_HABIT_ID = "extra_habit_id"
  const val EXTRA_NOTIFICATION_ID = "extra_notification_id"
  const val CHANNEL_HABIT_ID = "bachat_habit_reminders"

  fun nextTriggerMillis(
    hour: Int,
    minute: Int,
    nowMillis: Long = System.currentTimeMillis()
  ): Long {
    val target = Calendar.getInstance().apply {
      timeInMillis = nowMillis
      set(Calendar.HOUR_OF_DAY, hour.coerceIn(0, 23))
      set(Calendar.MINUTE, minute.coerceIn(0, 59))
      set(Calendar.SECOND, 0)
      set(Calendar.MILLISECOND, 0)
    }
    if (target.timeInMillis <= nowMillis + 5_000L) {
      target.add(Calendar.DAY_OF_YEAR, 1)
    }
    return target.timeInMillis
  }

  fun nextTriggerMillis(
    habit: Habit,
    nowMillis: Long = System.currentTimeMillis()
  ): Long {
    if (!habit.isIntervalHabit()) {
      return nextTriggerMillis(habit.reminderHour, habit.reminderMinute, nowMillis)
    }

    val startHour = habit.reminderHour.coerceIn(0, 23)
    val startMinute = habit.reminderMinute.coerceIn(0, 59)
    val startMins = startHour * 60 + startMinute
    val endMins = (habit.windowEndHour.coerceIn(0, 23) * 60 + habit.windowEndMinute.coerceIn(0, 59))
      .coerceAtLeast(startMins)
    val stepMins = habit.intervalHours.coerceIn(1, 12) * 60

    var slotMins = startMins
    while (slotMins <= endMins) {
      val candidate = Calendar.getInstance().apply {
        timeInMillis = nowMillis
        set(Calendar.HOUR_OF_DAY, slotMins / 60)
        set(Calendar.MINUTE, slotMins % 60)
        set(Calendar.SECOND, 0)
        set(Calendar.MILLISECOND, 0)
      }
      if (candidate.timeInMillis > nowMillis + 5_000L) {
        return candidate.timeInMillis
      }
      slotMins += stepMins
    }

    // Past today's window end -> schedule tomorrow at window start time
    return Calendar.getInstance().apply {
      timeInMillis = nowMillis
      add(Calendar.DAY_OF_YEAR, 1)
      set(Calendar.HOUR_OF_DAY, startHour)
      set(Calendar.MINUTE, startMinute)
      set(Calendar.SECOND, 0)
      set(Calendar.MILLISECOND, 0)
    }.timeInMillis
  }

  private fun requestCodeFor(habitId: Long): Int = 50_000 + (habitId % 40_000L).toInt()

  private fun buildAlarmPendingIntent(context: Context, habitId: Long): PendingIntent {
    val intent = Intent(context, HabitReminderReceiver::class.java).apply {
      action = ACTION_HABIT_REMINDER
      putExtra(EXTRA_HABIT_ID, habitId)
    }
    return PendingIntent.getBroadcast(
      context,
      requestCodeFor(habitId),
      intent,
      PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
    )
  }

  fun scheduleHabitReminder(context: Context, habit: Habit) {
    cancelHabitReminder(context, habit.id)
    if (habit.id <= 0L || habit.isPaused || !habit.reminderEnabled) return

    val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as? AlarmManager ?: return
    val triggerAt = nextTriggerMillis(habit)
    val pendingIntent = buildAlarmPendingIntent(context, habit.id)

    val canExact = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
      alarmManager.canScheduleExactAlarms()
    } else {
      true
    }

    try {
      if (canExact) {
        alarmManager.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAt, pendingIntent)
      } else {
        alarmManager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAt, pendingIntent)
      }
    } catch (_: SecurityException) {
      try {
        alarmManager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAt, pendingIntent)
      } catch (_: Exception) {
      }
    }
  }

  fun cancelHabitReminder(context: Context, habitId: Long) {
    if (habitId <= 0L) return
    val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as? AlarmManager ?: return
    alarmManager.cancel(buildAlarmPendingIntent(context, habitId))
  }

  fun rescheduleAll(context: Context, habits: List<Habit>, globalEnabled: Boolean) {
    for (habit in habits) {
      if (globalEnabled && habit.reminderEnabled && !habit.isPaused) {
        scheduleHabitReminder(context, habit)
      } else {
        cancelHabitReminder(context, habit.id)
      }
    }
  }

  fun ensureHabitChannel(context: Context) {
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
      val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return
      if (manager.getNotificationChannel(CHANNEL_HABIT_ID) == null) {
        val channel = NotificationChannel(
          CHANNEL_HABIT_ID,
          "Daily Habit Reminders",
          NotificationManager.IMPORTANCE_HIGH
        ).apply {
          description = "On-time daily and hourly notifications for your habit tracker"
        }
        manager.createNotificationChannel(channel)
      }
    }
  }
}

class HabitReminderReceiver : BroadcastReceiver() {
  override fun onReceive(context: Context, intent: Intent) {
    val action = intent.action ?: return
    val pendingResult = goAsync()

    CoroutineScope(Dispatchers.IO).launch {
      try {
        val db = BachatDatabase.getDatabase(context, CoroutineScope(Dispatchers.IO))
        val settings = AppSettingsManager(context).settingsFlow.first()

        when (action) {
          Intent.ACTION_BOOT_COMPLETED -> {
            val habits = db.habitDao().getAllHabits().first()
            HabitReminderScheduler.rescheduleAll(context, habits, settings.habitRemindersEnabled)
          }

          HabitReminderScheduler.ACTION_MARK_HABIT_DONE -> {
            val habitId = intent.getLongExtra(HabitReminderScheduler.EXTRA_HABIT_ID, -1L)
            val notificationId = intent.getIntExtra(HabitReminderScheduler.EXTRA_NOTIFICATION_ID, -1)
            if (habitId > 0L) {
              val habit = db.habitDao().getHabitById(habitId)
              if (habit != null) {
                val updated = habit.withCompletedToday()
                db.habitDao().updateHabit(updated)
                if (settings.habitRemindersEnabled) {
                  HabitReminderScheduler.scheduleHabitReminder(context, updated)
                }
              }
            }
            if (notificationId != -1) {
              try {
                NotificationManagerCompat.from(context).cancel(notificationId)
              } catch (_: SecurityException) {
              }
            }
          }

          HabitReminderScheduler.ACTION_HABIT_REMINDER -> {
            val habitId = intent.getLongExtra(HabitReminderScheduler.EXTRA_HABIT_ID, -1L)
            if (habitId > 0L) {
              val habit = db.habitDao().getHabitById(habitId)
              if (habit != null && !habit.isPaused && habit.reminderEnabled && settings.habitRemindersEnabled) {
                val now = Calendar.getInstance()
                val shouldNotify = if (habit.isIntervalHabit()) {
                  habit.todayCheckInCount(now) < habit.targetCompletionsPerDay()
                } else {
                  !habit.isCompletedToday(now)
                }
                if (shouldNotify && RecurringBillAndAlertWorker.hasNotificationPermission(context)) {
                  postHabitNotification(context, habit, now)
                }
                // Schedule next slot (next hour in window, or tomorrow's start time)
                HabitReminderScheduler.scheduleHabitReminder(context, habit)
              }
            }
          }
        }
      } catch (_: Exception) {
      } finally {
        pendingResult.finish()
      }
    }
  }

  private fun postHabitNotification(context: Context, habit: Habit, now: Calendar) {
    HabitReminderScheduler.ensureHabitChannel(context)
    val notificationId = 60_000 + (habit.id % 30_000L).toInt()

    val openAppIntent = Intent(context, MainActivity::class.java).apply {
      flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
      putExtra("open_screen", "habit_tracker")
    }
    val openPendingIntent = PendingIntent.getActivity(
      context,
      notificationId,
      openAppIntent,
      PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
    )

    val doneIntent = Intent(context, HabitReminderReceiver::class.java).apply {
      action = HabitReminderScheduler.ACTION_MARK_HABIT_DONE
      putExtra(HabitReminderScheduler.EXTRA_HABIT_ID, habit.id)
      putExtra(HabitReminderScheduler.EXTRA_NOTIFICATION_ID, notificationId)
    }
    val donePendingIntent = PendingIntent.getBroadcast(
      context,
      notificationId + 30_000,
      doneIntent,
      PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
    )

    val streak = habit.currentStreak(now)
    val body = if (habit.isIntervalHabit()) {
      val done = habit.todayCheckInCount(now)
      val target = habit.targetCompletionsPerDay()
      "Every ${habit.intervalHours}h (${habit.formattedWindowRange()}) • Today: $done/$target"
    } else if (streak > 0) {
      "Scheduled for ${habit.formattedReminderTime()} • Keep your ${streak}d streak alive!"
    } else {
      "Scheduled for ${habit.formattedReminderTime()} • Tap Mark Done to start your streak."
    }

    val actionTitle = if (habit.isIntervalHabit()) "+1 Check-in" else "Mark Done"

    val notification = NotificationCompat.Builder(context, HabitReminderScheduler.CHANNEL_HABIT_ID)
      .setSmallIcon(R.drawable.ic_shortcut_add)
      .setContentTitle("Habit Reminder: ${habit.title}")
      .setContentText(body)
      .setPriority(NotificationCompat.PRIORITY_HIGH)
      .setContentIntent(openPendingIntent)
      .addAction(0, actionTitle, donePendingIntent)
      .setAutoCancel(true)
      .build()

    try {
      NotificationManagerCompat.from(context).notify(notificationId, notification)
    } catch (_: SecurityException) {
    }
  }
}
