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
import androidx.work.CoroutineWorker
import androidx.work.Data
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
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
import java.util.concurrent.TimeUnit

object HabitReminderScheduler {
  const val ACTION_HABIT_REMINDER = "com.example.ACTION_HABIT_REMINDER"
  const val ACTION_MARK_HABIT_DONE = "com.example.ACTION_MARK_HABIT_DONE"
  const val ACTION_HABIT_NOT_DONE = "com.example.ACTION_HABIT_NOT_DONE"
  const val EXTRA_HABIT_ID = "extra_habit_id"
  const val EXTRA_NOTIFICATION_ID = "extra_notification_id"
  const val EXTRA_IS_FOLLOWUP = "extra_is_followup"
  const val EXTRA_OPEN_HABIT_ID = "extra_open_habit_id"
  const val CHANNEL_HABIT_ID = "bachat_habit_reminders"

  private const val PREFS_NAME = "bachat_habit_notification_prefs"
  private const val FOLLOWUP_DELAY_MINUTES = 15L

  fun notificationIdFor(habitId: Long): Int = 60_000 + (habitId % 30_000L).toInt()

  private fun requestCodeFor(habitId: Long): Int = 50_000 + (habitId % 40_000L).toInt()

  private fun followUpRequestCodeFor(habitId: Long): Int = 150_000 + (habitId % 40_000L).toInt()

  private fun workNameFor(habitId: Long): String = "habit_reminder_fallback_$habitId"

  private fun followUpWorkNameFor(habitId: Long): String = "habit_reminder_followup_$habitId"

  fun canScheduleExactAlarms(context: Context): Boolean {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) return true
    val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as? AlarmManager ?: return false
    return try {
      alarmManager.canScheduleExactAlarms()
    } catch (_: Exception) {
      false
    }
  }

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

  private fun buildAlarmPendingIntent(
    context: Context,
    habitId: Long,
    isFollowUp: Boolean = false
  ): PendingIntent {
    val intent = Intent(context, HabitReminderReceiver::class.java).apply {
      action = ACTION_HABIT_REMINDER
      putExtra(EXTRA_HABIT_ID, habitId)
      putExtra(EXTRA_IS_FOLLOWUP, isFollowUp)
    }
    return PendingIntent.getBroadcast(
      context,
      if (isFollowUp) followUpRequestCodeFor(habitId) else requestCodeFor(habitId),
      intent,
      PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
    )
  }

  fun scheduleHabitReminder(
    context: Context,
    habit: Habit,
    nowMillis: Long = System.currentTimeMillis()
  ) {
    cancelHabitReminder(context, habit.id)
    if (habit.id <= 0L || habit.isPaused || !habit.reminderEnabled) return

    val triggerAt = nextTriggerMillis(habit, nowMillis)
    scheduleAlarmInternal(context, triggerAt, buildAlarmPendingIntent(context, habit.id, isFollowUp = false))

    val delayMillis = (triggerAt - System.currentTimeMillis()).coerceAtLeast(0L) + 10_000L
    enqueueFallbackWork(
      context = context,
      uniqueWorkName = workNameFor(habit.id),
      habitId = habit.id,
      isFollowUp = false,
      delayMillis = delayMillis
    )
  }

  fun scheduleFollowUpReminder(
    context: Context,
    habitId: Long,
    delayMinutes: Long = FOLLOWUP_DELAY_MINUTES,
    nowMillis: Long = System.currentTimeMillis()
  ) {
    if (habitId <= 0L) return
    val triggerAt = nowMillis + delayMinutes * 60_000L
    val nowCal = Calendar.getInstance().apply { timeInMillis = nowMillis }
    val triggerCal = Calendar.getInstance().apply { timeInMillis = triggerAt }

    // Only follow up if still the same calendar day
    if (Habit.habitDateKey(nowCal) != Habit.habitDateKey(triggerCal)) return

    cancelFollowUpReminder(context, habitId)
    scheduleAlarmInternal(context, triggerAt, buildAlarmPendingIntent(context, habitId, isFollowUp = true))

    enqueueFallbackWork(
      context = context,
      uniqueWorkName = followUpWorkNameFor(habitId),
      habitId = habitId,
      isFollowUp = true,
      delayMillis = (delayMinutes * 60_000L) + 10_000L
    )
  }

  private fun scheduleAlarmInternal(
    context: Context,
    triggerAt: Long,
    pendingIntent: PendingIntent
  ) {
    val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as? AlarmManager ?: return
    val canExact = canScheduleExactAlarms(context)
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
    } catch (_: Exception) {
    }
  }

  private fun enqueueFallbackWork(
    context: Context,
    uniqueWorkName: String,
    habitId: Long,
    isFollowUp: Boolean,
    delayMillis: Long
  ) {
    try {
      val input = Data.Builder()
        .putLong(EXTRA_HABIT_ID, habitId)
        .putBoolean(EXTRA_IS_FOLLOWUP, isFollowUp)
        .build()
      val request = OneTimeWorkRequestBuilder<HabitReminderFallbackWorker>()
        .setInitialDelay(delayMillis, TimeUnit.MILLISECONDS)
        .setInputData(input)
        .build()
      WorkManager.getInstance(context).enqueueUniqueWork(
        uniqueWorkName,
        ExistingWorkPolicy.REPLACE,
        request
      )
    } catch (_: Exception) {
    }
  }

  fun cancelFollowUpReminder(context: Context, habitId: Long) {
    if (habitId <= 0L) return
    val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as? AlarmManager
    try {
      alarmManager?.cancel(buildAlarmPendingIntent(context, habitId, isFollowUp = true))
    } catch (_: Exception) {
    }
    try {
      WorkManager.getInstance(context).cancelUniqueWork(followUpWorkNameFor(habitId))
    } catch (_: Exception) {
    }
  }

  fun cancelHabitReminder(context: Context, habitId: Long) {
    if (habitId <= 0L) return
    val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as? AlarmManager
    try {
      alarmManager?.cancel(buildAlarmPendingIntent(context, habitId, isFollowUp = false))
    } catch (_: Exception) {
    }
    try {
      WorkManager.getInstance(context).cancelUniqueWork(workNameFor(habitId))
    } catch (_: Exception) {
    }
    cancelFollowUpReminder(context, habitId)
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
          description = "On-time daily and hourly check-in notifications asking if you completed your habit"
          enableVibration(true)
        }
        manager.createNotificationChannel(channel)
      }
    }
  }

  private fun slotKeyFor(habit: Habit, now: Calendar): String {
    val dateKey = Habit.habitDateKey(now)
    return if (habit.isIntervalHabit()) {
      "${dateKey}_${now.get(Calendar.HOUR_OF_DAY)}"
    } else {
      "${dateKey}_${habit.reminderHour}_${habit.reminderMinute}"
    }
  }

  private fun wasSlotAlreadyNotified(context: Context, habit: Habit, now: Calendar): Boolean {
    val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    val lastSlot = prefs.getString("last_slot_${habit.id}", null)
    return lastSlot == slotKeyFor(habit, now)
  }

  private fun markSlotNotified(context: Context, habit: Habit, now: Calendar) {
    val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    prefs.edit().putString("last_slot_${habit.id}", slotKeyFor(habit, now)).apply()
  }

  suspend fun handleHabitReminderTrigger(
    context: Context,
    habitId: Long,
    isFollowUp: Boolean,
    now: Calendar = Calendar.getInstance()
  ) {
    if (habitId <= 0L) return
    val db = BachatDatabase.getDatabase(context, CoroutineScope(Dispatchers.IO))
    val settings = AppSettingsManager(context).settingsFlow.first()
    val habit = db.habitDao().getHabitById(habitId) ?: return

    if (habit.isPaused || !habit.reminderEnabled || !settings.habitRemindersEnabled) {
      cancelHabitReminder(context, habit.id)
      return
    }

    val shouldNotify = if (habit.isIntervalHabit()) {
      habit.todayCheckInCount(now) < habit.targetCompletionsPerDay()
    } else {
      !habit.isCompletedToday(now)
    }

    if (shouldNotify && RecurringBillAndAlertWorker.hasNotificationPermission(context)) {
      val alreadySentForSlot = !isFollowUp && wasSlotAlreadyNotified(context, habit, now)
      if (!alreadySentForSlot) {
        postHabitNotification(context, habit, now, isFollowUp)
        if (!isFollowUp) {
          markSlotNotified(context, habit, now)
        }
      }
    }

    if (!isFollowUp) {
      // Cancel fallback work if AlarmManager fired first, then advance to the next reminder slot
      try {
        WorkManager.getInstance(context).cancelUniqueWork(workNameFor(habit.id))
      } catch (_: Exception) {
      }
      scheduleHabitReminder(context, habit, nowMillis = now.timeInMillis + 60_000L)
    }
  }

  fun postHabitNotification(
    context: Context,
    habit: Habit,
    now: Calendar = Calendar.getInstance(),
    isFollowUp: Boolean = false
  ) {
    ensureHabitChannel(context)
    val notificationId = notificationIdFor(habit.id)

    val openAppIntent = Intent(context, MainActivity::class.java).apply {
      flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP
      putExtra("open_screen", "habit_tracker")
      putExtra(EXTRA_OPEN_HABIT_ID, habit.id)
    }
    val openPendingIntent = PendingIntent.getActivity(
      context,
      notificationId,
      openAppIntent,
      PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
    )

    val doneIntent = Intent(context, HabitReminderReceiver::class.java).apply {
      action = ACTION_MARK_HABIT_DONE
      putExtra(EXTRA_HABIT_ID, habit.id)
      putExtra(EXTRA_NOTIFICATION_ID, notificationId)
    }
    val donePendingIntent = PendingIntent.getBroadcast(
      context,
      notificationId + 30_000,
      doneIntent,
      PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
    )

    val notDoneIntent = Intent(context, HabitReminderReceiver::class.java).apply {
      action = ACTION_HABIT_NOT_DONE
      putExtra(EXTRA_HABIT_ID, habit.id)
      putExtra(EXTRA_NOTIFICATION_ID, notificationId)
    }
    val notDonePendingIntent = PendingIntent.getBroadcast(
      context,
      notificationId + 60_000,
      notDoneIntent,
      PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
    )

    val streak = habit.currentStreak(now)
    val title = if (isFollowUp) {
      "Still pending: ${habit.title}"
    } else {
      "Did you complete ${habit.title}?"
    }
    val body = if (habit.isIntervalHabit()) {
      val done = habit.todayCheckInCount(now)
      val target = habit.targetCompletionsPerDay()
      "Completed or not? Today: $done/$target • Every ${habit.intervalHours}h (${habit.formattedWindowRange()})"
    } else if (streak > 0) {
      "Completed or not? Tap Completed to keep your ${streak}d streak alive, or Not Completed to remind in 15 min."
    } else {
      "Completed or not? Tap Completed to log today, or Not Completed to remind again in 15 min."
    }

    val doneLabel = if (habit.isIntervalHabit()) "Completed (+1)" else "Completed"
    val notDoneLabel = "Not Completed"

    val notification = NotificationCompat.Builder(context, CHANNEL_HABIT_ID)
      .setSmallIcon(R.drawable.ic_habit_notification)
      .setContentTitle(title)
      .setContentText(body)
      .setStyle(NotificationCompat.BigTextStyle().bigText(body))
      .setCategory(NotificationCompat.CATEGORY_REMINDER)
      .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
      .setPriority(NotificationCompat.PRIORITY_HIGH)
      .setContentIntent(openPendingIntent)
      .addAction(0, doneLabel, donePendingIntent)
      .addAction(0, notDoneLabel, notDonePendingIntent)
      .setAutoCancel(true)
      .build()

    try {
      NotificationManagerCompat.from(context).notify(notificationId, notification)
    } catch (_: SecurityException) {
    }
  }
  suspend fun handleBroadcastIntent(context: Context, intent: Intent) {
    val action = intent.action ?: return
    val db = BachatDatabase.getDatabase(context, CoroutineScope(Dispatchers.IO))
    val settings = AppSettingsManager(context).settingsFlow.first()

    when (action) {
      Intent.ACTION_BOOT_COMPLETED,
      Intent.ACTION_MY_PACKAGE_REPLACED,
      Intent.ACTION_TIME_CHANGED,
      Intent.ACTION_TIMEZONE_CHANGED,
      AlarmManager.ACTION_SCHEDULE_EXACT_ALARM_PERMISSION_STATE_CHANGED -> {
        val habits = db.habitDao().getAllHabits().first()
        rescheduleAll(context, habits, settings.habitRemindersEnabled)
      }

      ACTION_MARK_HABIT_DONE -> {
        val habitId = intent.getLongExtra(EXTRA_HABIT_ID, -1L)
        val notificationId = intent.getIntExtra(EXTRA_NOTIFICATION_ID, -1)
        if (habitId > 0L) {
          cancelFollowUpReminder(context, habitId)
          val habit = db.habitDao().getHabitById(habitId)
          if (habit != null) {
            val updated = habit.withCompletedToday()
            db.habitDao().updateHabit(updated)
            if (settings.habitRemindersEnabled && updated.reminderEnabled && !updated.isPaused) {
              scheduleHabitReminder(
                context = context,
                habit = updated,
                nowMillis = System.currentTimeMillis() + 60_000L
              )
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

      ACTION_HABIT_NOT_DONE -> {
        val habitId = intent.getLongExtra(EXTRA_HABIT_ID, -1L)
        val notificationId = intent.getIntExtra(EXTRA_NOTIFICATION_ID, -1)
        if (notificationId != -1) {
          try {
            NotificationManagerCompat.from(context).cancel(notificationId)
          } catch (_: SecurityException) {
          }
        }
        if (habitId > 0L) {
          val habit = db.habitDao().getHabitById(habitId)
          if (habit != null && !habit.isPaused && habit.reminderEnabled && settings.habitRemindersEnabled) {
            val now = Calendar.getInstance()
            val stillPending = if (habit.isIntervalHabit()) {
              habit.todayCheckInCount(now) < habit.targetCompletionsPerDay()
            } else {
              !habit.isCompletedToday(now)
            }
            if (stillPending) {
              scheduleFollowUpReminder(context, habitId)
            }
          }
        }
      }

      ACTION_HABIT_REMINDER -> {
        val habitId = intent.getLongExtra(EXTRA_HABIT_ID, -1L)
        val isFollowUp = intent.getBooleanExtra(EXTRA_IS_FOLLOWUP, false)
        handleHabitReminderTrigger(
          context = context,
          habitId = habitId,
          isFollowUp = isFollowUp
        )
      }
    }
  }
}

class HabitReminderFallbackWorker(
  appContext: Context,
  params: WorkerParameters
) : CoroutineWorker(appContext, params) {
  override suspend fun doWork(): Result {
    return try {
      val habitId = inputData.getLong(HabitReminderScheduler.EXTRA_HABIT_ID, -1L)
      val isFollowUp = inputData.getBoolean(HabitReminderScheduler.EXTRA_IS_FOLLOWUP, false)
      if (habitId > 0L) {
        HabitReminderScheduler.handleHabitReminderTrigger(
          context = applicationContext,
          habitId = habitId,
          isFollowUp = isFollowUp
        )
      }
      Result.success()
    } catch (_: Exception) {
      Result.retry()
    }
  }
}

class HabitReminderReceiver : BroadcastReceiver() {
  override fun onReceive(context: Context, intent: Intent) {
    intent.action ?: return
    val pendingResult: PendingResult? = goAsync()

    CoroutineScope(Dispatchers.IO).launch {
      try {
        HabitReminderScheduler.handleBroadcastIntent(context, intent)
      } catch (_: Exception) {
      } finally {
        pendingResult?.finish()
      }
    }
  }
}
