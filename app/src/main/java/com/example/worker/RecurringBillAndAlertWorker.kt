package com.example.worker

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
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.example.MainActivity
import com.example.R
import com.example.data.local.AppSettingsManager
import com.example.data.local.BachatDatabase
import com.example.data.model.Transaction
import com.example.data.model.TransactionType
import com.example.data.model.formatRupee
import com.example.data.model.goalPeriodStartMillis
import com.example.ui.widget.BachatBalanceWidgetProvider
import com.example.ui.widget.BachatDonutWidgetProvider
import kotlinx.coroutines.flow.first
import java.util.Calendar
import java.util.Locale
import java.util.concurrent.TimeUnit

class RecurringBillAndAlertWorker(
  appContext: Context,
  params: WorkerParameters
) : CoroutineWorker(appContext, params) {

  override suspend fun doWork(): Result {
    return try {
      val context = applicationContext
      val db = BachatDatabase.getDatabase(context, kotlinx.coroutines.CoroutineScope(kotlinx.coroutines.Dispatchers.IO))
      val now = Calendar.getInstance()

      // 1. Process Auto-Pay Recurring Bills that are due today or overdue
      val activeBills = db.recurringBillDao().getActiveBills().first()
      var widgetsNeedRefresh = false
      for (bill in activeBills) {
        if (bill.isAutoPay && !bill.isPaidForCurrentPeriod(now) && bill.daysUntilDue(now) <= 0) {
          val periodKey = bill.currentPeriodKey(now)
          db.recurringBillDao().markBillPaid(bill.id, periodKey)
          db.transactionDao().insertTransaction(
            Transaction(
              title = bill.title,
              amount = bill.amount,
              type = TransactionType.EXPENSE,
              category = bill.category,
              accountTag = bill.accountTag,
              timestamp = System.currentTimeMillis(),
              isAuto = true,
              isSecret = false,
              note = bill.note.ifBlank { "Auto-pay: ${bill.title}" }
            )
          )
          widgetsNeedRefresh = true
          postNotificationIfPermitted(
            context = context,
            notificationId = (1000 + bill.id).toInt(),
            title = "Auto-pay recorded: ${bill.title}",
            body = "${formatRupee(bill.amount)} logged under ${bill.category}."
          )
        }
      }

      if (widgetsNeedRefresh) {
        BachatDonutWidgetProvider.notifyDataChanged(context)
        BachatBalanceWidgetProvider.notifyDataChanged(context)
      }

      // 2. Check Goal Overspend & Near-Limit Alerts
      val settings = AppSettingsManager(context).settingsFlow.first()
      if (settings.goalAlertsEnabled) {
        val goals = db.goalDao().getAllGoals().first()
        val transactions = db.transactionDao().getNonSecretTransactions().first()
        val alertPrefs = context.getSharedPreferences(ALERT_PREFS, Context.MODE_PRIVATE)
        val monthKey = String.format(Locale.US, "%d-%02d", now.get(Calendar.YEAR), now.get(Calendar.MONTH) + 1)

        for (goal in goals) {
          if (goal.targetAmount <= 0) continue
          val periodStart = goalPeriodStartMillis(goal.cadence, now.timeInMillis)
          val spent = transactions
            .filter {
              it.type == TransactionType.EXPENSE &&
              it.category.equals(goal.category, ignoreCase = true) &&
              it.timestamp >= periodStart
            }
            .sumOf { it.amount }
          val ratio = spent / goal.targetAmount
          val level = when {
            ratio >= 1.0 -> "EXCEEDED"
            ratio >= 0.8 -> "WARNING"
            else -> null
          }
          if (level != null) {
            val prefKey = "alert_${goal.id}_${goal.cadence}_$monthKey"
            val lastNotified = alertPrefs.getString(prefKey, null)
            if (lastNotified != level && !(lastNotified == "EXCEEDED" && level == "WARNING")) {
              val title = if (level == "EXCEEDED") {
                "Budget exceeded: ${goal.title}"
              } else {
                "Approaching limit: ${goal.title}"
              }
              val body = if (level == "EXCEEDED") {
                "Spent ${formatRupee(spent)} of ${formatRupee(goal.targetAmount)} (${(ratio * 100).toInt()}%)."
              } else {
                "You've used ${(ratio * 100).toInt()}% of your ${goal.category} budget."
              }
              postNotificationIfPermitted(
                context = context,
                notificationId = (2000 + goal.id).toInt(),
                title = title,
                body = body
              )
              alertPrefs.edit().putString(prefKey, level).apply()
            }
          }
        }
      }

      Result.success()
    } catch (_: Exception) {
      Result.retry()
    }
  }

  companion object {
    private const val WORK_NAME = "bachat_daily_bills_and_alerts"
    private const val CHANNEL_ID = "bachat_budget_alerts"
    private const val ALERT_PREFS = "bachat_alert_prefs"

    fun schedule(context: Context) {
      try {
        val request = PeriodicWorkRequestBuilder<RecurringBillAndAlertWorker>(
          12, TimeUnit.HOURS
        ).build()
        WorkManager.getInstance(context).enqueueUniquePeriodicWork(
          WORK_NAME,
          ExistingPeriodicWorkPolicy.KEEP,
          request
        )
      } catch (_: Exception) {
      }
    }

    fun hasNotificationPermission(context: Context): Boolean {
      return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
        ContextCompat.checkSelfPermission(
          context,
          Manifest.permission.POST_NOTIFICATIONS
        ) == PackageManager.PERMISSION_GRANTED
      } else {
        true
      }
    }

    fun postNotificationIfPermitted(
      context: Context,
      notificationId: Int,
      title: String,
      body: String
    ) {
      if (!hasNotificationPermission(context)) return
      ensureChannel(context)

      val intent = Intent(context, MainActivity::class.java).apply {
        flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
      }
      val pendingIntent = PendingIntent.getActivity(
        context,
        notificationId,
        intent,
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
      )

      val notification = NotificationCompat.Builder(context, CHANNEL_ID)
        .setSmallIcon(R.drawable.ic_shortcut_add)
        .setContentTitle(title)
        .setContentText(body)
        .setPriority(NotificationCompat.PRIORITY_DEFAULT)
        .setContentIntent(pendingIntent)
        .setAutoCancel(true)
        .build()

      try {
        NotificationManagerCompat.from(context).notify(notificationId, notification)
      } catch (_: SecurityException) {
      }
    }

    private fun ensureChannel(context: Context) {
      if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
        val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return
        val existing = manager.getNotificationChannel(CHANNEL_ID)
        if (existing == null) {
          val channel = NotificationChannel(
            CHANNEL_ID,
            "Budgets & Recurring Bills",
            NotificationManager.IMPORTANCE_DEFAULT
          ).apply {
            description = "Alerts for overspending and auto-paid recurring bills"
          }
          manager.createNotificationChannel(channel)
        }
      }
    }
  }
}
