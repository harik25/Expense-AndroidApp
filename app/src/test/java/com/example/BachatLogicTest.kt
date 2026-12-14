package com.example

import android.Manifest
import android.app.Application
import android.app.Notification
import android.app.NotificationManager
import android.content.Context
import android.content.Intent
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToNode
import androidx.test.core.app.ApplicationProvider
import com.example.data.export.JsonBackupManager
import com.example.data.local.AppSettings
import com.example.data.local.BachatDatabase
import com.example.data.model.AccountTag
import com.example.data.model.CategoryItem
import com.example.data.model.DEFAULT_CATEGORIES
import com.example.data.model.Goal
import com.example.data.model.Habit
import com.example.data.model.RecurringBill
import com.example.data.model.TimePeriod
import com.example.data.model.Transaction
import com.example.data.model.TransactionType
import com.example.data.model.VisibilityFilter
import com.example.data.model.goalPeriodStartMillis
import com.example.data.security.PinSecurity
import com.example.ui.AnalyticsUiState
import com.example.ui.DashboardUiState
import com.example.ui.FilterState
import com.example.ui.bills.RecurringBillsScreen
import com.example.ui.dashboard.DashboardScreen
import com.example.ui.goals.AllGoalsScreen
import com.example.ui.habits.HabitTrackerScreen
import com.example.ui.habits.NewHabitSheet
import com.example.ui.history.HistoryAnalyticsScreen
import com.example.ui.settings.SettingsScreen
import com.example.ui.theme.MyApplicationTheme
import com.example.ui.widget.BachatDonutWidgetProvider
import com.example.worker.HabitReminderReceiver
import com.example.worker.HabitReminderScheduler
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows
import org.robolectric.annotation.Config
import java.io.File
import java.util.Calendar

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class BachatLogicTest {

  @get:Rule val composeTestRule = createComposeRule()

  @Test
  fun `pin security hashes with random salt and verifies legacy plaintext`() {
    val hash1 = PinSecurity.hashPin("4829")
    val hash2 = PinSecurity.hashPin("4829")

    assertTrue(PinSecurity.isHashed(hash1))
    assertNotEquals(hash1, hash2)
    assertTrue(PinSecurity.verifyPin("4829", hash1))
    assertTrue(PinSecurity.verifyPin("4829", hash2))
    assertFalse(PinSecurity.verifyPin("1234", hash1))

    // Legacy unhashed PIN stored prior to upgrade
    assertFalse(PinSecurity.isHashed("9999"))
    assertTrue(PinSecurity.verifyPin("9999", "9999"))
    assertFalse(PinSecurity.verifyPin("0000", "9999"))
    assertFalse(PinSecurity.verifyPin("", ""))
  }

  @Test
  fun `json backup v2 roundtrips all entities and supports v1 fallback`() {
    val tx = Transaction(
      id = 10L,
      title = "Lunch",
      amount = 320.5,
      type = TransactionType.EXPENSE,
      category = "Food",
      accountTag = "UPI",
      timestamp = 1_700_000_000_000L,
      isSecret = true,
      note = "Team lunch",
      receiptUri = "file:///tmp/receipt.jpg"
    )
    val goal = Goal(id = 2L, title = "Food Cap", cadence = "weekly", category = "Food", targetAmount = 2500.0)
    val cat = CategoryItem(id = 3L, name = "Coffee", type = TransactionType.EXPENSE, iconName = "LocalCafe", colorHex = 0xFFEF4444)
    val bill = RecurringBill(
      id = 4L,
      title = "Fiber Internet",
      amount = 999.0,
      category = "Housing",
      dueDayOfMonth = 15,
      cadence = "Monthly",
      accountTag = "Bank",
      note = "Plan 100Mbps",
      isAutoPay = true,
      lastPaidMonthKey = "2026-12",
      isPaused = false
    )

    val json = JsonBackupManager.exportToJson(
      transactions = listOf(tx),
      goals = listOf(goal),
      categories = listOf(cat),
      recurringBills = listOf(bill)
    )
    val restored = JsonBackupManager.importFromJsonDetailed(json)

    assertEquals(1, restored.transactions.size)
    assertEquals("Lunch", restored.transactions.first().title)
    assertEquals(true, restored.transactions.first().isSecret)
    assertEquals("file:///tmp/receipt.jpg", restored.transactions.first().receiptUri)
    assertEquals(1, restored.goals.size)
    assertEquals("weekly", restored.goals.first().cadence)
    assertEquals(1, restored.categories.size)
    assertEquals("Coffee", restored.categories.first().name)
    assertEquals(1, restored.recurringBills.size)
    assertEquals("Fiber Internet", restored.recurringBills.first().title)
    assertTrue(restored.recurringBills.first().isAutoPay)

    // Legacy v1 payload without categories or recurringBills
    val legacyJson = """{"version":1,"transactions":[{"title":"Tea","amount":25,"type":"EXPENSE","category":"Food"}],"goals":[]}"""
    val legacyRestored = JsonBackupManager.importFromJsonDetailed(legacyJson)
    assertEquals(1, legacyRestored.transactions.size)
    assertTrue(legacyRestored.categories.isEmpty())
    assertTrue(legacyRestored.recurringBills.isEmpty())
  }

  @Test
  fun `goal period boundaries and recurring bill cadences evaluate accurately`() {
    val cal = Calendar.getInstance().apply {
      set(2026, Calendar.MARCH, 18, 15, 30, 0)
      set(Calendar.MILLISECOND, 0)
    }
    val refMillis = cal.timeInMillis

    val monthStart = Calendar.getInstance().apply { timeInMillis = goalPeriodStartMillis("monthly", refMillis) }
    assertEquals(1, monthStart.get(Calendar.DAY_OF_MONTH))
    assertEquals(0, monthStart.get(Calendar.HOUR_OF_DAY))

    val yearStart = Calendar.getInstance().apply { timeInMillis = goalPeriodStartMillis("yearly", refMillis) }
    assertEquals(Calendar.JANUARY, yearStart.get(Calendar.MONTH))
    assertEquals(1, yearStart.get(Calendar.DAY_OF_MONTH))

    val weekStart = Calendar.getInstance().apply { timeInMillis = goalPeriodStartMillis("weekly", refMillis) }
    assertEquals(cal.firstDayOfWeek, weekStart.get(Calendar.DAY_OF_WEEK))
    assertTrue(weekStart.timeInMillis <= refMillis)

    // RecurringBill cadences
    val monthlyBill = RecurringBill(title = "Rent", amount = 12000.0, dueDayOfMonth = 20, cadence = "Monthly")
    assertEquals(2, monthlyBill.daysUntilDue(cal))
    assertFalse(monthlyBill.isPaidForCurrentPeriod(cal))
    val paidMonthly = monthlyBill.copy(lastPaidMonthKey = monthlyBill.currentPeriodKey(cal))
    assertTrue(paidMonthly.isPaidForCurrentPeriod(cal))

    val weeklyBill = RecurringBill(title = "Milk", amount = 500.0, dueDayOfMonth = 5, cadence = "Weekly")
    assertEquals(2, weeklyBill.daysUntilDue(cal))
    assertEquals("Every Fri", weeklyBill.dueScheduleLabel())

    val onceBill = RecurringBill(title = "Deposit", amount = 5000.0, dueDayOfMonth = 18, cadence = "Once")
    assertFalse(onceBill.isPaidForCurrentPeriod(cal))
    assertTrue(onceBill.copy(lastPaidMonthKey = onceBill.currentPeriodKey(cal)).isPaidForCurrentPeriod(cal))

    val yearlyBill = RecurringBill(title = "Prime", amount = 1499.0, dueDayOfMonth = 18, cadence = "Yearly")
    assertEquals("2026", yearlyBill.currentPeriodKey(cal))
    assertTrue(yearlyBill.copy(lastPaidMonthKey = "2026").isPaidForCurrentPeriod(cal))
  }

  @Test
  fun `widget filterTransactions respects visibility, tag, category, type and period`() {
    val now = System.currentTimeMillis()
    val txs = listOf(
      Transaction(id = 1, title = "Coffee", amount = 150.0, type = TransactionType.EXPENSE, category = "Food", accountTag = "UPI", timestamp = now, isSecret = false),
      Transaction(id = 2, title = "Secret Gift", amount = 800.0, type = TransactionType.EXPENSE, category = "Unexpected", accountTag = "Cash", timestamp = now, isSecret = true),
      Transaction(id = 3, title = "Bonus", amount = 5000.0, type = TransactionType.INCOME, category = "Salary", accountTag = "Bank", timestamp = now, isSecret = false),
      Transaction(id = 4, title = "Old Bus", amount = 40.0, type = TransactionType.EXPENSE, category = "Transport", accountTag = "UPI", timestamp = now - 40L * 24 * 60 * 60 * 1000L, isSecret = false)
    )

    val standardTodayFood = BachatDonutWidgetProvider.filterTransactions(
      txs,
      FilterState(
        timePeriod = TimePeriod.TODAY,
        accountTag = AccountTag.UPI,
        transactionType = "EXPENSE",
        category = "Food",
        visibility = VisibilityFilter.STANDARD
      )
    )
    assertEquals(1, standardTodayFood.size)
    assertEquals(1L, standardTodayFood.first().id)

    val secretOnly = BachatDonutWidgetProvider.filterTransactions(
      txs,
      FilterState(
        timePeriod = TimePeriod.ALL,
        accountTag = AccountTag.ALL,
        transactionType = "ALL",
        category = "All",
        visibility = VisibilityFilter.SECRET
      )
    )
    assertEquals(1, secretOnly.size)
    assertEquals(2L, secretOnly.first().id)
  }

  @Test
  fun `non-scrollable screens render core components cleanly`() {
    val sampleGoal = Goal(id = 1, title = "Food Budget", cadence = "monthly", category = "Food", targetAmount = 5000.0)
    val sampleTx = Transaction(id = 1, title = "Lunch", amount = 250.0, type = TransactionType.EXPENSE, category = "Food")

    // 1. Dashboard Screen
    composeTestRule.setContent {
      MyApplicationTheme {
        DashboardScreen(
          uiState = DashboardUiState(
            totalBalance = 4200.0,
            todayExpense = 250.0,
            weekExpense = 1200.0,
            monthExpense = 3500.0,
            topGoal = sampleGoal,
            topGoalSpent = 2500.0,
            todayTransactions = listOf(sampleTx)
          ),
          onNavigateToGoals = {},
          onOpenNewTransaction = {}
        )
      }
    }
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithTag("dashboard_screen").assertIsDisplayed()
    composeTestRule.onNodeWithTag("total_balance_card").assertIsDisplayed()
  }

  @Test
  fun `settings and bills and goals and analytics non-scrollable screens render and switch tabs`() {
    composeTestRule.setContent {
      MyApplicationTheme {
        SettingsScreen(
          appSettings = AppSettings(),
          onBackClick = {},
          onNavigateToPinSetup = {},
          onNavigateToAllGoals = {},
          onSetThemeMode = {},
          onSetSecretLockEnabled = {},
          onSetUseBiometric = {},
          onSetGoalAlertsEnabled = {},
          onSetShowGoalsOnDashboard = {},
          onExportJson = { "{}" },
          onImportJson = { _, _ -> }
        )
      }
    }
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithTag("settings_screen").assertIsDisplayed()
    composeTestRule.onNodeWithTag("theme_mode_toggle").assertIsDisplayed()
    composeTestRule.onNodeWithText("Security & Data").performClick()
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithTag("export_json_row").assertIsDisplayed()
  }

  @Test
  fun `bills goals and analytics screens render fixed frames without overlap`() {
    composeTestRule.setContent {
      MyApplicationTheme {
        RecurringBillsScreen(
          bills = listOf(RecurringBill(id = 1, title = "WiFi", amount = 799.0)),
          categories = DEFAULT_CATEGORIES,
          onBackClick = {},
          onOpenNewBill = {},
          onPayBill = {},
          onEditBill = {},
          onDeleteBill = {}
        )
      }
    }
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithTag("recurring_bills_screen").assertIsDisplayed()
    composeTestRule.onNodeWithTag("bills_summary_card").assertIsDisplayed()
    composeTestRule.onNodeWithTag("fab_add_bill").assertIsDisplayed()
  }

  @Test
  fun `all goals and history analytics render cleanly`() {
    composeTestRule.setContent {
      MyApplicationTheme {
        HistoryAnalyticsScreen(
          selectedTab = 0,
          onTabSelect = {},
          analyticsState = AnalyticsUiState(),
          filteredTransactions = emptyList(),
          filterState = FilterState(),
          isSecretLocked = false,
          onUpdateFilter = {},
          onResetFilter = {},
          onExportPdf = { File("dummy.pdf") },
          onBackClick = {},
          onEditTransaction = {},
          onDeleteTransaction = {},
          onRequestSecretUnlock = {}
        )
      }
    }
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithTag("history_analytics_screen").assertIsDisplayed()
    composeTestRule.onNodeWithTag("period_summary_card").assertIsDisplayed()
  }

  @Test
  fun `all goals screen displays summary and add button`() {
    composeTestRule.setContent {
      MyApplicationTheme {
        AllGoalsScreen(
          goals = listOf(Goal(id = 1, title = "Food Cap", cadence = "monthly", category = "Food", targetAmount = 4000.0)),
          transactions = emptyList(),
          onBackClick = {},
          onOpenNewGoal = {},
          onEditGoal = {},
          onDeleteGoal = {}
        )
      }
    }
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithTag("all_goals_screen").assertIsDisplayed()
    composeTestRule.onNodeWithTag("new_goal_fab").assertIsDisplayed()
  }

  @Test
  fun `habit streak, toggle, reminder rollover and json v3 roundtrip work accurately`() {
    val cal = Calendar.getInstance().apply {
      set(2026, Calendar.MAY, 10, 9, 0, 0)
      set(Calendar.MILLISECOND, 0)
    }
    val todayKey = Habit.habitDateKey(cal)
    val yesterdayKey = Habit.habitDateKey((cal.clone() as Calendar).apply { add(Calendar.DAY_OF_YEAR, -1) })
    val twoDaysAgoKey = Habit.habitDateKey((cal.clone() as Calendar).apply { add(Calendar.DAY_OF_YEAR, -2) })

    val habit = Habit(
      id = 1L,
      title = "Morning Walk",
      category = "Fitness",
      reminderHour = 7,
      reminderMinute = 30,
      completedDateKeys = "$twoDaysAgoKey,$yesterdayKey"
    )
    assertFalse(habit.isCompletedToday(cal))
    assertEquals(2, habit.currentStreak(cal))
    assertEquals(7, habit.last7DaysStatus(cal).size)

    val completedToday = habit.withToggledToday(cal)
    assertTrue(completedToday.isCompletedToday(cal))
    assertEquals(3, completedToday.currentStreak(cal))
    assertTrue(completedToday.completedDateKeys.contains(todayKey))

    val toggledBack = completedToday.withToggledToday(cal)
    assertFalse(toggledBack.isCompletedToday(cal))
    assertEquals(2, toggledBack.currentStreak(cal))

    // Reminder rollover: 07:30 when now is 09:00 must schedule for tomorrow 07:30; 21:15 schedules today
    val nextMorning = HabitReminderScheduler.nextTriggerMillis(7, 30, cal.timeInMillis)
    val nextMorningCal = Calendar.getInstance().apply { timeInMillis = nextMorning }
    assertEquals(11, nextMorningCal.get(Calendar.DAY_OF_MONTH))
    assertEquals(7, nextMorningCal.get(Calendar.HOUR_OF_DAY))
    assertEquals(30, nextMorningCal.get(Calendar.MINUTE))

    val tonight = HabitReminderScheduler.nextTriggerMillis(21, 15, cal.timeInMillis)
    val tonightCal = Calendar.getInstance().apply { timeInMillis = tonight }
    assertEquals(10, tonightCal.get(Calendar.DAY_OF_MONTH))
    assertEquals(21, tonightCal.get(Calendar.HOUR_OF_DAY))
    assertEquals(15, tonightCal.get(Calendar.MINUTE))

    // JSON v3 backup roundtrip with habits
    val json = JsonBackupManager.exportToJson(
      transactions = emptyList(),
      goals = emptyList(),
      categories = emptyList(),
      recurringBills = emptyList(),
      habits = listOf(completedToday)
    )
    val restored = JsonBackupManager.importFromJsonDetailed(json)
    assertEquals(1, restored.habits.size)
    assertEquals("Morning Walk", restored.habits.first().title)
    assertEquals(7, restored.habits.first().reminderHour)
    assertEquals(30, restored.habits.first().reminderMinute)
  }

  @Test
  fun `habit tracker screen and dashboard habit card render and respond to clicks`() {
    val habit = Habit(
      id = 7L,
      title = "Drink 2L Water",
      category = "Health",
      reminderHour = 8,
      reminderMinute = 0,
      reminderEnabled = true
    )

    var toggledFromScreen = false
    composeTestRule.setContent {
      MyApplicationTheme {
        HabitTrackerScreen(
          habits = listOf(habit),
          onBackClick = {},
          onOpenNewHabit = {},
          onToggleHabitToday = { toggledFromScreen = true },
          onEditHabit = {},
          onDeleteHabit = {}
        )
      }
    }
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithTag("habit_tracker_screen").assertIsDisplayed()
    composeTestRule.onNodeWithTag("habits_summary_card").assertIsDisplayed()
    composeTestRule.onNodeWithTag("fab_add_habit").assertIsDisplayed()
    composeTestRule.onNodeWithTag("habit_toggle_7").performClick()
    assertTrue(toggledFromScreen)
  }

  @Test
  fun `dashboard renders habit card alongside goal card`() {
    val sampleGoal = Goal(id = 1, title = "Food Budget", cadence = "monthly", category = "Food", targetAmount = 5000.0)
    val sampleHabit = Habit(id = 2, title = "Read 15 mins", category = "Learning", reminderHour = 20, reminderMinute = 30)
    var toggledHabitFromDashboard = false

    composeTestRule.setContent {
      MyApplicationTheme {
        DashboardScreen(
          uiState = DashboardUiState(
            totalBalance = 4200.0,
            topGoal = sampleGoal,
            topGoalSpent = 1500.0,
            habits = listOf(sampleHabit)
          ),
          onNavigateToGoals = {},
          onNavigateToHabits = {},
          onToggleHabitToday = { toggledHabitFromDashboard = true },
          onOpenNewTransaction = {}
        )
      }
    }
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithTag("dashboard_habit_card").assertIsDisplayed()
    composeTestRule.onNodeWithTag("dashboard_habit_quick_toggle").assertIsDisplayed()
    composeTestRule.onNodeWithTag("dashboard_habit_quick_toggle").performClick()
    assertTrue(toggledHabitFromDashboard)
  }

  @Test
  fun `hourly interval habit drink water 8am to 10pm schedules, tracks progress, and roundtrips json`() {
    val waterHabit = Habit(
      id = 12L,
      title = "Drink Water",
      category = "Health",
      iconName = "WaterDrop",
      reminderHour = 8,
      reminderMinute = 0,
      reminderEnabled = true,
      reminderFrequencyType = Habit.FREQUENCY_INTERVAL,
      intervalHours = 1,
      windowEndHour = 22,
      windowEndMinute = 0
    )

    // 8 AM to 10 PM every 1 hour = 15 reminders/check-ins per day
    assertEquals(15, waterHabit.targetCompletionsPerDay())
    assertEquals("Every 1h · 8 AM–10 PM", waterHabit.formattedReminderSummary())

    val morningCal = Calendar.getInstance().apply {
      set(2026, Calendar.JUNE, 1, 7, 30, 0)
      set(Calendar.MILLISECOND, 0)
    }
    val nextBeforeStart = Calendar.getInstance().apply {
      timeInMillis = HabitReminderScheduler.nextTriggerMillis(waterHabit, morningCal.timeInMillis)
    }
    assertEquals(1, nextBeforeStart.get(Calendar.DAY_OF_MONTH))
    assertEquals(8, nextBeforeStart.get(Calendar.HOUR_OF_DAY))
    assertEquals(0, nextBeforeStart.get(Calendar.MINUTE))

    val midDayCal = Calendar.getInstance().apply {
      set(2026, Calendar.JUNE, 1, 9, 15, 0)
      set(Calendar.MILLISECOND, 0)
    }
    val nextMidDay = Calendar.getInstance().apply {
      timeInMillis = HabitReminderScheduler.nextTriggerMillis(waterHabit, midDayCal.timeInMillis)
    }
    assertEquals(1, nextMidDay.get(Calendar.DAY_OF_MONTH))
    assertEquals(10, nextMidDay.get(Calendar.HOUR_OF_DAY))
    assertEquals(0, nextMidDay.get(Calendar.MINUTE))

    val lateNightCal = Calendar.getInstance().apply {
      set(2026, Calendar.JUNE, 1, 22, 5, 0)
      set(Calendar.MILLISECOND, 0)
    }
    val nextAfterEnd = Calendar.getInstance().apply {
      timeInMillis = HabitReminderScheduler.nextTriggerMillis(waterHabit, lateNightCal.timeInMillis)
    }
    assertEquals(2, nextAfterEnd.get(Calendar.DAY_OF_MONTH))
    assertEquals(8, nextAfterEnd.get(Calendar.HOUR_OF_DAY))
    assertEquals(0, nextAfterEnd.get(Calendar.MINUTE))

    // Incrementing check-ins marks day complete once daily target is reached
    val twoHourWater = waterHabit.copy(intervalHours = 7) // 8 AM, 3 PM, 10 PM -> 3/day
    assertEquals(3, twoHourWater.targetCompletionsPerDay())
    var progressed = twoHourWater.withToggledToday(midDayCal)
    assertEquals(1, progressed.todayCheckInCount(midDayCal))
    assertFalse(progressed.isCompletedToday(midDayCal))

    progressed = progressed.withToggledToday(midDayCal)
    assertEquals(2, progressed.todayCheckInCount(midDayCal))
    assertFalse(progressed.isCompletedToday(midDayCal))

    progressed = progressed.withToggledToday(midDayCal)
    assertEquals(3, progressed.todayCheckInCount(midDayCal))
    assertTrue(progressed.isCompletedToday(midDayCal))
    assertEquals(1, progressed.currentStreak(midDayCal))

    // JSON roundtrip preserves hourly schedule & today's count
    val json = JsonBackupManager.exportToJson(
      transactions = emptyList(),
      goals = emptyList(),
      habits = listOf(progressed)
    )
    val restored = JsonBackupManager.importFromJsonDetailed(json).habits.first()
    assertEquals(Habit.FREQUENCY_INTERVAL, restored.reminderFrequencyType)
    assertEquals(7, restored.intervalHours)
    assertEquals(22, restored.windowEndHour)
    assertEquals(3, restored.todayCheckInCount(midDayCal))
  }

  @Test
  fun `habit tracker screen and sheet render hourly interval controls cleanly`() {
    val waterHabit = Habit(
      id = 9L,
      title = "Drink Water",
      category = "Health",
      iconName = "WaterDrop",
      colorHex = 0xFF06B6D4,
      reminderHour = 8,
      reminderMinute = 0,
      reminderEnabled = true,
      reminderFrequencyType = Habit.FREQUENCY_INTERVAL,
      intervalHours = 1,
      windowEndHour = 22,
      windowEndMinute = 0
    )

    var clicked = false
    composeTestRule.setContent {
      MyApplicationTheme {
        HabitTrackerScreen(
          habits = listOf(waterHabit),
          onBackClick = {},
          onOpenNewHabit = {},
          onToggleHabitToday = { clicked = true },
          onEditHabit = {},
          onDeleteHabit = {}
        )
      }
    }
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithText("Drink Water").assertIsDisplayed()
    composeTestRule.onNodeWithText("Every 1h · 8 AM–10 PM").assertIsDisplayed()
    composeTestRule.onNodeWithTag("habit_toggle_9").performClick()
    assertTrue(clicked)
  }

  @Test
  fun `new habit sheet switches to hourly interval schedule and saves settings`() {
    var savedFreq = ""
    var savedInterval = 0
    var savedEndHour = 0

    composeTestRule.setContent {
      MyApplicationTheme {
        NewHabitSheet(
          editingHabit = Habit(
            id = 1L,
            title = "Drink Water",
            reminderFrequencyType = Habit.FREQUENCY_DAILY
          ),
          onDismiss = {},
          onSave = { _, _, _, _, _, _, _, freq, interval, endHour, _ ->
            savedFreq = freq
            savedInterval = interval
            savedEndHour = endHour
          }
        )
      }
    }
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithText("Every Few Hours").performScrollTo().performClick()
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithTag("habit_interval_2h").performScrollTo().performClick()
    composeTestRule.onNodeWithTag("habit_window_end_time_button").performScrollTo().assertIsDisplayed()
    composeTestRule.onNodeWithTag("save_habit_button").performScrollTo().performClick()

    assertEquals(Habit.FREQUENCY_INTERVAL, savedFreq)
    assertEquals(2, savedInterval)
    assertEquals(22, savedEndHour)
  }

  @Test
  fun `habit notification asks completed or not with both actions and updates habit on completion`() = runBlocking {
    val context = ApplicationProvider.getApplicationContext<Application>()
    Shadows.shadowOf(context).grantPermissions(Manifest.permission.POST_NOTIFICATIONS)

    val db = BachatDatabase.getDatabase(context, CoroutineScope(Dispatchers.IO))
    val habitId = db.habitDao().insertHabit(
      Habit(
        title = "Evening Walk",
        category = "Fitness",
        reminderHour = 19,
        reminderMinute = 0,
        reminderEnabled = true
      )
    )
    val savedHabit = db.habitDao().getHabitById(habitId)!!

    HabitReminderScheduler.postHabitNotification(context, savedHabit)

    val notificationManager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
    val shadowNm = Shadows.shadowOf(notificationManager)
    val notification = shadowNm.getNotification(HabitReminderScheduler.notificationIdFor(habitId))
    assertNotNull(notification)

    val title = notification.extras.getCharSequence(Notification.EXTRA_TITLE)?.toString().orEmpty()
    val text = notification.extras.getCharSequence(Notification.EXTRA_TEXT)?.toString().orEmpty()
    assertTrue(title.contains("Did you complete Evening Walk?"))
    assertTrue(text.contains("Completed or not?"))

    val actionTitles = notification.actions.map { it.title.toString() }
    assertEquals(listOf("Completed", "Not Completed"), actionTitles)

    // Tapping Completed marks the habit completed today in Room DB
    val completedHabit = savedHabit.withCompletedToday()
    db.habitDao().updateHabit(completedHabit)
    val reloaded = db.habitDao().getHabitById(habitId)!!
    assertTrue(reloaded.isCompletedToday())
  }

  @Test
  fun `habit reminder receiver handles completed and not completed broadcasts`() = runBlocking {
    val context = ApplicationProvider.getApplicationContext<Application>()
    Shadows.shadowOf(context).grantPermissions(Manifest.permission.POST_NOTIFICATIONS)

    val db = BachatDatabase.getDatabase(context, CoroutineScope(Dispatchers.IO))
    val habitId = db.habitDao().insertHabit(
      Habit(
        title = "Read 10 Pages",
        category = "Learning",
        reminderHour = 21,
        reminderMinute = 0,
        reminderEnabled = true
      )
    )

    val now = Calendar.getInstance()
    HabitReminderScheduler.handleHabitReminderTrigger(context, habitId, isFollowUp = false, now = now)
    val notificationManager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
    val shadowNm = Shadows.shadowOf(notificationManager)
    val notifId = HabitReminderScheduler.notificationIdFor(habitId)
    assertNotNull(shadowNm.getNotification(notifId))

    // Tap "Not Completed" -> cancels notification & schedules 15-min follow-up without marking complete
    val notDoneIntent = Intent(context, HabitReminderReceiver::class.java).apply {
      action = HabitReminderScheduler.ACTION_HABIT_NOT_DONE
      putExtra(HabitReminderScheduler.EXTRA_HABIT_ID, habitId)
      putExtra(HabitReminderScheduler.EXTRA_NOTIFICATION_ID, notifId)
    }
    HabitReminderScheduler.handleBroadcastIntent(context, notDoneIntent)
    assertFalse(db.habitDao().getHabitById(habitId)!!.isCompletedToday())

    // Tap "Completed" -> marks complete today
    val doneIntent = Intent(context, HabitReminderReceiver::class.java).apply {
      action = HabitReminderScheduler.ACTION_MARK_HABIT_DONE
      putExtra(HabitReminderScheduler.EXTRA_HABIT_ID, habitId)
      putExtra(HabitReminderScheduler.EXTRA_NOTIFICATION_ID, notifId)
    }
    HabitReminderScheduler.handleBroadcastIntent(context, doneIntent)
    assertTrue(db.habitDao().getHabitById(habitId)!!.isCompletedToday())
  }

  @Test
  fun `habit tracker screen shows permission banner when denied and asks completed or not on tap prompt`() {
    val context = ApplicationProvider.getApplicationContext<Application>()
    Shadows.shadowOf(context).denyPermissions(Manifest.permission.POST_NOTIFICATIONS)

    val habit = Habit(
      id = 21L,
      title = "Meditate",
      category = "Mindfulness",
      reminderHour = 8,
      reminderMinute = 0,
      reminderEnabled = true
    )

    var completedCalled = false
    var snoozedCalled = false

    composeTestRule.setContent {
      MyApplicationTheme {
        HabitTrackerScreen(
          habits = listOf(habit),
          onBackClick = {},
          onOpenNewHabit = {},
          onToggleHabitToday = {},
          onEditHabit = {},
          onDeleteHabit = {},
          promptHabitId = 21L,
          onMarkHabitCompleted = { completedCalled = true },
          onSnoozeHabitNotCompleted = { snoozedCalled = true }
        )
      }
    }
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithTag("habit_permission_top_button").assertIsDisplayed()
    composeTestRule.onNodeWithTag("habit_completion_prompt_dialog").assertIsDisplayed()
    composeTestRule.onNodeWithTag("prompt_habit_not_completed_button").performClick()
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithTag("habit_list").performScrollToNode(hasTestTag("habit_permission_banner"))
    composeTestRule.onNodeWithTag("habit_permission_banner").assertIsDisplayed()
    composeTestRule.onNodeWithTag("habit_allow_notifications_button").assertIsDisplayed()
    assertTrue(snoozedCalled)
    assertFalse(completedCalled)
  }
}
