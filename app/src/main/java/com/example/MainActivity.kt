package com.example

import android.content.Intent
import android.os.Bundle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.view.WindowCompat
import androidx.fragment.app.FragmentActivity
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.data.model.AppThemeMode
import com.example.ui.BachatViewModel
import com.example.ui.navigation.BachatMainContainer
import com.example.ui.theme.MyApplicationTheme
import com.example.worker.HabitReminderScheduler
import com.example.worker.RecurringBillAndAlertWorker

class MainActivity : FragmentActivity() {
  private var quickAddTrigger by mutableStateOf(false)
  private var openHabitsTrigger by mutableStateOf(false)
  private var openHabitPromptId by mutableStateOf<Long?>(null)
  private var activeViewModel: BachatViewModel? = null

  override fun onCreate(savedInstanceState: Bundle?) {
    super.onCreate(savedInstanceState)
    enableEdgeToEdge()

    RecurringBillAndAlertWorker.schedule(this)
    HabitReminderScheduler.ensureHabitChannel(this)
    handleIntentAction(intent)

    setContent {
      val viewModel: BachatViewModel = viewModel()
      activeViewModel = viewModel
      val appSettings by viewModel.appSettings.collectAsStateWithLifecycle()

      val darkTheme = when (appSettings.themeMode) {
        AppThemeMode.SYSTEM -> isSystemInDarkTheme()
        AppThemeMode.LIGHT -> false
        AppThemeMode.DARK -> true
      }

      SideEffect {
        val insetsController = WindowCompat.getInsetsController(window, window.decorView)
        insetsController.isAppearanceLightStatusBars = !darkTheme
        insetsController.isAppearanceLightNavigationBars = !darkTheme
      }

      MyApplicationTheme(themeMode = appSettings.themeMode) {
        BachatMainContainer(
          viewModel = viewModel,
          quickAddTrigger = quickAddTrigger,
          onQuickAddHandled = { quickAddTrigger = false },
          openHabitsTrigger = openHabitsTrigger,
          onOpenHabitsHandled = { openHabitsTrigger = false },
          openHabitPromptId = openHabitPromptId,
          onOpenHabitPromptHandled = { openHabitPromptId = null }
        )
      }
    }
  }

  override fun onResume() {
    super.onResume()
    activeViewModel?.refreshHabitReminders()
  }

  override fun onNewIntent(intent: Intent) {
    super.onNewIntent(intent)
    setIntent(intent)
    handleIntentAction(intent)
  }

  private fun handleIntentAction(intent: Intent?) {
    val quickAction = intent?.getStringExtra("quick_action")
    if (quickAction == "new_transaction" || intent?.action == "com.example.ACTION_QUICK_ADD") {
      quickAddTrigger = true
    }
    if (intent?.getStringExtra("open_screen") == "habit_tracker") {
      openHabitsTrigger = true
      val habitId = intent.getLongExtra(HabitReminderScheduler.EXTRA_OPEN_HABIT_ID, -1L)
      if (habitId > 0L) {
        openHabitPromptId = habitId
      }
    }
  }
}


