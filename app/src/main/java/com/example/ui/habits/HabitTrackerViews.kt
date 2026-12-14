package com.example.ui.habits

import android.Manifest
import android.app.TimePickerDialog
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.Settings
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.AccessAlarm
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.NotificationsOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.example.data.model.Habit
import com.example.ui.components.AppCard
import com.example.ui.components.BachatFilterChip
import com.example.ui.components.BadgePill
import com.example.ui.components.CATEGORY_ICON_MAP
import com.example.ui.components.EmptyState
import com.example.ui.components.RowActionPopup
import com.example.ui.components.SegmentedToggle
import com.example.ui.components.ThinProgressBar
import com.example.ui.components.getCategoryIcon
import com.example.ui.settings.PRESET_CATEGORY_COLORS
import com.example.ui.theme.BachatAccentIndigo
import com.example.ui.theme.BachatSuccess
import com.example.ui.theme.BachatTheme
import com.example.ui.theme.BachatWarning
import com.example.worker.HabitReminderScheduler
import com.example.worker.RecurringBillAndAlertWorker
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale

private enum class HabitFilter(val label: String) {
  ALL("All"),
  PENDING("Pending"),
  DONE("Done"),
  PAUSED("Paused")
}

private val HABIT_CATEGORIES = listOf(
  "Health",
  "Fitness",
  "Learning",
  "Finance",
  "Mindfulness",
  "Routine"
)

private val HABIT_ICON_KEYS = listOf(
  "WaterDrop",
  "FitnessCenter",
  "School",
  "AccountBalanceWallet",
  "AutoAwesome",
  "LocalCafe",
  "Savings",
  "Home",
  "Work"
)

private fun defaultIconForHabitCategory(category: String): String {
  return when (category) {
    "Fitness" -> "FitnessCenter"
    "Learning" -> "School"
    "Finance" -> "AccountBalanceWallet"
    "Mindfulness" -> "AutoAwesome"
    "Routine" -> "Home"
    else -> "FitnessCenter"
  }
}

@Composable
fun HabitTrackerScreen(
  habits: List<Habit>,
  onBackClick: () -> Unit,
  onOpenNewHabit: () -> Unit,
  onToggleHabitToday: (Habit) -> Unit,
  onEditHabit: (Habit) -> Unit,
  onDeleteHabit: (Habit) -> Unit,
  onTogglePauseHabit: (Habit) -> Unit = {},
  globalRemindersEnabled: Boolean = true,
  promptHabitId: Long? = null,
  onPromptHabitHandled: () -> Unit = {},
  onMarkHabitCompleted: (Habit) -> Unit = { onToggleHabitToday(it) },
  onSnoozeHabitNotCompleted: (Habit) -> Unit = {},
  onEnableGlobalReminders: () -> Unit = {},
  modifier: Modifier = Modifier
) {
  val context = LocalContext.current
  val lifecycleOwner = LocalLifecycleOwner.current
  val colors = BachatTheme.colors
  val now = remember { Calendar.getInstance() }
  var selectedHabitForAction by remember { mutableStateOf<Habit?>(null) }
  var selectedFilter by remember { mutableStateOf(HabitFilter.ALL) }

  var hasNotificationPermission by remember {
    mutableStateOf(RecurringBillAndAlertWorker.hasNotificationPermission(context))
  }
  var hasExactAlarmPermission by remember {
    mutableStateOf(HabitReminderScheduler.canScheduleExactAlarms(context))
  }

  DisposableEffect(lifecycleOwner, habits, globalRemindersEnabled) {
    val observer = LifecycleEventObserver { _, event ->
      if (event == Lifecycle.Event.ON_RESUME) {
        hasNotificationPermission = RecurringBillAndAlertWorker.hasNotificationPermission(context)
        hasExactAlarmPermission = HabitReminderScheduler.canScheduleExactAlarms(context)
        HabitReminderScheduler.rescheduleAll(context, habits, globalRemindersEnabled)
      }
    }
    lifecycleOwner.lifecycle.addObserver(observer)
    onDispose {
      lifecycleOwner.lifecycle.removeObserver(observer)
    }
  }

  val permissionLauncher = rememberLauncherForActivityResult(
    contract = ActivityResultContracts.RequestPermission()
  ) { granted ->
    hasNotificationPermission = granted
    if (granted) {
      HabitReminderScheduler.rescheduleAll(context, habits, globalRemindersEnabled)
    } else {
      Toast.makeText(
        context,
        "Please allow notifications in App Settings to receive habit reminders",
        Toast.LENGTH_SHORT
      ).show()
      if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
        try {
          val settingsIntent = Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).apply {
            putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
          }
          context.startActivity(settingsIntent)
        } catch (_: Exception) {
        }
      }
    }
  }

  val activeHabits = remember(habits) { habits.filter { !it.isPaused } }
  val hasActiveReminderHabits = remember(activeHabits) { activeHabits.any { it.reminderEnabled } }
  val doneTodayCount = remember(activeHabits) { activeHabits.count { it.isCompletedToday(now) } }
  val pendingCount = (activeHabits.size - doneTodayCount).coerceAtLeast(0)
  val bestStreak = remember(habits) { habits.maxOfOrNull { it.currentStreak(now) } ?: 0 }
  val completionRatio = if (activeHabits.isNotEmpty()) {
    doneTodayCount.toFloat() / activeHabits.size.toFloat()
  } else 0f

  val filteredHabits = remember(habits, selectedFilter) {
    when (selectedFilter) {
      HabitFilter.ALL -> habits
      HabitFilter.PENDING -> habits.filter { !it.isPaused && !it.isCompletedToday(now) }
      HabitFilter.DONE -> habits.filter { !it.isPaused && it.isCompletedToday(now) }
      HabitFilter.PAUSED -> habits.filter { it.isPaused }
    }
  }

  val promptHabit = remember(promptHabitId, habits) {
    promptHabitId?.let { id -> habits.firstOrNull { it.id == id && !it.isPaused } }
  }

  Scaffold(
    topBar = {
      Box(
        modifier = Modifier
          .fillMaxWidth()
          .background(colors.background)
          .padding(horizontal = 12.dp, vertical = 8.dp)
      ) {
        IconButton(
          onClick = onBackClick,
          modifier = Modifier
            .align(Alignment.CenterStart)
            .testTag("habits_back_button")
        ) {
          Icon(
            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
            contentDescription = "Back",
            tint = colors.textPrimary
          )
        }

        Text(
          text = "Habit Tracker",
          fontSize = 20.sp,
          fontWeight = FontWeight.Bold,
          color = colors.textPrimary,
          modifier = Modifier.align(Alignment.Center)
        )

        Row(
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(8.dp),
          modifier = Modifier.align(Alignment.CenterEnd)
        ) {
          if (hasActiveReminderHabits && (!hasNotificationPermission || !globalRemindersEnabled || !hasExactAlarmPermission)) {
            val isNotifMissing = !hasNotificationPermission
            val isGlobalOff = hasNotificationPermission && !globalRemindersEnabled
            IconButton(
              onClick = {
                when {
                  isNotifMissing && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU -> {
                    permissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                  }
                  isGlobalOff -> onEnableGlobalReminders()
                  !hasExactAlarmPermission && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S -> {
                    try {
                      val alarmIntent = Intent(
                        Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM,
                        Uri.parse("package:${context.packageName}")
                      )
                      context.startActivity(alarmIntent)
                    } catch (_: Exception) {
                    }
                  }
                }
              },
              modifier = Modifier
                .size(40.dp)
                .clip(CircleShape)
                .background(BachatWarning.copy(alpha = 0.16f))
                .testTag("habit_permission_top_button")
            ) {
              Icon(
                imageVector = if (isNotifMissing || isGlobalOff) {
                  Icons.Default.NotificationsOff
                } else {
                  Icons.Default.AccessAlarm
                },
                contentDescription = "Enable Habit Notifications",
                tint = BachatWarning,
                modifier = Modifier.size(18.dp)
              )
            }
          }

          IconButton(
            onClick = onOpenNewHabit,
            modifier = Modifier
              .size(40.dp)
              .clip(CircleShape)
              .background(colors.ink)
              .testTag("add_habit_top_button")
          ) {
            Icon(
              imageVector = Icons.Default.Add,
              contentDescription = "Add Habit",
              tint = colors.onInk,
              modifier = Modifier.size(20.dp)
            )
          }
        }
      }
    },
    containerColor = colors.background,
    modifier = modifier.testTag("habit_tracker_screen")
  ) { padding ->
    Box(
      modifier = Modifier
        .fillMaxSize()
        .padding(padding),
      contentAlignment = Alignment.TopCenter
    ) {
      Column(
        modifier = Modifier
          .fillMaxSize()
          .widthIn(max = 680.dp)
          .padding(horizontal = 20.dp)
      ) {
        Spacer(modifier = Modifier.height(4.dp))

        // Fixed Summary Card
        AppCard(
          modifier = Modifier
            .fillMaxWidth()
            .testTag("habits_summary_card")
        ) {
          Column(modifier = Modifier.fillMaxWidth()) {
            Row(
              modifier = Modifier.fillMaxWidth(),
              horizontalArrangement = Arrangement.SpaceBetween,
              verticalAlignment = Alignment.CenterVertically
            ) {
              Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                  modifier = Modifier
                    .size(28.dp)
                    .clip(CircleShape)
                    .background(colors.successTint),
                  contentAlignment = Alignment.Center
                ) {
                  Icon(
                    imageVector = Icons.Default.CheckCircle,
                    contentDescription = null,
                    tint = BachatSuccess,
                    modifier = Modifier.size(16.dp)
                  )
                }
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                  text = "Daily Progress",
                  fontSize = 14.sp,
                  fontWeight = FontWeight.Bold,
                  color = colors.textPrimary
                )
              }

              Text(
                text = if (activeHabits.isNotEmpty()) {
                  "${(completionRatio * 100).toInt()}% today"
                } else {
                  "0% today"
                },
                fontSize = 12.5.sp,
                fontWeight = FontWeight.Bold,
                color = if (doneTodayCount == activeHabits.size && activeHabits.isNotEmpty()) {
                  colors.successText
                } else {
                  colors.textSecondary
                }
              )
            }

            Spacer(modifier = Modifier.height(10.dp))

            ThinProgressBar(
              progress = completionRatio,
              fillColor = if (doneTodayCount == activeHabits.size && activeHabits.isNotEmpty()) {
                BachatSuccess
              } else {
                BachatAccentIndigo
              },
              height = 5.dp
            )

            Spacer(modifier = Modifier.height(10.dp))

            Row(
              modifier = Modifier.fillMaxWidth(),
              horizontalArrangement = Arrangement.SpaceBetween
            ) {
              Column(modifier = Modifier.weight(1f)) {
                Text(
                  text = "DONE TODAY",
                  fontSize = 10.5.sp,
                  fontWeight = FontWeight.Bold,
                  color = colors.textSecondary
                )
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                  text = "$doneTodayCount / ${activeHabits.size}",
                  fontSize = 16.sp,
                  fontWeight = FontWeight.ExtraBold,
                  color = colors.successText
                )
              }

              Column(
                modifier = Modifier.weight(1f),
                horizontalAlignment = Alignment.CenterHorizontally
              ) {
                Text(
                  text = "PENDING",
                  fontSize = 10.5.sp,
                  fontWeight = FontWeight.Bold,
                  color = colors.textSecondary
                )
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                  text = "$pendingCount",
                  fontSize = 16.sp,
                  fontWeight = FontWeight.Bold,
                  color = if (pendingCount > 0) colors.textPrimary else colors.textSecondary
                )
              }

              Column(
                modifier = Modifier.weight(1f),
                horizontalAlignment = Alignment.End
              ) {
                Text(
                  text = "BEST STREAK",
                  fontSize = 10.5.sp,
                  fontWeight = FontWeight.Bold,
                  color = colors.textSecondary
                )
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                  text = "${bestStreak}d",
                  fontSize = 16.sp,
                  fontWeight = FontWeight.Bold,
                  color = colors.indigoText
                )
              }
            }
          }
        }

        Spacer(modifier = Modifier.height(10.dp))

        // Filter Pills
        Row(
          modifier = Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState()),
          horizontalArrangement = Arrangement.spacedBy(8.dp),
          verticalAlignment = Alignment.CenterVertically
        ) {
          HabitFilter.entries.forEach { filter ->
            val count = when (filter) {
              HabitFilter.ALL -> habits.size
              HabitFilter.PENDING -> habits.count { !it.isPaused && !it.isCompletedToday(now) }
              HabitFilter.DONE -> habits.count { !it.isPaused && it.isCompletedToday(now) }
              HabitFilter.PAUSED -> habits.count { it.isPaused }
            }
            BachatFilterChip(
              label = "${filter.label} ($count)",
              selected = selectedFilter == filter,
              onClick = { selectedFilter = filter }
            )
          }
        }

        Spacer(modifier = Modifier.height(10.dp))

        val showPermissionBanner = hasActiveReminderHabits &&
          (!hasNotificationPermission || !globalRemindersEnabled || !hasExactAlarmPermission)

        // Bounded List Space
        Box(
          modifier = Modifier
            .fillMaxWidth()
            .weight(1f)
        ) {
          if (filteredHabits.isEmpty()) {
            Column(modifier = Modifier.fillMaxSize()) {
              if (showPermissionBanner) {
                HabitPermissionBanner(
                  hasNotificationPermission = hasNotificationPermission,
                  globalRemindersEnabled = globalRemindersEnabled,
                  hasExactAlarmPermission = hasExactAlarmPermission,
                  onRequestNotificationPermission = {
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                      permissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                    }
                  },
                  onEnableGlobalReminders = onEnableGlobalReminders,
                  onRequestExactAlarm = {
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                      try {
                        val alarmIntent = Intent(
                          Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM,
                          Uri.parse("package:${context.packageName}")
                        )
                        context.startActivity(alarmIntent)
                      } catch (_: Exception) {
                        Toast.makeText(
                          context,
                          "Open App Settings > Alarms & reminders to allow exact scheduling",
                          Toast.LENGTH_SHORT
                        ).show()
                      }
                    }
                  }
                )
                Spacer(modifier = Modifier.height(8.dp))
              }
              Box(modifier = Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                EmptyState(
                  icon = Icons.Default.CheckCircle,
                  message = if (habits.isEmpty()) "No habits tracked yet" else "No ${selectedFilter.label.lowercase()} habits",
                  helperText = if (habits.isEmpty()) "Add a daily habit with an on-time reminder below" else "Try switching the filter pill above"
                )
              }
            }
          } else {
            LazyColumn(
              modifier = Modifier
                .fillMaxSize()
                .testTag("habit_list"),
              verticalArrangement = Arrangement.spacedBy(8.dp),
              contentPadding = PaddingValues(bottom = 4.dp)
            ) {
              items(filteredHabits, key = { it.id }) { habit ->
                HabitRowItem(
                  habit = habit,
                  now = now,
                  onToggleToday = { onToggleHabitToday(habit) },
                  onClick = { selectedHabitForAction = habit }
                )
              }
              if (showPermissionBanner) {
                item(key = "permission_banner") {
                  HabitPermissionBanner(
                    hasNotificationPermission = hasNotificationPermission,
                    globalRemindersEnabled = globalRemindersEnabled,
                    hasExactAlarmPermission = hasExactAlarmPermission,
                    onRequestNotificationPermission = {
                      if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                        permissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                      }
                    },
                    onEnableGlobalReminders = onEnableGlobalReminders,
                    onRequestExactAlarm = {
                      if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                        try {
                          val alarmIntent = Intent(
                            Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM,
                            Uri.parse("package:${context.packageName}")
                          )
                          context.startActivity(alarmIntent)
                        } catch (_: Exception) {
                          Toast.makeText(
                            context,
                            "Open App Settings > Alarms & reminders to allow exact scheduling",
                            Toast.LENGTH_SHORT
                          ).show()
                        }
                      }
                    }
                  )
                }
              }
            }
          }
        }

        Spacer(modifier = Modifier.height(10.dp))

        // Bottom Primary Action Button
        Button(
          onClick = onOpenNewHabit,
          shape = RoundedCornerShape(999.dp),
          colors = ButtonDefaults.buttonColors(
            containerColor = colors.ink,
            contentColor = colors.onInk
          ),
          contentPadding = PaddingValues(horizontal = 16.dp, vertical = 10.dp),
          modifier = Modifier
            .fillMaxWidth()
            .height(50.dp)
            .testTag("fab_add_habit")
        ) {
          Icon(imageVector = Icons.Default.Add, contentDescription = null, modifier = Modifier.size(18.dp))
          Spacer(modifier = Modifier.width(8.dp))
          Text(
            text = "Add Habit",
            fontSize = 15.sp,
            fontWeight = FontWeight.Bold,
            maxLines = 1
          )
        }

        Spacer(modifier = Modifier.height(12.dp))
      }
    }
  }

  selectedHabitForAction?.let { habit ->
    RowActionPopup(
      onDismiss = { selectedHabitForAction = null },
      onEdit = { onEditHabit(habit) },
      onDelete = { onDeleteHabit(habit) },
      secondaryActionLabel = if (habit.isPaused) "Resume Habit" else "Pause Habit",
      onSecondaryAction = { onTogglePauseHabit(habit) }
    )
  }

  promptHabit?.let { habit ->
    val isInterval = habit.isIntervalHabit()
    AlertDialog(
      onDismissRequest = onPromptHabitHandled,
      containerColor = colors.cardBackground,
      titleContentColor = colors.textPrimary,
      textContentColor = colors.textSecondary,
      title = {
        Text(
          text = "Did you complete ${habit.title}?",
          fontWeight = FontWeight.Bold,
          fontSize = 17.sp
        )
      },
      text = {
        Text(
          text = if (isInterval) {
            val done = habit.todayCheckInCount(now)
            val target = habit.targetCompletionsPerDay()
            "Completed or not? Today's progress: $done/$target. Tap Completed to log +1 check-in, or Not Completed to remind again in 15 min."
          } else {
            "Completed or not? Tap Completed to mark it done today, or Not Completed to get a follow-up reminder in 15 min."
          },
          fontSize = 13.5.sp
        )
      },
      confirmButton = {
        Button(
          onClick = {
            onMarkHabitCompleted(habit)
            onPromptHabitHandled()
          },
          colors = ButtonDefaults.buttonColors(
            containerColor = colors.ink,
            contentColor = colors.onInk
          ),
          modifier = Modifier.testTag("prompt_habit_completed_button")
        ) {
          Text(if (isInterval) "Completed (+1)" else "Completed")
        }
      },
      dismissButton = {
        TextButton(
          onClick = {
            onSnoozeHabitNotCompleted(habit)
            onPromptHabitHandled()
          },
          modifier = Modifier.testTag("prompt_habit_not_completed_button")
        ) {
          Text("Not Completed", color = colors.textSecondary)
        }
      },
      modifier = Modifier.testTag("habit_completion_prompt_dialog")
    )
  }
}

@Composable
private fun HabitPermissionBanner(
  hasNotificationPermission: Boolean,
  globalRemindersEnabled: Boolean,
  hasExactAlarmPermission: Boolean,
  onRequestNotificationPermission: () -> Unit,
  onEnableGlobalReminders: () -> Unit,
  onRequestExactAlarm: () -> Unit
) {
  val colors = BachatTheme.colors
  val isNotifMissing = !hasNotificationPermission
  val isGlobalOff = hasNotificationPermission && !globalRemindersEnabled

  Surface(
    shape = RoundedCornerShape(14.dp),
    color = colors.surface,
    border = BorderStroke(0.8.dp, BachatWarning.copy(alpha = 0.45f)),
    modifier = Modifier
      .fillMaxWidth()
      .testTag("habit_permission_banner")
  ) {
    Row(
      modifier = Modifier
        .fillMaxWidth()
        .padding(horizontal = 12.dp, vertical = 7.dp),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.SpaceBetween
    ) {
      Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
          .weight(1f)
          .padding(end = 8.dp)
      ) {
        Icon(
          imageVector = if (isNotifMissing || isGlobalOff) {
            Icons.Default.NotificationsOff
          } else {
            Icons.Default.AccessAlarm
          },
          contentDescription = null,
          tint = BachatWarning,
          modifier = Modifier.size(16.dp)
        )
        Spacer(modifier = Modifier.width(8.dp))
        Column {
          Text(
            text = when {
              isNotifMissing -> "Notifications are disabled"
              isGlobalOff -> "Habit reminders are off"
              else -> "Allow exact alarms"
            },
            fontSize = 12.sp,
            fontWeight = FontWeight.Bold,
            color = colors.textPrimary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
          )
          Text(
            text = when {
              isNotifMissing -> "Tap Allow for habit check-in alerts"
              isGlobalOff -> "Turn on reminders to ask on time"
              else -> "For on-time reminders on Android 14+"
            },
            fontSize = 10.5.sp,
            color = colors.textSecondary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
          )
        }
      }

      Button(
        onClick = {
          when {
            isNotifMissing -> onRequestNotificationPermission()
            isGlobalOff -> onEnableGlobalReminders()
            !hasExactAlarmPermission -> onRequestExactAlarm()
          }
        },
        shape = RoundedCornerShape(999.dp),
        colors = ButtonDefaults.buttonColors(
          containerColor = colors.ink,
          contentColor = colors.onInk
        ),
        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp),
        modifier = Modifier
          .heightIn(min = 32.dp)
          .testTag(
            when {
              isNotifMissing -> "habit_allow_notifications_button"
              isGlobalOff -> "habit_enable_global_reminders_button"
              else -> "habit_allow_exact_alarm_button"
            }
          )
      ) {
        Text(
          text = if (isGlobalOff) "Turn On" else "Allow",
          fontSize = 11.sp,
          fontWeight = FontWeight.Bold
        )
      }
    }
  }
}

@Composable
private fun HabitRowItem(
  habit: Habit,
  now: Calendar,
  onToggleToday: () -> Unit,
  onClick: () -> Unit,
  modifier: Modifier = Modifier
) {
  val colors = BachatTheme.colors
  val isDone = habit.isCompletedToday(now)
  val isInterval = habit.isIntervalHabit()
  val todayDone = habit.todayCheckInCount(now)
  val todayTarget = habit.targetCompletionsPerDay()
  val streak = habit.currentStreak(now)
  val last7 = remember(habit.completedDateKeys) { habit.last7DaysStatus(now) }
  val accentColor = Color(habit.colorHex)

  AppCard(
    modifier = modifier
      .fillMaxWidth()
      .clickable { onClick() }
      .testTag("habit_row_${habit.id}")
  ) {
    Row(
      modifier = Modifier.fillMaxWidth(),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.SpaceBetween
    ) {
      Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
          .weight(1f)
          .padding(end = 10.dp)
      ) {
        Box(
          modifier = Modifier
            .size(42.dp)
            .clip(CircleShape)
            .background(
              when {
                habit.isPaused -> colors.surface
                isDone -> colors.successTint
                else -> accentColor.copy(alpha = 0.16f)
              }
            ),
          contentAlignment = Alignment.Center
        ) {
          Icon(
            imageVector = if (isDone && !habit.isPaused) {
              Icons.Default.CheckCircle
            } else {
              getCategoryIcon(habit.category, habit.iconName)
            },
            contentDescription = habit.title,
            tint = when {
              habit.isPaused -> colors.textSecondary
              isDone -> BachatSuccess
              else -> accentColor
            },
            modifier = Modifier.size(21.dp)
          )
        }

        Spacer(modifier = Modifier.width(12.dp))

        Column(modifier = Modifier.weight(1f)) {
          Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
          ) {
            Text(
              text = habit.title,
              fontSize = 15.sp,
              fontWeight = FontWeight.Bold,
              color = if (habit.isPaused) colors.textSecondary else colors.textPrimary,
              maxLines = 1,
              overflow = TextOverflow.Ellipsis,
              modifier = Modifier.weight(1f, fill = false)
            )
            if (habit.isPaused) {
              BadgePill(
                text = "Paused",
                backgroundColor = colors.surface,
                textColor = colors.textSecondary
              )
            } else if (streak > 0) {
              BadgePill(
                text = "${streak}d streak",
                backgroundColor = colors.indigoTint,
                textColor = colors.indigoText
              )
            }
          }

          Spacer(modifier = Modifier.height(4.dp))

          Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
          ) {
            Row(
              verticalAlignment = Alignment.CenterVertically,
              modifier = Modifier.weight(1f, fill = false)
            ) {
              Icon(
                imageVector = if (habit.reminderEnabled && !habit.isPaused) {
                  Icons.Default.NotificationsActive
                } else {
                  Icons.Default.NotificationsOff
                },
                contentDescription = null,
                tint = if (habit.reminderEnabled && !habit.isPaused) accentColor else colors.textSecondary,
                modifier = Modifier.size(12.dp)
              )
              Spacer(modifier = Modifier.width(3.dp))
              Text(
                text = habit.formattedReminderSummary(),
                fontSize = 11.sp,
                fontWeight = FontWeight.Medium,
                color = colors.textSecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
              )
            }

            // 7-day completion dots
            Row(
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.spacedBy(3.dp)
            ) {
              last7.forEach { (dayLetter, completed) ->
                Box(
                  modifier = Modifier
                    .size(14.dp)
                    .clip(CircleShape)
                    .background(
                      if (completed) accentColor else colors.surface
                    )
                    .border(
                      width = 0.6.dp,
                      color = if (completed) accentColor else colors.divider,
                      shape = CircleShape
                    ),
                  contentAlignment = Alignment.Center
                ) {
                  Text(
                    text = dayLetter,
                    fontSize = 7.5.sp,
                    fontWeight = FontWeight.Bold,
                    color = if (completed) Color.White else colors.textSecondary
                  )
                }
              }
            }
          }
        }
      }

      if (!habit.isPaused) {
        Button(
          onClick = onToggleToday,
          shape = RoundedCornerShape(999.dp),
          colors = ButtonDefaults.buttonColors(
            containerColor = if (isDone) colors.successTint else colors.ink,
            contentColor = if (isDone) colors.successText else colors.onInk
          ),
          contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
          modifier = Modifier
            .heightIn(min = 48.dp)
            .testTag("habit_toggle_${habit.id}")
        ) {
          if (isDone) {
            Icon(
              imageVector = Icons.Default.Check,
              contentDescription = null,
              modifier = Modifier.size(15.dp)
            )
            Spacer(modifier = Modifier.width(4.dp))
            Text(
              text = if (isInterval) "$todayDone/$todayTarget" else "Done",
              fontSize = 12.sp,
              fontWeight = FontWeight.Bold,
              maxLines = 1
            )
          } else {
            Text(
              text = if (isInterval) "+1 ($todayDone/$todayTarget)" else "Mark",
              fontSize = 12.sp,
              fontWeight = FontWeight.Bold,
              maxLines = 1
            )
          }
        }
      }
    }
  }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun NewHabitSheet(
  editingHabit: Habit? = null,
  onDismiss: () -> Unit,
  onSave: (
    title: String,
    category: String,
    iconName: String,
    colorHex: Long,
    reminderHour: Int,
    reminderMinute: Int,
    reminderEnabled: Boolean,
    reminderFrequencyType: String,
    intervalHours: Int,
    windowEndHour: Int,
    windowEndMinute: Int
  ) -> Unit
) {
  val context = LocalContext.current
  val keyboardController = LocalSoftwareKeyboardController.current
  val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
  val colors = BachatTheme.colors
  val isEditing = editingHabit != null

  var title by remember { mutableStateOf(editingHabit?.title ?: "") }
  var category by remember { mutableStateOf(editingHabit?.category ?: HABIT_CATEGORIES.first()) }
  var iconName by remember { mutableStateOf(editingHabit?.iconName ?: "WaterDrop") }
  var colorHex by remember { mutableLongStateOf(editingHabit?.colorHex ?: 0xFF06B6D4L) }
  var reminderHour by remember { mutableIntStateOf(editingHabit?.reminderHour ?: 8) }
  var reminderMinute by remember { mutableIntStateOf(editingHabit?.reminderMinute ?: 0) }
  var reminderEnabled by remember { mutableStateOf(editingHabit?.reminderEnabled ?: true) }
  var frequencyType by remember { mutableStateOf(editingHabit?.reminderFrequencyType ?: Habit.FREQUENCY_DAILY) }
  var intervalHours by remember { mutableIntStateOf(editingHabit?.intervalHours ?: 1) }
  var windowEndHour by remember { mutableIntStateOf(editingHabit?.windowEndHour ?: 22) }
  var windowEndMinute by remember { mutableIntStateOf(editingHabit?.windowEndMinute ?: 0) }

  val isInterval = frequencyType == Habit.FREQUENCY_INTERVAL
  val dailyTargetCount = remember(isInterval, reminderHour, reminderMinute, windowEndHour, windowEndMinute, intervalHours) {
    Habit(
      title = title,
      reminderHour = reminderHour,
      reminderMinute = reminderMinute,
      reminderFrequencyType = frequencyType,
      intervalHours = intervalHours,
      windowEndHour = windowEndHour,
      windowEndMinute = windowEndMinute
    ).targetCompletionsPerDay()
  }

  var hasNotificationPermission by remember {
    mutableStateOf(RecurringBillAndAlertWorker.hasNotificationPermission(context))
  }

  val notificationPermissionLauncher = rememberLauncherForActivityResult(
    contract = ActivityResultContracts.RequestPermission()
  ) { granted ->
    hasNotificationPermission = granted
    if (granted) {
      reminderEnabled = true
    } else {
      reminderEnabled = false
      Toast.makeText(
        context,
        "Enable notification permission to receive habit reminders",
        Toast.LENGTH_SHORT
      ).show()
    }
  }

  LaunchedEffect(Unit) {
    if (!isEditing && reminderEnabled && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
      ContextCompat.checkSelfPermission(
        context,
        Manifest.permission.POST_NOTIFICATIONS
      ) != PackageManager.PERMISSION_GRANTED
    ) {
      try {
        notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
      } catch (_: Exception) {
      }
    }
  }

  val formattedStartTime = remember(reminderHour, reminderMinute) {
    Habit.formatHourMinute(reminderHour, reminderMinute)
  }
  val formattedEndTime = remember(windowEndHour, windowEndMinute) {
    Habit.formatHourMinute(windowEndHour, windowEndMinute)
  }

  fun handleDismiss() {
    keyboardController?.hide()
    onDismiss()
  }

  ModalBottomSheet(
    onDismissRequest = { handleDismiss() },
    sheetState = sheetState,
    containerColor = colors.cardBackground,
    shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
    dragHandle = {
      Box(
        modifier = Modifier
          .padding(top = 8.dp, bottom = 4.dp)
          .size(width = 36.dp, height = 4.dp)
          .clip(RoundedCornerShape(999.dp))
          .background(colors.textSecondary.copy(alpha = 0.3f))
      )
    }
  ) {
    Column(
      modifier = Modifier
        .fillMaxWidth()
        .verticalScroll(rememberScrollState())
        .imePadding()
        .padding(horizontal = 20.dp, vertical = 2.dp)
        .testTag("new_habit_sheet")
    ) {
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
      ) {
        Text(
          text = if (isEditing) "Edit Habit" else "New Habit",
          fontSize = 17.sp,
          fontWeight = FontWeight.Bold,
          color = colors.textPrimary
        )
        IconButton(onClick = { handleDismiss() }, modifier = Modifier.size(30.dp)) {
          Icon(
            imageVector = Icons.Default.Close,
            contentDescription = "Close",
            tint = colors.textSecondary,
            modifier = Modifier.size(18.dp)
          )
        }
      }

      Spacer(modifier = Modifier.height(4.dp))

      // Habit Name
      OutlinedTextField(
        value = title,
        onValueChange = { title = it },
        label = { Text("Habit Name (e.g. Drink Water, Morning Walk)", fontSize = 12.sp) },
        singleLine = true,
        shape = RoundedCornerShape(14.dp),
        colors = OutlinedTextFieldDefaults.colors(
          focusedContainerColor = colors.surface,
          unfocusedContainerColor = colors.surface,
          focusedBorderColor = colors.ink,
          unfocusedBorderColor = colors.divider,
          focusedTextColor = colors.textPrimary,
          unfocusedTextColor = colors.textPrimary,
          focusedLabelColor = colors.ink,
          unfocusedLabelColor = colors.textSecondary,
          cursorColor = colors.ink
        ),
        modifier = Modifier
          .fillMaxWidth()
          .heightIn(min = 48.dp)
          .testTag("habit_title_input")
      )

      Spacer(modifier = Modifier.height(6.dp))

      // Category Chips
      Row(
        modifier = Modifier
          .fillMaxWidth()
          .horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(6.dp)
      ) {
        HABIT_CATEGORIES.forEach { cat ->
          BachatFilterChip(
            label = cat,
            selected = category.equals(cat, ignoreCase = true),
            onClick = {
              category = cat
              if (!isEditing) {
                iconName = defaultIconForHabitCategory(cat)
              }
            }
          )
        }
      }

      Spacer(modifier = Modifier.height(6.dp))

      // Icon Row
      Row(
        modifier = Modifier
          .fillMaxWidth()
          .horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(7.dp)
      ) {
        HABIT_ICON_KEYS.forEach { key ->
          val isSelected = iconName == key
          val icon = CATEGORY_ICON_MAP[key] ?: Icons.Default.CheckCircle
          Box(
            modifier = Modifier
              .size(32.dp)
              .clip(CircleShape)
              .background(if (isSelected) Color(colorHex) else colors.surface)
              .border(
                width = if (isSelected) 1.5.dp else 0.8.dp,
                color = if (isSelected) Color(colorHex) else colors.divider,
                shape = CircleShape
              )
              .clickable { iconName = key },
            contentAlignment = Alignment.Center
          ) {
            Icon(
              imageVector = icon,
              contentDescription = key,
              tint = if (isSelected) Color.White else colors.textPrimary,
              modifier = Modifier.size(16.dp)
            )
          }
        }
      }

      Spacer(modifier = Modifier.height(6.dp))

      // Accent Color Dots
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
      ) {
        PRESET_CATEGORY_COLORS.take(8).forEach { colorVal ->
          val isSelected = colorHex == colorVal
          Box(
            modifier = Modifier
              .size(22.dp)
              .clip(CircleShape)
              .background(Color(colorVal))
              .clickable { colorHex = colorVal }
              .then(
                if (isSelected) {
                  Modifier
                    .border(1.5.dp, colors.cardBackground, CircleShape)
                    .border(3.dp, Color(colorVal), CircleShape)
                } else {
                  Modifier
                }
              ),
            contentAlignment = Alignment.Center
          ) {
            if (isSelected) {
              Icon(
                imageVector = Icons.Default.Check,
                contentDescription = "Selected color",
                tint = Color.White,
                modifier = Modifier.size(12.dp)
              )
            }
          }
        }
      }

      Spacer(modifier = Modifier.height(6.dp))

      // Schedule Frequency Toggle: Once Daily vs Every Few Hours
      SegmentedToggle(
        options = listOf("Once Daily", "Every Few Hours"),
        selectedIndex = if (isInterval) 1 else 0,
        onSelect = { idx ->
          frequencyType = if (idx == 1) Habit.FREQUENCY_INTERVAL else Habit.FREQUENCY_DAILY
        },
        modifier = Modifier.testTag("habit_frequency_toggle")
      )

      Spacer(modifier = Modifier.height(6.dp))

      // On-Time Notification Card (Daily or Hourly Window)
      Surface(
        shape = RoundedCornerShape(16.dp),
        color = colors.surface,
        border = BorderStroke(0.8.dp, colors.divider),
        modifier = Modifier.fillMaxWidth()
      ) {
        Column(
          modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp, vertical = 7.dp)
        ) {
          Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
          ) {
            Row(
              verticalAlignment = Alignment.CenterVertically,
              modifier = Modifier.weight(1f)
            ) {
              Icon(
                imageVector = Icons.Default.AccessAlarm,
                contentDescription = null,
                tint = if (reminderEnabled) Color(colorHex) else colors.textSecondary,
                modifier = Modifier.size(18.dp)
              )
              Spacer(modifier = Modifier.width(8.dp))
              Column {
                Text(
                  text = if (isInterval) "Hourly Reminder" else "Daily Notification",
                  fontSize = 13.sp,
                  fontWeight = FontWeight.SemiBold,
                  color = colors.textPrimary
                )
                Text(
                  text = when {
                    !reminderEnabled -> "Reminder paused"
                    !hasNotificationPermission -> "Notification permission needed"
                    isInterval -> "${dailyTargetCount}x/day • Every ${intervalHours}h"
                    else -> "Asks Completed or Not on time"
                  },
                  fontSize = 10.5.sp,
                  color = if (reminderEnabled && !hasNotificationPermission) BachatWarning else colors.textSecondary
                )
              }
            }

            Row(
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
              if (!isInterval) {
                Surface(
                  shape = RoundedCornerShape(999.dp),
                  color = colors.cardBackground,
                  border = BorderStroke(0.8.dp, colors.divider),
                  modifier = Modifier
                    .clip(RoundedCornerShape(999.dp))
                    .clickable {
                      TimePickerDialog(
                        context,
                        { _, selectedHour, selectedMinute ->
                          reminderHour = selectedHour
                          reminderMinute = selectedMinute
                          reminderEnabled = true
                        },
                        reminderHour,
                        reminderMinute,
                        false
                      ).show()
                    }
                    .testTag("habit_reminder_time_button")
                ) {
                  Text(
                    text = formattedStartTime,
                    fontSize = 11.5.sp,
                    fontWeight = FontWeight.Bold,
                    color = colors.textPrimary,
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                  )
                }
              }

              Switch(
                checked = reminderEnabled,
                onCheckedChange = { checked ->
                  if (!checked) {
                    reminderEnabled = false
                  } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                    ContextCompat.checkSelfPermission(
                      context,
                      Manifest.permission.POST_NOTIFICATIONS
                    ) != PackageManager.PERMISSION_GRANTED
                  ) {
                    notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                  } else {
                    reminderEnabled = true
                  }
                },
                colors = SwitchDefaults.colors(
                  checkedThumbColor = colors.onInk,
                  checkedTrackColor = colors.ink,
                  uncheckedThumbColor = if (colors.isDark) Color(0xFFE4E4E7) else Color.White,
                  uncheckedTrackColor = if (colors.isDark) Color(0xFF3F3F46) else Color(0xFFD1D5DB),
                  uncheckedBorderColor = Color.Transparent
                ),
                modifier = Modifier.testTag("habit_reminder_switch")
              )
            }
          }

          if (isInterval) {
            Spacer(modifier = Modifier.height(5.dp))

            // Repeat interval pills: 1h, 2h, 3h, 4h, 6h
            Row(
              modifier = Modifier.fillMaxWidth(),
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.spacedBy(5.dp)
            ) {
              Text(
                text = "Every",
                fontSize = 11.5.sp,
                fontWeight = FontWeight.SemiBold,
                color = colors.textSecondary
              )
              listOf(1, 2, 3, 4, 6).forEach { hrs ->
                val selected = intervalHours == hrs
                Surface(
                  onClick = { intervalHours = hrs },
                  shape = RoundedCornerShape(999.dp),
                  color = if (selected) colors.ink else colors.cardBackground,
                  border = BorderStroke(0.8.dp, if (selected) colors.ink else colors.divider),
                  modifier = Modifier.testTag("habit_interval_${hrs}h")
                ) {
                  Text(
                    text = "${hrs}h",
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold,
                    color = if (selected) colors.onInk else colors.textPrimary,
                    modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp)
                  )
                }
              }
            }

            Spacer(modifier = Modifier.height(5.dp))

            // Active Window Row: From [8:00 AM] to [10:00 PM]
            Row(
              modifier = Modifier.fillMaxWidth(),
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
              Text(
                text = "From",
                fontSize = 11.5.sp,
                fontWeight = FontWeight.SemiBold,
                color = colors.textSecondary
              )
              Surface(
                shape = RoundedCornerShape(999.dp),
                color = colors.cardBackground,
                border = BorderStroke(0.8.dp, colors.divider),
                modifier = Modifier
                  .clip(RoundedCornerShape(999.dp))
                  .clickable {
                    TimePickerDialog(
                      context,
                      { _, selectedHour, selectedMinute ->
                        reminderHour = selectedHour
                        reminderMinute = selectedMinute
                        if (selectedHour * 60 + selectedMinute > windowEndHour * 60 + windowEndMinute) {
                          windowEndHour = selectedHour
                          windowEndMinute = selectedMinute
                        }
                        reminderEnabled = true
                      },
                      reminderHour,
                      reminderMinute,
                      false
                    ).show()
                  }
                  .testTag("habit_reminder_time_button")
              ) {
                Text(
                  text = formattedStartTime,
                  fontSize = 11.5.sp,
                  fontWeight = FontWeight.Bold,
                  color = colors.textPrimary,
                  modifier = Modifier.padding(horizontal = 9.dp, vertical = 5.dp)
                )
              }

              Text(
                text = "to",
                fontSize = 11.5.sp,
                fontWeight = FontWeight.SemiBold,
                color = colors.textSecondary
              )

              Surface(
                shape = RoundedCornerShape(999.dp),
                color = colors.cardBackground,
                border = BorderStroke(0.8.dp, colors.divider),
                modifier = Modifier
                  .clip(RoundedCornerShape(999.dp))
                  .clickable {
                    TimePickerDialog(
                      context,
                      { _, selectedHour, selectedMinute ->
                        val startTotal = reminderHour * 60 + reminderMinute
                        val endTotal = selectedHour * 60 + selectedMinute
                        if (endTotal < startTotal) {
                          windowEndHour = reminderHour
                          windowEndMinute = reminderMinute
                          Toast.makeText(
                            context,
                            "End time adjusted to match start time",
                            Toast.LENGTH_SHORT
                          ).show()
                        } else {
                          windowEndHour = selectedHour
                          windowEndMinute = selectedMinute
                        }
                        reminderEnabled = true
                      },
                      windowEndHour,
                      windowEndMinute,
                      false
                    ).show()
                  }
                  .testTag("habit_window_end_time_button")
              ) {
                Text(
                  text = formattedEndTime,
                  fontSize = 11.5.sp,
                  fontWeight = FontWeight.Bold,
                  color = colors.textPrimary,
                  modifier = Modifier.padding(horizontal = 9.dp, vertical = 5.dp)
                )
              }
            }
          }
        }
      }

      Spacer(modifier = Modifier.height(8.dp))

      // Footer Buttons
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(10.dp)
      ) {
        Button(
          onClick = { handleDismiss() },
          shape = RoundedCornerShape(999.dp),
          colors = ButtonDefaults.buttonColors(
            containerColor = colors.dangerTint,
            contentColor = colors.dangerText
          ),
          contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
          modifier = Modifier
            .weight(0.35f)
            .height(44.dp)
        ) {
          Text("Cancel", fontSize = 14.sp, fontWeight = FontWeight.Bold, maxLines = 1)
        }

        Button(
          onClick = {
            if (title.isNotBlank()) {
              keyboardController?.hide()
              onSave(
                title.trim(),
                category,
                iconName,
                colorHex,
                reminderHour,
                reminderMinute,
                reminderEnabled,
                frequencyType,
                intervalHours,
                windowEndHour,
                windowEndMinute
              )
            }
          },
          enabled = title.isNotBlank(),
          shape = RoundedCornerShape(999.dp),
          colors = ButtonDefaults.buttonColors(
            containerColor = colors.ink,
            contentColor = colors.onInk,
            disabledContainerColor = colors.surface,
            disabledContentColor = colors.textSecondary
          ),
          contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
          modifier = Modifier
            .weight(0.65f)
            .height(44.dp)
            .testTag("save_habit_button")
        ) {
          Text(
            text = if (isEditing) "Update Habit" else "Save Habit",
            fontSize = 14.5.sp,
            fontWeight = FontWeight.Bold,
            maxLines = 1
          )
        }
      }

      Spacer(modifier = Modifier.height(8.dp))
    }
  }
}
