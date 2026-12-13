package com.example.data.model

import androidx.room.Entity
import androidx.room.PrimaryKey
import java.text.NumberFormat
import java.util.Calendar
import java.util.Locale

enum class TransactionType {
  EXPENSE,
  INCOME
}

@Entity(tableName = "custom_categories")
data class CategoryItem(
  @PrimaryKey(autoGenerate = true) val id: Long = 0,
  val name: String,
  val type: TransactionType = TransactionType.EXPENSE,
  val iconName: String = "Restaurant",
  val colorHex: Long = 0xFF4338CA,
  val isDefault: Boolean = false
)

val DEFAULT_CATEGORIES: List<CategoryItem> = listOf(
  // Expense Defaults
  CategoryItem(id = 1, name = "Food", type = TransactionType.EXPENSE, iconName = "Restaurant", colorHex = 0xFFEF4444, isDefault = true),
  CategoryItem(id = 2, name = "Personal/Health", type = TransactionType.EXPENSE, iconName = "Person", colorHex = 0xFF8B5CF6, isDefault = true),
  CategoryItem(id = 3, name = "Transport", type = TransactionType.EXPENSE, iconName = "DirectionsBus", colorHex = 0xFF3B82F6, isDefault = true),
  CategoryItem(id = 4, name = "Housing", type = TransactionType.EXPENSE, iconName = "Home", colorHex = 0xFFF59E0B, isDefault = true),
  CategoryItem(id = 5, name = "Financial", type = TransactionType.EXPENSE, iconName = "Payments", colorHex = 0xFF10B981, isDefault = true),
  CategoryItem(id = 6, name = "Unexpected", type = TransactionType.EXPENSE, iconName = "AutoAwesome", colorHex = 0xFF6366F1, isDefault = true),

  // Income Defaults
  CategoryItem(id = 7, name = "Salary", type = TransactionType.INCOME, iconName = "AccountBalanceWallet", colorHex = 0xFF10B981, isDefault = true),
  CategoryItem(id = 8, name = "Interest", type = TransactionType.INCOME, iconName = "TrendingUp", colorHex = 0xFF3B82F6, isDefault = true),
  CategoryItem(id = 9, name = "Investment", type = TransactionType.INCOME, iconName = "ShowChart", colorHex = 0xFF8B5CF6, isDefault = true),
  CategoryItem(id = 10, name = "Loan", type = TransactionType.INCOME, iconName = "CreditCard", colorHex = 0xFFF59E0B, isDefault = true),
  CategoryItem(id = 11, name = "Unexpected", type = TransactionType.INCOME, iconName = "AutoAwesome", colorHex = 0xFF6366F1, isDefault = true)
)

enum class ExpenseCategory(val displayName: String, val shortName: String) {
  FOOD("Food", "Food"),
  PERSONAL_HEALTH("Personal/Health", "Personal/H..."),
  TRANSPORT("Transport", "Transport"),
  HOUSING("Housing", "Housing"),
  FINANCIAL("Financial", "Financial"),
  UNEXPECTED("Unexpected", "Unexpected")
}

enum class IncomeCategory(val displayName: String) {
  SALARY("Salary"),
  INTEREST("Interest"),
  INVESTMENT("Investment"),
  LOAN("Loan"),
  UNEXPECTED("Unexpected")
}

enum class AccountTag(val displayName: String) {
  ALL("All"),
  UPI("UPI"),
  BANK("Bank"),
  CASH("Cash")
}

enum class TimePeriod(val displayName: String) {
  TODAY("Today"),
  WEEK("Week"),
  MONTH("Month"),
  ALL("All"),
  CUSTOM("Custom")
}

enum class GoalCadence(val displayName: String) {
  MONTHLY("monthly"),
  WEEKLY("weekly"),
  YEARLY("yearly")
}

enum class GoalStatus {
  ON_TRACK,
  NEAR_LIMIT,
  OVER_BUDGET
}

enum class VisibilityFilter(val displayName: String) {
  STANDARD("Standard"),
  SECRET("Secret")
}

enum class SortField(val displayName: String) {
  DATE("Date"),
  AMOUNT("Amount")
}

enum class SortDirection(val displayName: String) {
  DESC("↓ Newest/Highest"),
  ASC("↑ Oldest/Lowest")
}

enum class AppThemeMode {
  SYSTEM,
  LIGHT,
  DARK
}

@Entity(tableName = "transactions")
data class Transaction(
  @PrimaryKey(autoGenerate = true) val id: Long = 0,
  val title: String,
  val amount: Double,
  val type: TransactionType,
  val category: String, // from ExpenseCategory or IncomeCategory displayName
  val accountTag: String = "UPI",
  val timestamp: Long = System.currentTimeMillis(),
  val isAuto: Boolean = false,
  val isSecret: Boolean = false,
  val note: String = "",
  val receiptUri: String? = null
)

@Entity(tableName = "goals")
data class Goal(
  @PrimaryKey(autoGenerate = true) val id: Long = 0,
  val title: String,
  val cadence: String = "monthly",
  val category: String = "Food",
  val targetAmount: Double
)

fun goalPeriodStartMillis(cadence: String, referenceTimeMillis: Long = System.currentTimeMillis()): Long {
  val cal = Calendar.getInstance().apply { timeInMillis = referenceTimeMillis }
  return when (cadence.lowercase(Locale.US)) {
    "weekly" -> {
      cal.set(Calendar.DAY_OF_WEEK, cal.firstDayOfWeek)
      cal.set(Calendar.HOUR_OF_DAY, 0)
      cal.set(Calendar.MINUTE, 0)
      cal.set(Calendar.SECOND, 0)
      cal.set(Calendar.MILLISECOND, 0)
      cal.timeInMillis
    }
    "yearly" -> {
      cal.set(Calendar.MONTH, Calendar.JANUARY)
      cal.set(Calendar.DAY_OF_MONTH, 1)
      cal.set(Calendar.HOUR_OF_DAY, 0)
      cal.set(Calendar.MINUTE, 0)
      cal.set(Calendar.SECOND, 0)
      cal.set(Calendar.MILLISECOND, 0)
      cal.timeInMillis
    }
    else -> {
      cal.set(Calendar.DAY_OF_MONTH, 1)
      cal.set(Calendar.HOUR_OF_DAY, 0)
      cal.set(Calendar.MINUTE, 0)
      cal.set(Calendar.SECOND, 0)
      cal.set(Calendar.MILLISECOND, 0)
      cal.timeInMillis
    }
  }
}

@Entity(tableName = "recurring_bills")
data class RecurringBill(
  @PrimaryKey(autoGenerate = true) val id: Long = 0,
  val title: String,
  val amount: Double,
  val category: String = "Housing",
  val dueDayOfMonth: Int = 1, // 1 to 31 (or 1..7 Mon..Sun for Weekly)
  val cadence: String = "Monthly", // "Once", "Weekly", "Monthly", "Yearly"
  val accountTag: String = "UPI",
  val note: String = "",
  val isAutoPay: Boolean = false,
  val lastPaidMonthKey: String = "", // Period key: "yyyy-MM", "yyyy-Www", "yyyy", or "ONCE_PAID"
  val isPaused: Boolean = false
) {
  fun currentPeriodKey(now: Calendar = Calendar.getInstance()): String {
    return when (cadence.lowercase(Locale.US)) {
      "once" -> "ONCE_PAID"
      "weekly" -> {
        val weekYear = now.get(Calendar.YEAR)
        val weekOfYear = now.get(Calendar.WEEK_OF_YEAR)
        String.format(Locale.US, "%d-W%02d", weekYear, weekOfYear)
      }
      "yearly" -> String.format(Locale.US, "%d", now.get(Calendar.YEAR))
      else -> String.format(Locale.US, "%d-%02d", now.get(Calendar.YEAR), now.get(Calendar.MONTH) + 1)
    }
  }

  fun isPaidForCurrentMonth(currentMonthKey: String): Boolean {
    if (cadence.equals("Monthly", ignoreCase = true)) {
      return lastPaidMonthKey == currentMonthKey
    }
    return isPaidForCurrentPeriod()
  }

  fun isPaidForCurrentPeriod(now: Calendar = Calendar.getInstance()): Boolean {
    if (lastPaidMonthKey.isBlank()) return false
    return when (cadence.lowercase(Locale.US)) {
      "once" -> lastPaidMonthKey == "ONCE_PAID" || lastPaidMonthKey.isNotBlank()
      "weekly" -> lastPaidMonthKey == currentPeriodKey(now)
      "yearly" -> lastPaidMonthKey == currentPeriodKey(now)
      else -> lastPaidMonthKey == currentPeriodKey(now)
    }
  }

  fun daysUntilDue(now: Calendar = Calendar.getInstance()): Int {
    return when (cadence.lowercase(Locale.US)) {
      "weekly" -> {
        // Map Calendar.DAY_OF_WEEK (Sun=1, Mon=2..Sat=7) to 1=Mon..7=Sun
        val calDow = now.get(Calendar.DAY_OF_WEEK)
        val todayIso = if (calDow == Calendar.SUNDAY) 7 else calDow - 1
        val targetIso = dueDayOfMonth.coerceIn(1, 7)
        targetIso - todayIso
      }
      else -> {
        val maxDay = now.getActualMaximum(Calendar.DAY_OF_MONTH)
        val clampedDueDay = dueDayOfMonth.coerceIn(1, maxDay)
        clampedDueDay - now.get(Calendar.DAY_OF_MONTH)
      }
    }
  }

  fun dueScheduleLabel(): String {
    return when (cadence.lowercase(Locale.US)) {
      "weekly" -> {
        val dayNames = listOf("Mon", "Tue", "Wed", "Thu", "Fri", "Sat", "Sun")
        val name = dayNames.getOrElse(dueDayOfMonth.coerceIn(1, 7) - 1) { "Mon" }
        "Every $name"
      }
      "once" -> "Due on day ${dueDayOfMonth.coerceIn(1, 31)}"
      "yearly" -> "Yearly · day ${dueDayOfMonth.coerceIn(1, 31)}"
      else -> "Due on ${dueDayOfMonth}${dayOrdinalSuffix(dueDayOfMonth)}"
    }
  }
}

private fun dayOrdinalSuffix(day: Int): String {
  if (day in 11..13) return "th"
  return when (day % 10) {
    1 -> "st"
    2 -> "nd"
    3 -> "rd"
    else -> "th"
  }
}

data class CategoryBudgetInsight(
  val category: String,
  val budgetLimit: Double,
  val spentAmount: Double,
  val remainingAmount: Double,
  val percentageUsed: Double,
  val status: GoalStatus,
  val goalId: Long? = null
)

data class OverspendAlert(
  val category: String,
  val budgetLimit: Double,
  val spentAmount: Double,
  val overspendAmount: Double,
  val percentageUsed: Double,
  val isExceeded: Boolean // true: >=100% (danger), false: >=80% (warning)
)

data class CategoryShift(
  val category: String,
  val currentMonthAmount: Double,
  val lastMonthAmount: Double,
  val diffAmount: Double,
  val percentageChange: Double,
  val isIncrease: Boolean
)

data class MonthOverMonthInsight(
  val thisMonthTotal: Double = 0.0,
  val lastMonthTotal: Double = 0.0,
  val diffAmount: Double = 0.0,
  val percentageChange: Double = 0.0,
  val isLower: Boolean = true,
  val thisMonthDailyAvg: Double = 0.0,
  val lastMonthDailyAvg: Double = 0.0,
  val projectedMonthEndTotal: Double = 0.0,
  val peakSpendDayLabel: String = "",
  val peakSpendDayAmount: Double = 0.0,
  val categoryShifts: List<CategoryShift> = emptyList(),
  val keyTakeaways: List<String> = emptyList()
)

fun formatRupee(amount: Double, showDecimals: Boolean = false): String {
  val formatter = NumberFormat.getCurrencyInstance(Locale("en", "IN"))
  formatter.maximumFractionDigits = if (showDecimals && amount % 1.0 != 0.0) 2 else 0
  val formatted = formatter.format(amount)
  return formatted.replace("₹ ", "₹").replace("INR ", "₹").replace("Rs. ", "₹")
}

fun formatRupee(amount: Long): String {
  return formatRupee(amount.toDouble(), false)
}

@Entity(tableName = "habits")
data class Habit(
  @PrimaryKey(autoGenerate = true) val id: Long = 0,
  val title: String,
  val category: String = "Health",
  val iconName: String = "FitnessCenter",
  val colorHex: Long = 0xFF10B981,
  val reminderHour: Int = 8,
  val reminderMinute: Int = 0,
  val reminderEnabled: Boolean = true,
  val completedDateKeys: String = "",
  val isPaused: Boolean = false,
  val createdAt: Long = System.currentTimeMillis(),
  val reminderFrequencyType: String = FREQUENCY_DAILY, // "DAILY" or "INTERVAL"
  val intervalHours: Int = 1,
  val windowEndHour: Int = 22,
  val windowEndMinute: Int = 0,
  val dailyProgressDateKey: String = "",
  val dailyDoneCount: Int = 0
) {
  fun isIntervalHabit(): Boolean = reminderFrequencyType.equals(FREQUENCY_INTERVAL, ignoreCase = true)

  fun targetCompletionsPerDay(): Int {
    if (!isIntervalHabit()) return 1
    val startMins = reminderHour.coerceIn(0, 23) * 60 + reminderMinute.coerceIn(0, 59)
    val endMins = windowEndHour.coerceIn(0, 23) * 60 + windowEndMinute.coerceIn(0, 59)
    if (endMins < startMins) return 1
    val stepMins = intervalHours.coerceIn(1, 12) * 60
    return ((endMins - startMins) / stepMins) + 1
  }

  fun todayCheckInCount(now: Calendar = Calendar.getInstance()): Int {
    if (!isIntervalHabit()) {
      return if (isCompletedToday(now)) 1 else 0
    }
    val target = targetCompletionsPerDay()
    val todayKey = habitDateKey(now)
    if (dailyProgressDateKey == todayKey) {
      return dailyDoneCount.coerceIn(0, target)
    }
    return if (isCompletedToday(now)) target else 0
  }

  fun completedDatesSet(): Set<String> {
    if (completedDateKeys.isBlank()) return emptySet()
    return completedDateKeys.split(",")
      .map { it.trim() }
      .filter { it.isNotEmpty() }
      .toSet()
  }

  fun isCompletedToday(now: Calendar = Calendar.getInstance()): Boolean {
    return completedDatesSet().contains(habitDateKey(now))
  }

  fun currentStreak(now: Calendar = Calendar.getInstance()): Int {
    val completed = completedDatesSet()
    if (completed.isEmpty()) return 0

    val cursor = (now.clone() as Calendar).apply {
      set(Calendar.HOUR_OF_DAY, 0)
      set(Calendar.MINUTE, 0)
      set(Calendar.SECOND, 0)
      set(Calendar.MILLISECOND, 0)
    }

    // If not yet completed today, allow streak from yesterday up to yesterday
    if (!completed.contains(habitDateKey(cursor))) {
      cursor.add(Calendar.DAY_OF_YEAR, -1)
      if (!completed.contains(habitDateKey(cursor))) {
        return 0
      }
    }

    var streak = 0
    while (completed.contains(habitDateKey(cursor))) {
      streak++
      cursor.add(Calendar.DAY_OF_YEAR, -1)
    }
    return streak
  }

  fun totalCompletions(): Int = completedDatesSet().size

  fun last7DaysStatus(now: Calendar = Calendar.getInstance()): List<Pair<String, Boolean>> {
    val completed = completedDatesSet()
    val dayLetters = listOf("S", "M", "T", "W", "T", "F", "S")
    return (6 downTo 0).map { daysAgo ->
      val dayCal = (now.clone() as Calendar).apply {
        add(Calendar.DAY_OF_YEAR, -daysAgo)
      }
      val key = habitDateKey(dayCal)
      val letter = dayLetters.getOrElse(dayCal.get(Calendar.DAY_OF_WEEK) - 1) { "D" }
      letter to completed.contains(key)
    }
  }

  fun formattedReminderTime(): String {
    return formatHourMinute(reminderHour, reminderMinute)
  }

  fun formattedWindowEndTime(): String {
    return formatHourMinute(windowEndHour, windowEndMinute)
  }

  fun formattedWindowRange(): String {
    return "${formatCompactHourMinute(reminderHour, reminderMinute)}–${formatCompactHourMinute(windowEndHour, windowEndMinute)}"
  }

  fun formattedReminderSummary(): String {
    if (!reminderEnabled) return "Off"
    return if (isIntervalHabit()) {
      "Every ${intervalHours.coerceIn(1, 12)}h · ${formattedWindowRange()}"
    } else {
      formattedReminderTime()
    }
  }

  fun withToggledToday(now: Calendar = Calendar.getInstance()): Habit {
    val todayKey = habitDateKey(now)
    val updated = completedDatesSet().toMutableSet()
    if (!isIntervalHabit()) {
      if (updated.contains(todayKey)) {
        updated.remove(todayKey)
      } else {
        updated.add(todayKey)
      }
      return copy(completedDateKeys = updated.sorted().joinToString(","))
    }

    val target = targetCompletionsPerDay()
    val currentDone = todayCheckInCount(now)
    return if (currentDone >= target) {
      updated.remove(todayKey)
      copy(
        completedDateKeys = updated.sorted().joinToString(","),
        dailyProgressDateKey = todayKey,
        dailyDoneCount = 0
      )
    } else {
      val nextCount = (currentDone + 1).coerceAtMost(target)
      if (nextCount >= target) {
        updated.add(todayKey)
      }
      copy(
        completedDateKeys = updated.sorted().joinToString(","),
        dailyProgressDateKey = todayKey,
        dailyDoneCount = nextCount
      )
    }
  }

  fun withCompletedToday(now: Calendar = Calendar.getInstance()): Habit {
    val todayKey = habitDateKey(now)
    val updated = completedDatesSet().toMutableSet()
    if (!isIntervalHabit()) {
      updated.add(todayKey)
      return copy(completedDateKeys = updated.sorted().joinToString(","))
    }
    val target = targetCompletionsPerDay()
    val nextCount = (todayCheckInCount(now) + 1).coerceAtMost(target)
    if (nextCount >= target) {
      updated.add(todayKey)
    }
    return copy(
      completedDateKeys = updated.sorted().joinToString(","),
      dailyProgressDateKey = todayKey,
      dailyDoneCount = nextCount
    )
  }

  companion object {
    const val FREQUENCY_DAILY = "DAILY"
    const val FREQUENCY_INTERVAL = "INTERVAL"

    fun formatHourMinute(hour: Int, minute: Int): String {
      val cal = Calendar.getInstance().apply {
        set(Calendar.HOUR_OF_DAY, hour.coerceIn(0, 23))
        set(Calendar.MINUTE, minute.coerceIn(0, 59))
      }
      return java.text.SimpleDateFormat("hh:mm a", Locale.getDefault()).format(cal.time)
    }

    fun formatCompactHourMinute(hour: Int, minute: Int): String {
      val h = hour.coerceIn(0, 23)
      val m = minute.coerceIn(0, 59)
      val amPm = if (h < 12) "AM" else "PM"
      val h12 = when {
        h == 0 -> 12
        h > 12 -> h - 12
        else -> h
      }
      return if (m == 0) "$h12 $amPm" else String.format(Locale.US, "%d:%02d %s", h12, m, amPm)
    }

    fun habitDateKey(cal: Calendar = Calendar.getInstance()): String {
      return String.format(
        Locale.US,
        "%04d-%02d-%02d",
        cal.get(Calendar.YEAR),
        cal.get(Calendar.MONTH) + 1,
        cal.get(Calendar.DAY_OF_MONTH)
      )
    }
  }
}

