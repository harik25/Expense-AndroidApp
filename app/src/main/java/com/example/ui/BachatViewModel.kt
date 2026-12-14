package com.example.ui

import android.app.Application
import android.content.Context
import android.net.Uri
import android.widget.Toast
import androidx.compose.ui.graphics.Color
import androidx.core.app.NotificationManagerCompat
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.export.JsonBackupManager
import com.example.data.export.PdfExportManager
import com.example.data.local.AppSettings
import com.example.data.local.AppSettingsManager
import com.example.data.local.BachatDatabase
import com.example.data.model.AccountTag
import com.example.data.model.AppThemeMode
import com.example.data.model.CategoryBudgetInsight
import com.example.data.model.CategoryItem
import com.example.data.model.CategoryShift
import com.example.data.model.Goal
import com.example.data.model.GoalStatus
import com.example.data.model.Habit
import com.example.data.model.MonthOverMonthInsight
import com.example.data.model.OverspendAlert
import com.example.data.model.RecurringBill
import com.example.data.model.SortDirection
import com.example.data.model.SortField
import com.example.data.model.TimePeriod
import com.example.data.model.Transaction
import com.example.data.model.TransactionType
import com.example.data.model.VisibilityFilter
import com.example.data.model.goalPeriodStartMillis
import com.example.data.repository.BachatRepository
import com.example.data.security.PinSecurity
import com.example.worker.HabitReminderScheduler
import com.example.ui.components.DonutSegment
import com.example.ui.theme.BachatAccentIndigo
import com.example.ui.theme.BachatAccentIndigoTint
import com.example.ui.theme.BachatDanger
import com.example.ui.theme.BachatDangerTint
import com.example.ui.theme.BachatSuccess
import com.example.ui.theme.BachatSuccessTint
import com.example.ui.theme.BachatWarning
import com.example.ui.theme.BachatWarningTint
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.io.File
import java.util.Calendar

data class FilterState(
  val timePeriod: TimePeriod = TimePeriod.MONTH,
  val accountTag: AccountTag = AccountTag.ALL,
  val transactionType: String = "ALL", // "ALL", "EXPENSE", "INCOME"
  val category: String = "All",
  val visibility: VisibilityFilter = VisibilityFilter.STANDARD,
  val sortField: SortField = SortField.DATE,
  val sortDirection: SortDirection = SortDirection.DESC,
  val customStartDate: Long = 0L,
  val customEndDate: Long = System.currentTimeMillis()
)

data class DashboardUiState(
  val totalBalance: Double = 0.0,
  val todayExpense: Double = 0.0,
  val weekExpense: Double = 0.0,
  val monthExpense: Double = 0.0,
  val todayTransactions: List<Transaction> = emptyList(),
  val topGoal: Goal? = null,
  val topGoalSpent: Double = 0.0,
  val donutPeriod: TimePeriod = TimePeriod.MONTH,
  val donutCategory: String = "All",
  val donutTotalExpense: Double = 0.0,
  val donutTopCategory: String = "",
  val donutSegments: List<DonutSegment> = emptyList(),
  val upcomingBills: List<RecurringBill> = emptyList(),
  val overspendAlerts: List<OverspendAlert> = emptyList(),
  val categoryBudgets: List<CategoryBudgetInsight> = emptyList(),
  val habits: List<Habit> = emptyList(),
  val currentMonthKey: String = ""
)

data class CategoryAnalyticsDetail(
  val category: String,
  val totalAmount: Double,
  val transactionCount: Int,
  val percentage: Double,
  val color: Color,
  val tintColor: Color
)

data class AnalyticsUiState(
  val periodLabel: String = "Month",
  val periodIncome: Double = 0.0,
  val periodExpense: Double = 0.0,
  val netSavings: Double = 0.0,
  val savingsRate: Double = 0.0,
  val thisMonthExpense: Double = 0.0,
  val lastMonthExpense: Double = 0.0,
  val comparisonPercentage: Double = 0.0,
  val isLower: Boolean = true,
  val topCategory: String = "Food",
  val topCategoryAmount: Double = 0.0,
  val dailyAverage: Double = 0.0,
  val daysElapsed: Int = 20,
  val totalDaysInMonth: Int = 30,
  val projectedMonthEndExpense: Double = 0.0,
  val monthlyAverage: Double = 0.0,
  val transactionCount: Int = 0,
  val donutSegments: List<DonutSegment> = emptyList(),
  val weeklyBars: List<com.example.ui.components.SpendBarItem> = emptyList(),
  val categoryDetails: List<CategoryAnalyticsDetail> = emptyList(),
  val monthOverMonthInsight: MonthOverMonthInsight? = null,
  val categoryBudgets: List<CategoryBudgetInsight> = emptyList(),
  val overspendAlerts: List<OverspendAlert> = emptyList()
)

sealed class BachatUiEvent {
  data class ShowUndoSnackbar(val message: String, val onUndo: () -> Unit) : BachatUiEvent()
  data class ShowToast(val message: String) : BachatUiEvent()
}

class BachatViewModel(application: Application) : AndroidViewModel(application) {

  private val repository: BachatRepository
  private val settingsManager: AppSettingsManager = AppSettingsManager(application)

  val allGoals: StateFlow<List<Goal>>
  val allTransactions: StateFlow<List<Transaction>>
  val allCategories: StateFlow<List<CategoryItem>>
  val expenseCategories: StateFlow<List<CategoryItem>>
  val incomeCategories: StateFlow<List<CategoryItem>>
  val appSettings: StateFlow<AppSettings>
  val allRecurringBills: StateFlow<List<RecurringBill>>
  val activeRecurringBills: StateFlow<List<RecurringBill>>
  val allHabits: StateFlow<List<Habit>>
  val activeHabits: StateFlow<List<Habit>>

  private val _filterState = MutableStateFlow(FilterState())
  val filterState: StateFlow<FilterState> = _filterState

  private val _selectedTab = MutableStateFlow(0) // 0: Analytics, 1: Activity
  val selectedTab: StateFlow<Int> = _selectedTab

  private val _uiEvents = MutableSharedFlow<BachatUiEvent>()
  val uiEvents: SharedFlow<BachatUiEvent> = _uiEvents.asSharedFlow()

  // Failed PIN attempts & lockout state
  private val _failedPinAttempts = MutableStateFlow(0)
  val failedPinAttempts: StateFlow<Int> = _failedPinAttempts

  private val _pinLockoutUntil = MutableStateFlow(0L)
  val pinLockoutUntil: StateFlow<Long> = _pinLockoutUntil

  // Soft-deleted item caches for Undo
  private var lastDeletedTransaction: Transaction? = null
  private var lastDeletedGoal: Goal? = null
  private var lastDeletedHabit: Habit? = null

  init {
    val db = BachatDatabase.getDatabase(application, viewModelScope)
    repository = BachatRepository(
      db.transactionDao(),
      db.goalDao(),
      db.categoryDao(),
      db.recurringBillDao(),
      db.habitDao()
    )

    allGoals = repository.allGoals.stateIn(
      viewModelScope,
      SharingStarted.WhileSubscribed(5000),
      emptyList()
    )
    allTransactions = repository.allTransactions.stateIn(
      viewModelScope,
      SharingStarted.WhileSubscribed(5000),
      emptyList()
    )
    allCategories = repository.allCategories.stateIn(
      viewModelScope,
      SharingStarted.WhileSubscribed(5000),
      emptyList()
    )
    expenseCategories = allCategories.map { list ->
      list.filter { it.type == TransactionType.EXPENSE }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    incomeCategories = allCategories.map { list ->
      list.filter { it.type == TransactionType.INCOME }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    allRecurringBills = repository.allRecurringBills.stateIn(
      viewModelScope,
      SharingStarted.WhileSubscribed(5000),
      emptyList()
    )

    activeRecurringBills = repository.activeRecurringBills.stateIn(
      viewModelScope,
      SharingStarted.WhileSubscribed(5000),
      emptyList()
    )

    allHabits = repository.allHabits.stateIn(
      viewModelScope,
      SharingStarted.WhileSubscribed(5000),
      emptyList()
    )

    activeHabits = repository.activeHabits.stateIn(
      viewModelScope,
      SharingStarted.WhileSubscribed(5000),
      emptyList()
    )

    appSettings = settingsManager.settingsFlow.stateIn(
      viewModelScope,
      SharingStarted.WhileSubscribed(5000),
      AppSettings()
    )

    viewModelScope.launch {
      try {
        combine(repository.allHabits, settingsManager.settingsFlow) { habits, settings ->
          val signature = habits.map {
            listOf(
              it.id,
              it.reminderEnabled,
              it.isPaused,
              it.reminderHour,
              it.reminderMinute,
              it.reminderFrequencyType,
              it.intervalHours,
              it.windowEndHour,
              it.windowEndMinute
            )
          } to settings.habitRemindersEnabled
          Triple(signature, habits, settings.habitRemindersEnabled)
        }
          .distinctUntilChanged { old, new -> old.first == new.first }
          .collectLatest { (_, habits, globalEnabled) ->
            HabitReminderScheduler.rescheduleAll(application, habits, globalEnabled)
          }
      } catch (_: Exception) {
      }
    }
  }

  fun refreshHabitReminders() {
    viewModelScope.launch {
      try {
        val habits = repository.allHabits.first()
        val settings = settingsManager.settingsFlow.first()
        HabitReminderScheduler.rescheduleAll(
          getApplication(),
          habits,
          settings.habitRemindersEnabled
        )
      } catch (_: Exception) {
      }
    }
  }

  // Recurring Bills Management
  fun addRecurringBill(
    title: String,
    amount: Double,
    category: String,
    dueDayOfMonth: Int,
    cadence: String = "Monthly",
    accountTag: String = "UPI",
    note: String = "",
    isAutoPay: Boolean = false
  ) {
    viewModelScope.launch {
      val bill = RecurringBill(
        title = title,
        amount = amount,
        category = category,
        dueDayOfMonth = dueDayOfMonth,
        cadence = cadence,
        accountTag = accountTag,
        note = note,
        isAutoPay = isAutoPay
      )
      repository.insertRecurringBill(bill)
      _uiEvents.emit(BachatUiEvent.ShowToast("Recurring bill '$title' added"))
    }
  }

  fun updateRecurringBill(bill: RecurringBill) {
    viewModelScope.launch {
      repository.updateRecurringBill(bill)
      _uiEvents.emit(BachatUiEvent.ShowToast("Bill '${bill.title}' updated"))
    }
  }

  fun deleteRecurringBill(bill: RecurringBill) {
    viewModelScope.launch {
      repository.deleteRecurringBill(bill)
      _uiEvents.emit(BachatUiEvent.ShowToast("Bill '${bill.title}' deleted"))
    }
  }

  private fun notifyWidgets() {
    val ctx = getApplication<Application>()
    com.example.ui.widget.BachatDonutWidgetProvider.notifyDataChanged(ctx)
    com.example.ui.widget.BachatBalanceWidgetProvider.notifyDataChanged(ctx)
  }

  fun toggleRecurringBillPaused(bill: RecurringBill) {
    viewModelScope.launch {
      val updated = bill.copy(isPaused = !bill.isPaused)
      repository.updateRecurringBill(updated)
      _uiEvents.emit(
        BachatUiEvent.ShowToast(
          if (updated.isPaused) "Paused '${bill.title}'" else "Resumed '${bill.title}'"
        )
      )
    }
  }

  fun payRecurringBill(bill: RecurringBill, createExpenseTransaction: Boolean = true) {
    viewModelScope.launch {
      val now = Calendar.getInstance()
      val periodKey = bill.currentPeriodKey(now)
      repository.markRecurringBillPaid(bill.id, periodKey)

      if (createExpenseTransaction) {
        val tx = Transaction(
          title = bill.title,
          amount = bill.amount,
          type = TransactionType.EXPENSE,
          category = bill.category,
          accountTag = bill.accountTag,
          timestamp = System.currentTimeMillis(),
          isAuto = false,
          isSecret = false,
          note = bill.note.ifBlank { "Recurring Bill: ${bill.title}" }
        )
        repository.insertTransaction(tx)
        notifyWidgets()
      }
      _uiEvents.emit(BachatUiEvent.ShowToast("Marked '${bill.title}' as paid & recorded"))
    }
  }

  // Habit Tracker Management
  fun addHabit(
    title: String,
    category: String = "Health",
    iconName: String = "FitnessCenter",
    colorHex: Long = 0xFF10B981,
    reminderHour: Int = 8,
    reminderMinute: Int = 0,
    reminderEnabled: Boolean = true,
    reminderFrequencyType: String = Habit.FREQUENCY_DAILY,
    intervalHours: Int = 1,
    windowEndHour: Int = 22,
    windowEndMinute: Int = 0
  ) {
    viewModelScope.launch {
      val habit = Habit(
        title = title,
        category = category,
        iconName = iconName,
        colorHex = colorHex,
        reminderHour = reminderHour,
        reminderMinute = reminderMinute,
        reminderEnabled = reminderEnabled,
        reminderFrequencyType = reminderFrequencyType,
        intervalHours = intervalHours,
        windowEndHour = windowEndHour,
        windowEndMinute = windowEndMinute
      )
      val insertedId = repository.insertHabit(habit)
      val saved = habit.copy(id = insertedId)
      if (appSettings.value.habitRemindersEnabled && saved.reminderEnabled) {
        HabitReminderScheduler.scheduleHabitReminder(getApplication(), saved)
      }
      _uiEvents.emit(BachatUiEvent.ShowToast("Habit '$title' added"))
    }
  }

  fun updateHabit(habit: Habit) {
    viewModelScope.launch {
      repository.updateHabit(habit)
      if (appSettings.value.habitRemindersEnabled && habit.reminderEnabled && !habit.isPaused) {
        HabitReminderScheduler.scheduleHabitReminder(getApplication(), habit)
      } else {
        HabitReminderScheduler.cancelHabitReminder(getApplication(), habit.id)
      }
      _uiEvents.emit(BachatUiEvent.ShowToast("Habit '${habit.title}' updated"))
    }
  }

  fun deleteHabit(habit: Habit) {
    viewModelScope.launch {
      lastDeletedHabit = habit
      repository.deleteHabit(habit)
      HabitReminderScheduler.cancelHabitReminder(getApplication(), habit.id)
      _uiEvents.emit(
        BachatUiEvent.ShowUndoSnackbar(
          message = "Habit '${habit.title}' deleted",
          onUndo = {
            viewModelScope.launch {
              lastDeletedHabit?.let { deleted ->
                val newId = repository.insertHabit(deleted)
                val restored = deleted.copy(id = newId)
                if (appSettings.value.habitRemindersEnabled && restored.reminderEnabled && !restored.isPaused) {
                  HabitReminderScheduler.scheduleHabitReminder(getApplication(), restored)
                }
              }
              lastDeletedHabit = null
            }
          }
        )
      )
    }
  }

  fun toggleHabitCompletedToday(habit: Habit) {
    viewModelScope.launch {
      val now = Calendar.getInstance()
      val updated = habit.withToggledToday(now)
      repository.updateHabit(updated)
      if (updated.isCompletedToday(now)) {
        dismissHabitNotificationAndFollowUp(updated.id)
      }
      val msg = if (updated.isIntervalHabit()) {
        val done = updated.todayCheckInCount(now)
        val target = updated.targetCompletionsPerDay()
        when {
          done == 0 -> "Reset '${habit.title}' for today"
          done >= target -> "Completed '${habit.title}' ($done/$target today)!"
          else -> "Logged '${habit.title}' ($done/$target today)"
        }
      } else if (updated.isCompletedToday(now)) {
        val streak = updated.currentStreak(now)
        if (streak > 1) "Completed '${habit.title}'! ${streak}d streak" else "Completed '${habit.title}' today!"
      } else {
        "Unmarked '${habit.title}'"
      }
      _uiEvents.emit(BachatUiEvent.ShowToast(msg))
    }
  }

  fun markHabitCompletedToday(habit: Habit) {
    viewModelScope.launch {
      val now = Calendar.getInstance()
      val updated = habit.withCompletedToday(now)
      repository.updateHabit(updated)
      dismissHabitNotificationAndFollowUp(updated.id)
      if (appSettings.value.habitRemindersEnabled && updated.reminderEnabled && !updated.isPaused) {
        HabitReminderScheduler.scheduleHabitReminder(
          getApplication(),
          updated,
          nowMillis = System.currentTimeMillis() + 60_000L
        )
      }
      val msg = if (updated.isIntervalHabit()) {
        val done = updated.todayCheckInCount(now)
        val target = updated.targetCompletionsPerDay()
        "Completed '${habit.title}' ($done/$target today)"
      } else {
        val streak = updated.currentStreak(now)
        if (streak > 1) "Completed '${habit.title}'! ${streak}d streak" else "Completed '${habit.title}' today!"
      }
      _uiEvents.emit(BachatUiEvent.ShowToast(msg))
    }
  }

  fun snoozeHabitNotCompleted(habit: Habit) {
    viewModelScope.launch {
      val ctx = getApplication<Application>()
      try {
        NotificationManagerCompat.from(ctx).cancel(HabitReminderScheduler.notificationIdFor(habit.id))
      } catch (_: SecurityException) {
      }
      if (appSettings.value.habitRemindersEnabled && habit.reminderEnabled && !habit.isPaused) {
        HabitReminderScheduler.scheduleFollowUpReminder(ctx, habit.id)
      }
      _uiEvents.emit(BachatUiEvent.ShowToast("Okay! We'll remind you about '${habit.title}' in 15 min"))
    }
  }

  private fun dismissHabitNotificationAndFollowUp(habitId: Long) {
    val ctx = getApplication<Application>()
    HabitReminderScheduler.cancelFollowUpReminder(ctx, habitId)
    try {
      NotificationManagerCompat.from(ctx).cancel(HabitReminderScheduler.notificationIdFor(habitId))
    } catch (_: SecurityException) {
    }
  }

  fun toggleHabitPaused(habit: Habit) {
    viewModelScope.launch {
      val updated = habit.copy(isPaused = !habit.isPaused)
      repository.updateHabit(updated)
      if (appSettings.value.habitRemindersEnabled && updated.reminderEnabled && !updated.isPaused) {
        HabitReminderScheduler.scheduleHabitReminder(getApplication(), updated)
      } else {
        HabitReminderScheduler.cancelHabitReminder(getApplication(), updated.id)
      }
      _uiEvents.emit(
        BachatUiEvent.ShowToast(
          if (updated.isPaused) "Paused '${habit.title}'" else "Resumed '${habit.title}'"
        )
      )
    }
  }

  fun setTab(index: Int) {
    _selectedTab.value = index
  }

  fun updateFilter(update: FilterState.() -> FilterState) {
    _filterState.value = _filterState.value.update()
  }

  fun resetFilter() {
    _filterState.value = FilterState()
  }

  // Category management
  fun addCategory(name: String, type: TransactionType, iconName: String, colorHex: Long) {
    viewModelScope.launch {
      val cat = CategoryItem(
        name = name,
        type = type,
        iconName = iconName,
        colorHex = colorHex,
        isDefault = false
      )
      repository.insertCategory(cat)
      _uiEvents.emit(BachatUiEvent.ShowToast("Category '$name' created"))
    }
  }

  fun updateCategory(category: CategoryItem, oldName: String? = null) {
    viewModelScope.launch {
      repository.updateCategory(category, oldName)
      notifyWidgets()
      _uiEvents.emit(BachatUiEvent.ShowToast("Category '${category.name}' updated"))
    }
  }

  fun deleteCategory(category: CategoryItem) {
    viewModelScope.launch {
      repository.deleteCategory(category)
      if (_dashboardDonutCategory.value.equals(category.name, ignoreCase = true)) {
        _dashboardDonutCategory.value = "All"
      }
      if (_filterState.value.category.equals(category.name, ignoreCase = true)) {
        _filterState.value = _filterState.value.copy(category = "All")
      }
      notifyWidgets()
      _uiEvents.emit(BachatUiEvent.ShowToast("Category '${category.name}' removed"))
    }
  }

  fun resetCategoriesToDefault() {
    viewModelScope.launch {
      repository.resetCategoriesToDefault()
      notifyWidgets()
      _uiEvents.emit(BachatUiEvent.ShowToast("Categories restored to default"))
    }
  }

  // App Settings actions
  fun setThemeMode(mode: AppThemeMode) {
    viewModelScope.launch {
      settingsManager.setThemeMode(mode)
    }
  }

  fun setSecretLockEnabled(enabled: Boolean) {
    viewModelScope.launch {
      settingsManager.setSecretLockEnabled(enabled)
    }
  }

  fun setPinHash(pin: String) {
    viewModelScope.launch {
      settingsManager.setPinHash(PinSecurity.hashPin(pin))
      settingsManager.setSecretLockEnabled(true)
    }
  }

  fun clearPin() {
    viewModelScope.launch {
      settingsManager.setPinHash("")
      settingsManager.setSecretLockEnabled(false)
      settingsManager.setUseBiometric(false)
      _uiEvents.emit(BachatUiEvent.ShowToast("Security PIN removed"))
    }
  }

  fun setUseBiometric(enabled: Boolean) {
    viewModelScope.launch {
      settingsManager.setUseBiometric(enabled)
    }
  }

  fun setGoalAlertsEnabled(enabled: Boolean) {
    viewModelScope.launch {
      settingsManager.setGoalAlertsEnabled(enabled)
    }
  }

  fun setShowGoalsOnDashboard(enabled: Boolean) {
    viewModelScope.launch {
      settingsManager.setShowGoalsOnDashboard(enabled)
    }
  }

  fun setShowBillsOnDashboard(enabled: Boolean) {
    viewModelScope.launch {
      settingsManager.setShowBillsOnDashboard(enabled)
    }
  }

  fun setShowHabitsOnDashboard(enabled: Boolean) {
    viewModelScope.launch {
      settingsManager.setShowHabitsOnDashboard(enabled)
    }
  }

  fun setHabitRemindersEnabled(enabled: Boolean) {
    viewModelScope.launch {
      settingsManager.setHabitRemindersEnabled(enabled)
      HabitReminderScheduler.rescheduleAll(getApplication(), allHabits.value, enabled)
    }
  }

  // Verify PIN with lockout logic
  fun verifyPin(enteredPin: String, onSuccess: () -> Unit, onFail: () -> Unit) {
    val now = System.currentTimeMillis()
    if (now < _pinLockoutUntil.value) {
      val secondsLeft = ((_pinLockoutUntil.value - now) / 1000).coerceAtLeast(1)
      viewModelScope.launch {
        _uiEvents.emit(BachatUiEvent.ShowToast("Too many failed attempts. Try again in $secondsLeft seconds"))
      }
      onFail()
      return
    }

    val storedPin = appSettings.value.pinHash
    if (PinSecurity.verifyPin(enteredPin, storedPin)) {
      _failedPinAttempts.value = 0
      // Automatically upgrade legacy plaintext PINs to salted SHA-256 hash
      if (!PinSecurity.isHashed(storedPin)) {
        viewModelScope.launch {
          settingsManager.setPinHash(PinSecurity.hashPin(enteredPin))
        }
      }
      onSuccess()
    } else {
      val attempts = _failedPinAttempts.value + 1
      _failedPinAttempts.value = attempts
      if (attempts >= 3) {
        _pinLockoutUntil.value = System.currentTimeMillis() + 30_000L // 30s lockout
        _failedPinAttempts.value = 0
        viewModelScope.launch {
          _uiEvents.emit(BachatUiEvent.ShowToast("3 failed attempts. Locked for 30 seconds."))
        }
      } else {
        viewModelScope.launch {
          _uiEvents.emit(BachatUiEvent.ShowToast("Incorrect PIN. Attempt $attempts of 3"))
        }
      }
      onFail()
    }
  }

  // Dashboard filter state for the Donut Widget
  private val _dashboardDonutPeriod = MutableStateFlow(TimePeriod.MONTH)
  val dashboardDonutPeriod: StateFlow<TimePeriod> = _dashboardDonutPeriod

  private val _dashboardDonutCategory = MutableStateFlow("All")
  val dashboardDonutCategory: StateFlow<String> = _dashboardDonutCategory

  fun setDashboardDonutPeriod(period: TimePeriod) {
    _dashboardDonutPeriod.value = period
  }

  fun setDashboardDonutCategory(category: String) {
    _dashboardDonutCategory.value = category
  }

  // Category Budgets & Overspend Alerts Flow
  val categoryBudgetInsights: StateFlow<List<CategoryBudgetInsight>> = combine(
    allTransactions,
    allGoals,
    allCategories
  ) { transactions, goals, categories ->
    val nonSecretExpenses = transactions.filter { !it.isSecret && it.type == TransactionType.EXPENSE }
    val goalMap = goals.associateBy { it.category.lowercase() }
    val relevantCategories = if (goals.isNotEmpty()) {
      goals.map { it.category }
    } else {
      val expCats = categories.filter { it.type == TransactionType.EXPENSE }.map { it.name }
      if (expCats.isNotEmpty()) expCats else listOf("Food", "Housing", "Transport", "Shopping", "Entertainment", "Personal/Health")
    }

    relevantCategories.distinctBy { it.lowercase() }.map { catName ->
      val goal = goalMap[catName.lowercase()]
      val periodStart = goalPeriodStartMillis(goal?.cadence ?: "monthly")
      val spent = nonSecretExpenses
        .filter { it.category.equals(catName, ignoreCase = true) && it.timestamp >= periodStart }
        .sumOf { it.amount }
      val limit = goal?.targetAmount ?: 5000.0
      val remaining = (limit - spent).coerceAtLeast(0.0)
      val pct = if (limit > 0) (spent / limit) * 100.0 else 0.0

      val status = when {
        spent >= limit -> GoalStatus.OVER_BUDGET
        spent >= 0.8 * limit -> GoalStatus.NEAR_LIMIT
        else -> GoalStatus.ON_TRACK
      }

      CategoryBudgetInsight(
        category = catName,
        budgetLimit = limit,
        spentAmount = spent,
        remainingAmount = remaining,
        percentageUsed = pct,
        status = status,
        goalId = goal?.id
      )
    }.sortedByDescending { it.percentageUsed }
  }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

  val overspendAlerts: StateFlow<List<OverspendAlert>> = categoryBudgetInsights.map { insights ->
    insights.filter { it.percentageUsed >= 80.0 }.map { insight ->
      OverspendAlert(
        category = insight.category,
        budgetLimit = insight.budgetLimit,
        spentAmount = insight.spentAmount,
        overspendAmount = (insight.spentAmount - insight.budgetLimit).coerceAtLeast(0.0),
        percentageUsed = insight.percentageUsed,
        isExceeded = insight.percentageUsed >= 100.0
      )
    }
  }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

  // Month-over-Month Insights Flow
  val monthOverMonthInsight: StateFlow<MonthOverMonthInsight> = combine(
    allTransactions,
    allCategories
  ) { transactions, _ ->
    val validTx = transactions.filter { !it.isSecret && it.type == TransactionType.EXPENSE }
    val now = Calendar.getInstance()
    val totalDaysInThisMonth = now.getActualMaximum(Calendar.DAY_OF_MONTH)
    val daysElapsed = now.get(Calendar.DAY_OF_MONTH).coerceAtLeast(1)

    val thisMonthStart = Calendar.getInstance().apply {
      set(Calendar.DAY_OF_MONTH, 1)
      set(Calendar.HOUR_OF_DAY, 0)
      set(Calendar.MINUTE, 0)
      set(Calendar.SECOND, 0)
      set(Calendar.MILLISECOND, 0)
    }.timeInMillis

    val lastMonthStart = Calendar.getInstance().apply {
      add(Calendar.MONTH, -1)
      set(Calendar.DAY_OF_MONTH, 1)
      set(Calendar.HOUR_OF_DAY, 0)
      set(Calendar.MINUTE, 0)
      set(Calendar.SECOND, 0)
      set(Calendar.MILLISECOND, 0)
    }.timeInMillis

    val lastMonthEnd = thisMonthStart - 1
    val lastMonthCal = Calendar.getInstance().apply { add(Calendar.MONTH, -1) }
    val totalDaysInLastMonth = lastMonthCal.getActualMaximum(Calendar.DAY_OF_MONTH)

    val thisMonthTx = validTx.filter { it.timestamp >= thisMonthStart }
    val lastMonthTx = validTx.filter { it.timestamp in lastMonthStart..lastMonthEnd }

    val thisMonthTotal = thisMonthTx.sumOf { it.amount }
    val lastMonthTotal = lastMonthTx.sumOf { it.amount }
    val diffAmount = thisMonthTotal - lastMonthTotal
    val percentageChange = if (lastMonthTotal > 0) {
      kotlin.math.abs(diffAmount) / lastMonthTotal * 100.0
    } else 0.0
    val isLower = thisMonthTotal <= lastMonthTotal

    val thisMonthDailyAvg = if (daysElapsed > 0) thisMonthTotal / daysElapsed else 0.0
    val lastMonthDailyAvg = if (totalDaysInLastMonth > 0) lastMonthTotal / totalDaysInLastMonth else 0.0
    val projectedMonthEndTotal = thisMonthDailyAvg * totalDaysInThisMonth

    // Find Peak Spend Day in This Month
    val dayExpenses = thisMonthTx.groupBy {
      val c = Calendar.getInstance().apply { timeInMillis = it.timestamp }
      c.get(Calendar.DAY_OF_MONTH)
    }
    val peakEntry = dayExpenses.maxByOrNull { entry -> entry.value.sumOf { it.amount } }
    var peakDayLabel = ""
    var peakDayAmount = 0.0
    if (peakEntry != null) {
      val peakCal = Calendar.getInstance().apply { set(Calendar.DAY_OF_MONTH, peakEntry.key) }
      val sdf = SimpleDateFormat("EEE, MMM d", Locale.getDefault())
      peakDayLabel = sdf.format(peakCal.time)
      peakDayAmount = peakEntry.value.sumOf { it.amount }
    }

    // Compute Category Shifts
    val thisMonthByCat = thisMonthTx.groupBy { it.category }
    val lastMonthByCat = lastMonthTx.groupBy { it.category }
    val allDistinctCats = (thisMonthByCat.keys + lastMonthByCat.keys).distinct()

    val categoryShifts = allDistinctCats.mapNotNull { cat ->
      val currentAmt = thisMonthByCat[cat]?.sumOf { it.amount } ?: 0.0
      val lastAmt = lastMonthByCat[cat]?.sumOf { it.amount } ?: 0.0
      val shiftDiff = currentAmt - lastAmt
      if (currentAmt == 0.0 && lastAmt == 0.0) null
      else {
        val pct = if (lastAmt > 0) kotlin.math.abs(shiftDiff) / lastAmt * 100.0 else 100.0
        CategoryShift(
          category = cat,
          currentMonthAmount = currentAmt,
          lastMonthAmount = lastAmt,
          diffAmount = shiftDiff,
          percentageChange = pct,
          isIncrease = shiftDiff > 0
        )
      }
    }.sortedByDescending { kotlin.math.abs(it.diffAmount) }

    // Dynamic smart takeaways
    val takeaways = mutableListOf<String>()
    if (isLower && percentageChange > 0) {
      takeaways.add("Spending is trending ${percentageChange.toInt()}% lower than last month.")
    } else if (percentageChange > 0) {
      takeaways.add("Spending is up ${percentageChange.toInt()}% compared to last month.")
    }

    if (peakDayLabel.isNotBlank()) {
      takeaways.add("Highest spending day was $peakDayLabel with ₹${peakDayAmount.toInt()}.")
    }

    val topIncreasedCat = categoryShifts.firstOrNull { it.isIncrease }
    if (topIncreasedCat != null && topIncreasedCat.percentageChange > 5) {
      takeaways.add("${topIncreasedCat.category} increased by ${topIncreasedCat.percentageChange.toInt()}% vs last month.")
    }

    MonthOverMonthInsight(
      thisMonthTotal = thisMonthTotal,
      lastMonthTotal = lastMonthTotal,
      diffAmount = diffAmount,
      percentageChange = percentageChange,
      isLower = isLower,
      thisMonthDailyAvg = thisMonthDailyAvg,
      lastMonthDailyAvg = lastMonthDailyAvg,
      projectedMonthEndTotal = projectedMonthEndTotal,
      peakSpendDayLabel = peakDayLabel,
      peakSpendDayAmount = peakDayAmount,
      categoryShifts = categoryShifts,
      keyTakeaways = takeaways
    )
  }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), MonthOverMonthInsight())

  // Dashboard calculation
  val dashboardState: StateFlow<DashboardUiState> = combine(
    allTransactions,
    allGoals,
    allCategories,
    activeRecurringBills,
    overspendAlerts,
    categoryBudgetInsights,
    _dashboardDonutPeriod,
    _dashboardDonutCategory,
    allHabits
  ) { args: Array<Any> ->
    @Suppress("UNCHECKED_CAST")
    val transactions = args[0] as List<Transaction>
    @Suppress("UNCHECKED_CAST")
    val goals = args[1] as List<Goal>
    @Suppress("UNCHECKED_CAST")
    val categories = args[2] as List<CategoryItem>
    @Suppress("UNCHECKED_CAST")
    val bills = args[3] as List<RecurringBill>
    @Suppress("UNCHECKED_CAST")
    val alerts = args[4] as List<OverspendAlert>
    @Suppress("UNCHECKED_CAST")
    val budgetInsights = args[5] as List<CategoryBudgetInsight>
    val donutPeriod = args[6] as TimePeriod
    val donutCategory = args[7] as String
    @Suppress("UNCHECKED_CAST")
    val habits = args[8] as List<Habit>

    val categoryColorMap = categories.associate { it.name.lowercase() to Color(it.colorHex) }

    val startOfToday = Calendar.getInstance().apply {
      set(Calendar.HOUR_OF_DAY, 0)
      set(Calendar.MINUTE, 0)
      set(Calendar.SECOND, 0)
      set(Calendar.MILLISECOND, 0)
    }.timeInMillis

    val startOfWeek = Calendar.getInstance().apply {
      set(Calendar.DAY_OF_WEEK, firstDayOfWeek)
      set(Calendar.HOUR_OF_DAY, 0)
      set(Calendar.MINUTE, 0)
      set(Calendar.SECOND, 0)
      set(Calendar.MILLISECOND, 0)
    }.timeInMillis

    val startOfMonth = Calendar.getInstance().apply {
      set(Calendar.DAY_OF_MONTH, 1)
      set(Calendar.HOUR_OF_DAY, 0)
      set(Calendar.MINUTE, 0)
      set(Calendar.SECOND, 0)
      set(Calendar.MILLISECOND, 0)
    }.timeInMillis

    val validTx = transactions.filter { !it.isSecret }

    val totalIncome = validTx.filter { it.type == TransactionType.INCOME }.sumOf { it.amount }
    val totalExpense = validTx.filter { it.type == TransactionType.EXPENSE }.sumOf { it.amount }
    val totalBalance = totalIncome - totalExpense

    val todayExpense = validTx.filter {
      it.type == TransactionType.EXPENSE && it.timestamp >= startOfToday
    }.sumOf { it.amount }

    val weekExpense = validTx.filter {
      it.type == TransactionType.EXPENSE && it.timestamp >= startOfWeek
    }.sumOf { it.amount }

    val monthExpense = validTx.filter {
      it.type == TransactionType.EXPENSE && it.timestamp >= startOfMonth
    }.sumOf { it.amount }

    val todayTxList = validTx.filter { it.timestamp >= startOfToday }

    val topGoal = goals.firstOrNull()
    var topGoalSpent = 0.0
    if (topGoal != null) {
      val goalPeriodStart = goalPeriodStartMillis(topGoal.cadence)
      topGoalSpent = validTx.filter {
        it.type == TransactionType.EXPENSE &&
        it.category.equals(topGoal.category, ignoreCase = true) &&
        it.timestamp >= goalPeriodStart
      }.sumOf { it.amount }
    }

    // Compute Donut Segment data for the Dashboard Donut Widget
    val donutFilteredTx = validTx.filter { tx ->
      val inTime = when (donutPeriod) {
        TimePeriod.TODAY -> tx.timestamp >= startOfToday
        TimePeriod.WEEK -> tx.timestamp >= startOfWeek
        TimePeriod.MONTH -> tx.timestamp >= startOfMonth
        TimePeriod.ALL -> true
        TimePeriod.CUSTOM -> true
      }
      val inCat = if (donutCategory == "All" || donutCategory.isBlank()) true else tx.category.equals(donutCategory, ignoreCase = true)
      inTime && inCat
    }

    val donutExpenses = donutFilteredTx.filter { it.type == TransactionType.EXPENSE }
    val donutTotalSpent = donutExpenses.sumOf { it.amount }

    val defaultPalette = listOf(
      Pair(BachatAccentIndigo, BachatAccentIndigoTint),
      Pair(BachatDanger, BachatDangerTint),
      Pair(BachatSuccess, BachatSuccessTint),
      Pair(BachatWarning, BachatWarningTint),
      Pair(Color(0xFF8B5CF6), Color(0xFF8B5CF6).copy(alpha = 0.15f)),
      Pair(Color(0xFF06B6D4), Color(0xFF06B6D4).copy(alpha = 0.15f)),
      Pair(Color(0xFFEC4899), Color(0xFFEC4899).copy(alpha = 0.15f))
    )

    val expenseByCategory = donutExpenses.groupBy { it.category }
    val sortedCategoryEntries = expenseByCategory.entries.sortedByDescending { it.value.sumOf { tx -> tx.amount } }
    val totalExpenseForBreakdown = if (donutTotalSpent > 0) donutTotalSpent else 1.0

    val donutSegments = sortedCategoryEntries.mapIndexed { index, entry ->
      val catAmount = entry.value.sumOf { it.amount }
      val customColor = categoryColorMap[entry.key.lowercase()]
      val color = customColor ?: defaultPalette[index % defaultPalette.size].first
      val tint = customColor?.copy(alpha = 0.15f) ?: defaultPalette[index % defaultPalette.size].second
      val pct = (catAmount / totalExpenseForBreakdown) * 100.0
      DonutSegment(
        category = entry.key,
        amount = catAmount,
        percentage = pct,
        color = color,
        tintColor = tint
      )
    }

    val donutTopCategory = sortedCategoryEntries.firstOrNull()?.key ?: ""

    val now = Calendar.getInstance()
    val currentMonthKey = String.format(Locale.US, "%d-%02d", now.get(Calendar.YEAR), now.get(Calendar.MONTH) + 1)

    // Dashboard only surfaces bills that are unpaid for their current period and due in <= 2 days or overdue
    val dashboardBills = bills.filter { bill ->
      if (bill.isPaused) return@filter false
      if (bill.isPaidForCurrentPeriod(now)) return@filter false
      bill.daysUntilDue(now) <= 2
    }.sortedWith(
      compareBy<RecurringBill> { bill -> bill.daysUntilDue(now) }
    )

    DashboardUiState(
      totalBalance = totalBalance,
      todayExpense = todayExpense,
      weekExpense = weekExpense,
      monthExpense = monthExpense,
      todayTransactions = todayTxList,
      topGoal = topGoal,
      topGoalSpent = topGoalSpent,
      donutPeriod = donutPeriod,
      donutCategory = donutCategory,
      donutTotalExpense = donutTotalSpent,
      donutTopCategory = donutTopCategory,
      donutSegments = donutSegments,
      upcomingBills = dashboardBills,
      overspendAlerts = alerts,
      categoryBudgets = budgetInsights,
      habits = habits,
      currentMonthKey = currentMonthKey
    )
  }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), DashboardUiState())

  // Filtered & Sorted Transactions for History / Activity
  val filteredTransactions: StateFlow<List<Transaction>> = combine(
    allTransactions,
    filterState
  ) { transactions, filter ->
    var filtered = transactions

    // Filter by Visibility
    filtered = when (filter.visibility) {
      VisibilityFilter.STANDARD -> filtered.filter { !it.isSecret }
      VisibilityFilter.SECRET -> filtered.filter { it.isSecret }
    }

    // Filter by Time Period
    val now = Calendar.getInstance()
    val startOfToday = Calendar.getInstance().apply {
      set(Calendar.HOUR_OF_DAY, 0)
      set(Calendar.MINUTE, 0)
      set(Calendar.SECOND, 0)
      set(Calendar.MILLISECOND, 0)
    }.timeInMillis

    val startOfWeek = Calendar.getInstance().apply {
      set(Calendar.DAY_OF_WEEK, firstDayOfWeek)
      set(Calendar.HOUR_OF_DAY, 0)
      set(Calendar.MINUTE, 0)
      set(Calendar.SECOND, 0)
      set(Calendar.MILLISECOND, 0)
    }.timeInMillis

    val startOfMonth = Calendar.getInstance().apply {
      set(Calendar.DAY_OF_MONTH, 1)
      set(Calendar.HOUR_OF_DAY, 0)
      set(Calendar.MINUTE, 0)
      set(Calendar.SECOND, 0)
      set(Calendar.MILLISECOND, 0)
    }.timeInMillis

    filtered = when (filter.timePeriod) {
      TimePeriod.TODAY -> filtered.filter { it.timestamp >= startOfToday }
      TimePeriod.WEEK -> filtered.filter { it.timestamp >= startOfWeek }
      TimePeriod.MONTH -> filtered.filter { it.timestamp >= startOfMonth }
      TimePeriod.ALL -> filtered
      TimePeriod.CUSTOM -> filtered.filter {
        it.timestamp in filter.customStartDate..filter.customEndDate
      }
    }

    // Filter by Account Tag
    if (filter.accountTag != AccountTag.ALL) {
      filtered = filtered.filter { it.accountTag.equals(filter.accountTag.displayName, ignoreCase = true) }
    }

    // Filter by Transaction Type
    if (filter.transactionType == "EXPENSE") {
      filtered = filtered.filter { it.type == TransactionType.EXPENSE }
    } else if (filter.transactionType == "INCOME") {
      filtered = filtered.filter { it.type == TransactionType.INCOME }
    }

    // Filter by Category
    if (filter.category != "All" && filter.category.isNotBlank()) {
      filtered = filtered.filter { it.category.equals(filter.category, ignoreCase = true) }
    }

    // Sort by Field & Direction
    when (filter.sortField) {
      SortField.DATE -> {
        filtered = if (filter.sortDirection == SortDirection.DESC) {
          filtered.sortedByDescending { it.timestamp }
        } else {
          filtered.sortedBy { it.timestamp }
        }
      }
      SortField.AMOUNT -> {
        filtered = if (filter.sortDirection == SortDirection.DESC) {
          filtered.sortedByDescending { it.amount }
        } else {
          filtered.sortedBy { it.amount }
        }
      }
    }

    filtered
  }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

  // Analytics tab calculation - dynamically computed from active FilterState & Categories
  val analyticsState: StateFlow<AnalyticsUiState> = combine(
    allTransactions,
    filterState,
    allCategories,
    monthOverMonthInsight,
    categoryBudgetInsights,
    overspendAlerts
  ) { args: Array<Any> ->
    @Suppress("UNCHECKED_CAST")
    val transactions = args[0] as List<Transaction>
    val filter = args[1] as FilterState
    @Suppress("UNCHECKED_CAST")
    val categories = args[2] as List<CategoryItem>
    val momInsight = args[3] as MonthOverMonthInsight
    @Suppress("UNCHECKED_CAST")
    val budgetInsights = args[4] as List<CategoryBudgetInsight>
    @Suppress("UNCHECKED_CAST")
    val alerts = args[5] as List<OverspendAlert>

    val categoryColorMap = categories.associate { it.name.lowercase() to Color(it.colorHex) }

    // Filter by Visibility
    var baseTx = when (filter.visibility) {
      VisibilityFilter.STANDARD -> transactions.filter { !it.isSecret }
      VisibilityFilter.SECRET -> transactions.filter { it.isSecret }
    }

    // Filter by Account Tag
    if (filter.accountTag != AccountTag.ALL) {
      baseTx = baseTx.filter { it.accountTag.equals(filter.accountTag.displayName, ignoreCase = true) }
    }

    // Filter by Specific Category if selected
    if (filter.category != "All" && filter.category.isNotBlank()) {
      baseTx = baseTx.filter { it.category.equals(filter.category, ignoreCase = true) }
    }

    // Filter by Transaction Type if specified
    if (filter.transactionType == "EXPENSE") {
      baseTx = baseTx.filter { it.type == TransactionType.EXPENSE }
    } else if (filter.transactionType == "INCOME") {
      baseTx = baseTx.filter { it.type == TransactionType.INCOME }
    }

    var currentStart = 0L
    var currentEnd = Long.MAX_VALUE
    var prevStart = 0L
    var prevEnd = 0L
    var periodLabel = filter.timePeriod.displayName
    var weeklyBars: List<com.example.ui.components.SpendBarItem> = emptyList()

    when (filter.timePeriod) {
      TimePeriod.TODAY -> {
        val startOfToday = Calendar.getInstance().apply {
          set(Calendar.HOUR_OF_DAY, 0)
          set(Calendar.MINUTE, 0)
          set(Calendar.SECOND, 0)
          set(Calendar.MILLISECOND, 0)
        }.timeInMillis

        val endOfToday = Calendar.getInstance().apply {
          set(Calendar.HOUR_OF_DAY, 23)
          set(Calendar.MINUTE, 59)
          set(Calendar.SECOND, 59)
          set(Calendar.MILLISECOND, 999)
        }.timeInMillis

        val startOfYesterday = Calendar.getInstance().apply {
          add(Calendar.DAY_OF_YEAR, -1)
          set(Calendar.HOUR_OF_DAY, 0)
          set(Calendar.MINUTE, 0)
          set(Calendar.SECOND, 0)
          set(Calendar.MILLISECOND, 0)
        }.timeInMillis

        val endOfYesterday = Calendar.getInstance().apply {
          add(Calendar.DAY_OF_YEAR, -1)
          set(Calendar.HOUR_OF_DAY, 23)
          set(Calendar.MINUTE, 59)
          set(Calendar.SECOND, 59)
          set(Calendar.MILLISECOND, 999)
        }.timeInMillis

        currentStart = startOfToday
        currentEnd = endOfToday
        prevStart = startOfYesterday
        prevEnd = endOfYesterday
        periodLabel = "Today"

        val currentHour = Calendar.getInstance().get(Calendar.HOUR_OF_DAY)
        val todayExpenses = baseTx.filter { it.type == TransactionType.EXPENSE && it.timestamp in currentStart..currentEnd }

        weeklyBars = listOf(
          com.example.ui.components.SpendBarItem(
            label = "Morn",
            subLabel = "6a-12p",
            amount = todayExpenses.filter {
              val cal = Calendar.getInstance().apply { timeInMillis = it.timestamp }
              cal.get(Calendar.HOUR_OF_DAY) in 6..11
            }.sumOf { it.amount },
            isHighlighted = currentHour in 6..11
          ),
          com.example.ui.components.SpendBarItem(
            label = "Aft",
            subLabel = "12p-5p",
            amount = todayExpenses.filter {
              val cal = Calendar.getInstance().apply { timeInMillis = it.timestamp }
              cal.get(Calendar.HOUR_OF_DAY) in 12..16
            }.sumOf { it.amount },
            isHighlighted = currentHour in 12..16
          ),
          com.example.ui.components.SpendBarItem(
            label = "Eve",
            subLabel = "5p-9p",
            amount = todayExpenses.filter {
              val cal = Calendar.getInstance().apply { timeInMillis = it.timestamp }
              cal.get(Calendar.HOUR_OF_DAY) in 17..20
            }.sumOf { it.amount },
            isHighlighted = currentHour in 17..20
          ),
          com.example.ui.components.SpendBarItem(
            label = "Night",
            subLabel = "9p-6a",
            amount = todayExpenses.filter {
              val cal = Calendar.getInstance().apply { timeInMillis = it.timestamp }
              val h = cal.get(Calendar.HOUR_OF_DAY)
              h >= 21 || h < 6
            }.sumOf { it.amount },
            isHighlighted = currentHour >= 21 || currentHour < 6
          )
        )
      }

      TimePeriod.WEEK -> {
        val weekCal = Calendar.getInstance().apply {
          set(Calendar.DAY_OF_WEEK, firstDayOfWeek)
          set(Calendar.HOUR_OF_DAY, 0)
          set(Calendar.MINUTE, 0)
          set(Calendar.SECOND, 0)
          set(Calendar.MILLISECOND, 0)
        }
        currentStart = weekCal.timeInMillis
        currentEnd = Calendar.getInstance().apply {
          timeInMillis = currentStart
          add(Calendar.DAY_OF_YEAR, 6)
          set(Calendar.HOUR_OF_DAY, 23)
          set(Calendar.MINUTE, 59)
          set(Calendar.SECOND, 59)
          set(Calendar.MILLISECOND, 999)
        }.timeInMillis

        prevStart = Calendar.getInstance().apply {
          timeInMillis = currentStart
          add(Calendar.DAY_OF_YEAR, -7)
        }.timeInMillis
        prevEnd = currentStart - 1
        periodLabel = "This Week"

        val dayLabels = listOf("Sun", "Mon", "Tue", "Wed", "Thu", "Fri", "Sat")
        val weekExpenses = baseTx.filter { it.type == TransactionType.EXPENSE && it.timestamp in currentStart..currentEnd }

        weeklyBars = (0..6).map { dayOffset ->
          val dayCal = Calendar.getInstance().apply {
            timeInMillis = currentStart
            add(Calendar.DAY_OF_YEAR, dayOffset)
          }
          val dayStart = dayCal.apply {
            set(Calendar.HOUR_OF_DAY, 0)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
          }.timeInMillis
          val dayEnd = dayCal.apply {
            set(Calendar.HOUR_OF_DAY, 23)
            set(Calendar.MINUTE, 59)
            set(Calendar.SECOND, 59)
            set(Calendar.MILLISECOND, 999)
          }.timeInMillis

          val dayNum = dayCal.get(Calendar.DAY_OF_MONTH)
          val dayOfWeekIdx = dayCal.get(Calendar.DAY_OF_WEEK) - 1
          val spend = weekExpenses.filter { it.timestamp in dayStart..dayEnd }.sumOf { it.amount }

          com.example.ui.components.SpendBarItem(
            label = dayLabels.getOrElse(dayOfWeekIdx) { "D" },
            subLabel = "$dayNum",
            amount = spend,
            isHighlighted = dayCal.get(Calendar.DAY_OF_YEAR) == Calendar.getInstance().get(Calendar.DAY_OF_YEAR)
          )
        }
      }

      TimePeriod.MONTH -> {
        val monthCal = Calendar.getInstance().apply {
          set(Calendar.DAY_OF_MONTH, 1)
          set(Calendar.HOUR_OF_DAY, 0)
          set(Calendar.MINUTE, 0)
          set(Calendar.SECOND, 0)
          set(Calendar.MILLISECOND, 0)
        }
        currentStart = monthCal.timeInMillis
        val totalDaysInMonth = Calendar.getInstance().getActualMaximum(Calendar.DAY_OF_MONTH)
        currentEnd = Calendar.getInstance().apply {
          set(Calendar.DAY_OF_MONTH, totalDaysInMonth)
          set(Calendar.HOUR_OF_DAY, 23)
          set(Calendar.MINUTE, 59)
          set(Calendar.SECOND, 59)
          set(Calendar.MILLISECOND, 999)
        }.timeInMillis

        prevStart = Calendar.getInstance().apply {
          add(Calendar.MONTH, -1)
          set(Calendar.DAY_OF_MONTH, 1)
          set(Calendar.HOUR_OF_DAY, 0)
          set(Calendar.MINUTE, 0)
          set(Calendar.SECOND, 0)
          set(Calendar.MILLISECOND, 0)
        }.timeInMillis
        prevEnd = currentStart - 1
        periodLabel = "This Month"

        val currentDay = Calendar.getInstance().get(Calendar.DAY_OF_MONTH)
        val currentWeekIdx = ((currentDay - 1) / 7).coerceIn(0, 4)
        val monthExpenses = baseTx.filter { it.type == TransactionType.EXPENSE && it.timestamp in currentStart..currentEnd }

        weeklyBars = (0..4).map { weekIdx ->
          val startDay = weekIdx * 7 + 1
          val endDay = ((weekIdx + 1) * 7).coerceAtMost(totalDaysInMonth)

          val calStart = Calendar.getInstance().apply {
            set(Calendar.DAY_OF_MONTH, startDay)
            set(Calendar.HOUR_OF_DAY, 0)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
          }.timeInMillis

          val calEnd = Calendar.getInstance().apply {
            set(Calendar.DAY_OF_MONTH, endDay)
            set(Calendar.HOUR_OF_DAY, 23)
            set(Calendar.MINUTE, 59)
            set(Calendar.SECOND, 59)
            set(Calendar.MILLISECOND, 999)
          }.timeInMillis

          val weekSpend = monthExpenses
            .filter { it.timestamp in calStart..calEnd }
            .sumOf { it.amount }

          com.example.ui.components.SpendBarItem(
            label = "W${weekIdx + 1}",
            subLabel = "$startDay-$endDay",
            amount = weekSpend,
            isHighlighted = weekIdx == currentWeekIdx
          )
        }
      }

      TimePeriod.ALL -> {
        currentStart = 0L
        currentEnd = Long.MAX_VALUE
        prevStart = 0L
        prevEnd = 0L
        periodLabel = "All Time"

        val monthNames = listOf("Jan", "Feb", "Mar", "Apr", "May", "Jun", "Jul", "Aug", "Sep", "Oct", "Nov", "Dec")
        weeklyBars = (5 downTo 0).map { monthsAgo ->
          val cal = Calendar.getInstance().apply {
            add(Calendar.MONTH, -monthsAgo)
            set(Calendar.DAY_OF_MONTH, 1)
            set(Calendar.HOUR_OF_DAY, 0)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
          }
          val start = cal.timeInMillis
          val maxDay = cal.getActualMaximum(Calendar.DAY_OF_MONTH)
          val end = Calendar.getInstance().apply {
            timeInMillis = start
            set(Calendar.DAY_OF_MONTH, maxDay)
            set(Calendar.HOUR_OF_DAY, 23)
            set(Calendar.MINUTE, 59)
            set(Calendar.SECOND, 59)
            set(Calendar.MILLISECOND, 999)
          }.timeInMillis

          val mIdx = cal.get(Calendar.MONTH)
          val spend = baseTx.filter { it.type == TransactionType.EXPENSE && it.timestamp in start..end }.sumOf { it.amount }

          com.example.ui.components.SpendBarItem(
            label = monthNames[mIdx],
            subLabel = "${cal.get(Calendar.YEAR)}".takeLast(2),
            amount = spend,
            isHighlighted = monthsAgo == 0
          )
        }
      }

      TimePeriod.CUSTOM -> {
        currentStart = filter.customStartDate
        currentEnd = filter.customEndDate
        val duration = (currentEnd - currentStart).coerceAtLeast(86400000L)
        prevEnd = currentStart - 1
        prevStart = prevEnd - duration
        periodLabel = "Custom Range"

        val segmentDuration = duration / 4
        weeklyBars = (0..3).map { segIdx ->
          val sStart = currentStart + (segIdx * segmentDuration)
          val sEnd = if (segIdx == 3) currentEnd else (sStart + segmentDuration - 1)
          val spend = baseTx.filter { it.type == TransactionType.EXPENSE && it.timestamp in sStart..sEnd }.sumOf { it.amount }

          com.example.ui.components.SpendBarItem(
            label = "P${segIdx + 1}",
            subLabel = "Part ${segIdx + 1}",
            amount = spend,
            isHighlighted = System.currentTimeMillis() in sStart..sEnd
          )
        }
      }
    }

    val currentPeriodTx = baseTx.filter { it.timestamp in currentStart..currentEnd }
    val previousPeriodTx = if (prevStart > 0) baseTx.filter { it.timestamp in prevStart..prevEnd } else emptyList()

    val periodIncome = currentPeriodTx.filter { it.type == TransactionType.INCOME }.sumOf { it.amount }
    val currentPeriodExpense = currentPeriodTx.filter { it.type == TransactionType.EXPENSE }.sumOf { it.amount }
    val previousPeriodExpense = previousPeriodTx.filter { it.type == TransactionType.EXPENSE }.sumOf { it.amount }

    var comparisonPercentage = 0.0
    var isLower = true
    if (previousPeriodExpense > 0) {
      comparisonPercentage = ((previousPeriodExpense - currentPeriodExpense) / previousPeriodExpense) * 100.0
      if (comparisonPercentage < 0) {
        isLower = false
        comparisonPercentage = -comparisonPercentage
      }
    }

    val totalDaysInMonth = Calendar.getInstance().getActualMaximum(Calendar.DAY_OF_MONTH)
    val daysElapsed = when (filter.timePeriod) {
      TimePeriod.TODAY -> 1
      TimePeriod.WEEK -> {
        val cal = Calendar.getInstance()
        val dayOfWeek = cal.get(Calendar.DAY_OF_WEEK)
        dayOfWeek.coerceIn(1, 7)
      }
      TimePeriod.MONTH -> {
        Calendar.getInstance().get(Calendar.DAY_OF_MONTH).coerceAtLeast(1)
      }
      TimePeriod.CUSTOM -> {
        val span = (((currentEnd - currentStart) / (1000 * 60 * 60 * 24)) + 1).coerceAtLeast(1L)
        span.toInt()
      }
      TimePeriod.ALL -> {
        val earliest = currentPeriodTx.minOfOrNull { it.timestamp } ?: (System.currentTimeMillis() - 86400000L)
        val span = (((System.currentTimeMillis() - earliest) / (1000 * 60 * 60 * 24)) + 1).coerceAtLeast(1L)
        span.toInt()
      }
    }

    val amountForAverage = if (filter.transactionType == "INCOME") {
      periodIncome
    } else {
      currentPeriodExpense
    }
    val dailyAvg = if (daysElapsed > 0) amountForAverage / daysElapsed else 0.0
    val monthlyAvg = currentPeriodExpense
    val projectedMonthEnd = dailyAvg * totalDaysInMonth
    val netSavings = periodIncome - currentPeriodExpense
    val savingsRate = if (periodIncome > 0) ((periodIncome - currentPeriodExpense) / periodIncome * 100.0).coerceAtLeast(0.0) else 0.0

    val expenseByCategory = currentPeriodTx
      .filter { it.type == TransactionType.EXPENSE }
      .groupBy { it.category }

    val topEntry = expenseByCategory.entries.maxByOrNull { it.value.sumOf { tx -> tx.amount } }
    val topCatName = topEntry?.key ?: "Food"
    val topCatAmount = topEntry?.value?.sumOf { it.amount } ?: 0.0

    val defaultPalette = listOf(
      Pair(BachatAccentIndigo, BachatAccentIndigoTint),
      Pair(BachatDanger, BachatDangerTint),
      Pair(BachatSuccess, BachatSuccessTint),
      Pair(BachatWarning, BachatWarningTint),
      Pair(Color(0xFF8B5CF6), Color(0xFF8B5CF6).copy(alpha = 0.15f)),
      Pair(Color(0xFF06B6D4), Color(0xFF06B6D4).copy(alpha = 0.15f)),
      Pair(Color(0xFFEC4899), Color(0xFFEC4899).copy(alpha = 0.15f))
    )

    val totalExpenseForBreakdown = if (currentPeriodExpense > 0) currentPeriodExpense else 1.0
    val sortedCategoryEntries = expenseByCategory.entries.sortedByDescending { it.value.sumOf { tx -> tx.amount } }

    val segments = sortedCategoryEntries.mapIndexed { index, entry ->
      val catAmount = entry.value.sumOf { it.amount }
      val customColor = categoryColorMap[entry.key.lowercase()]
      val color = customColor ?: defaultPalette[index % defaultPalette.size].first
      val tint = customColor?.copy(alpha = 0.15f) ?: defaultPalette[index % defaultPalette.size].second
      val pct = (catAmount / totalExpenseForBreakdown) * 100.0
      DonutSegment(
        category = entry.key,
        amount = catAmount,
        percentage = pct,
        color = color,
        tintColor = tint
      )
    }

    val categoryDetails = sortedCategoryEntries.mapIndexed { index, entry ->
      val catAmount = entry.value.sumOf { it.amount }
      val customColor = categoryColorMap[entry.key.lowercase()]
      val color = customColor ?: defaultPalette[index % defaultPalette.size].first
      val tint = customColor?.copy(alpha = 0.15f) ?: defaultPalette[index % defaultPalette.size].second
      val pct = (catAmount / totalExpenseForBreakdown) * 100.0
      CategoryAnalyticsDetail(
        category = entry.key,
        totalAmount = catAmount,
        transactionCount = entry.value.size,
        percentage = pct,
        color = color,
        tintColor = tint
      )
    }

    AnalyticsUiState(
      periodLabel = periodLabel,
      periodIncome = periodIncome,
      periodExpense = currentPeriodExpense,
      netSavings = netSavings,
      savingsRate = savingsRate,
      thisMonthExpense = currentPeriodExpense,
      lastMonthExpense = previousPeriodExpense,
      comparisonPercentage = comparisonPercentage,
      isLower = isLower,
      topCategory = topCatName,
      topCategoryAmount = topCatAmount,
      dailyAverage = dailyAvg,
      daysElapsed = daysElapsed,
      totalDaysInMonth = totalDaysInMonth,
      projectedMonthEndExpense = projectedMonthEnd,
      monthlyAverage = monthlyAvg,
      transactionCount = currentPeriodTx.size,
      donutSegments = segments,
      weeklyBars = weeklyBars,
      categoryDetails = categoryDetails,
      monthOverMonthInsight = momInsight,
      categoryBudgets = budgetInsights,
      overspendAlerts = alerts
    )
  }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), AnalyticsUiState())

  // Transactions CRUD + Undo
  fun addTransaction(
    title: String,
    amount: Double,
    type: TransactionType,
    category: String,
    accountTag: String = "UPI",
    timestamp: Long = System.currentTimeMillis(),
    isSecret: Boolean = false,
    note: String = "",
    receiptUri: String? = null
  ) {
    viewModelScope.launch {
      val tx = Transaction(
        title = title,
        amount = amount,
        type = type,
        category = category,
        accountTag = accountTag,
        timestamp = timestamp,
        isAuto = false,
        isSecret = isSecret,
        note = note,
        receiptUri = receiptUri
      )
      repository.insertTransaction(tx)
      notifyWidgets()
    }
  }

  fun updateTransaction(transaction: Transaction) {
    viewModelScope.launch {
      repository.updateTransaction(transaction)
      notifyWidgets()
    }
  }

  fun deleteTransaction(transaction: Transaction) {
    viewModelScope.launch {
      lastDeletedTransaction = transaction
      repository.deleteTransaction(transaction)
      notifyWidgets()
      _uiEvents.emit(
        BachatUiEvent.ShowUndoSnackbar(
          message = "Transaction deleted",
          onUndo = {
            viewModelScope.launch {
              lastDeletedTransaction?.let {
                repository.insertTransaction(it)
                notifyWidgets()
              }
              lastDeletedTransaction = null
            }
          }
        )
      )
    }
  }

  // Goals CRUD + Undo
  fun addGoal(title: String, cadence: String, category: String, targetAmount: Double) {
    viewModelScope.launch {
      val goal = Goal(
        title = title,
        cadence = cadence,
        category = category,
        targetAmount = targetAmount
      )
      repository.insertGoal(goal)
    }
  }

  fun updateGoal(goal: Goal) {
    viewModelScope.launch {
      repository.updateGoal(goal)
    }
  }

  fun deleteGoal(goal: Goal) {
    viewModelScope.launch {
      lastDeletedGoal = goal
      repository.deleteGoal(goal)
      _uiEvents.emit(
        BachatUiEvent.ShowUndoSnackbar(
          message = "Goal deleted",
          onUndo = {
            viewModelScope.launch {
              lastDeletedGoal?.let { repository.insertGoal(it) }
              lastDeletedGoal = null
            }
          }
        )
      )
    }
  }

  // Export / Import JSON & PDF
  fun exportJson(): String {
    return JsonBackupManager.exportToJson(
      transactions = allTransactions.value,
      goals = allGoals.value,
      categories = allCategories.value,
      recurringBills = allRecurringBills.value,
      habits = allHabits.value
    )
  }

  fun importJson(jsonContent: String, onSuccess: () -> Unit, onError: (String) -> Unit) {
    viewModelScope.launch {
      try {
        val backup = JsonBackupManager.importFromJsonDetailed(jsonContent)
        HabitReminderScheduler.rescheduleAll(getApplication(), allHabits.value, false)
        repository.restoreBackup(
          transactions = backup.transactions,
          goals = backup.goals,
          categories = backup.categories,
          recurringBills = backup.recurringBills,
          habits = backup.habits
        )
        HabitReminderScheduler.rescheduleAll(
          getApplication(),
          backup.habits,
          appSettings.value.habitRemindersEnabled
        )
        notifyWidgets()
        onSuccess()
      } catch (e: Exception) {
        onError(e.localizedMessage ?: "Invalid JSON format")
      }
    }
  }

  fun exportActivityPdf(context: Context): File {
    return PdfExportManager.generateActivityPdf(
      context = context,
      transactions = filteredTransactions.value,
      periodLabel = filterState.value.timePeriod.displayName
    )
  }
}
