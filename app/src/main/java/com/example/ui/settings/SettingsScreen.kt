package com.example.ui.settings

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.ArrowForwardIos
import androidx.compose.material.icons.filled.ArrowDownward
import androidx.compose.material.icons.filled.ArrowUpward
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.Category
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.LockReset
import androidx.compose.material.icons.filled.Star
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import com.example.data.local.AppSettings
import com.example.data.model.AppThemeMode
import com.example.data.model.CategoryItem
import com.example.data.model.Habit
import com.example.data.model.RecurringBill
import com.example.data.model.TransactionType
import com.example.ui.components.ConfirmDialog
import com.example.ui.components.SegmentedToggle
import com.example.ui.components.ToggleSwitchRow
import com.example.ui.theme.BachatAccentIndigo
import com.example.ui.theme.BachatDanger
import com.example.ui.theme.BachatSuccess
import com.example.ui.theme.BachatTheme
import kotlinx.coroutines.launch
import java.io.File
import java.io.FileOutputStream

@Composable
fun SettingsScreen(
  appSettings: AppSettings,
  categories: List<CategoryItem> = emptyList(),
  bills: List<RecurringBill> = emptyList(),
  habits: List<Habit> = emptyList(),
  onBackClick: () -> Unit,
  onNavigateToPinSetup: () -> Unit,
  onClearPin: () -> Unit = {},
  onNavigateToAllGoals: () -> Unit,
  onNavigateToBills: () -> Unit = {},
  onNavigateToHabits: () -> Unit = {},
  onSetThemeMode: (AppThemeMode) -> Unit,
  onSetSecretLockEnabled: (Boolean) -> Unit,
  onSetUseBiometric: (Boolean) -> Unit,
  onSetGoalAlertsEnabled: (Boolean) -> Unit,
  onSetShowGoalsOnDashboard: (Boolean) -> Unit,
  onSetShowBillsOnDashboard: (Boolean) -> Unit = {},
  onSetShowHabitsOnDashboard: (Boolean) -> Unit = {},
  onSetHabitRemindersEnabled: (Boolean) -> Unit = {},
  onAddCategory: (name: String, type: TransactionType, iconName: String, colorHex: Long) -> Unit = { _, _, _, _ -> },
  onUpdateCategory: (CategoryItem, String) -> Unit = { _, _ -> },
  onDeleteCategory: (CategoryItem) -> Unit = {},
  onResetCategories: () -> Unit = {},
  onExportJson: () -> String,
  onImportJson: (String, () -> Unit) -> Unit,
  modifier: Modifier = Modifier
) {
  val context = LocalContext.current
  val colors = BachatTheme.colors
  val scope = rememberCoroutineScope()
  val pagerState = rememberPagerState(pageCount = { 2 })

  var showImportConfirmDialog by remember { mutableStateOf(false) }
  var showRemovePinConfirmDialog by remember { mutableStateOf(false) }
  var pendingImportJsonContent by remember { mutableStateOf<String?>(null) }
  var showCategoryManagementSheet by remember { mutableStateOf(false) }
  var pendingNotificationAction by remember { mutableStateOf<(() -> Unit)?>(null) }

  // Runtime Notification Permission Launcher (Android 13+)
  val notificationPermissionLauncher = rememberLauncherForActivityResult(
    contract = ActivityResultContracts.RequestPermission()
  ) { granted ->
    if (granted) {
      pendingNotificationAction?.invoke()
    } else {
      Toast.makeText(context, "Enable notifications in system settings to receive alerts", Toast.LENGTH_SHORT).show()
    }
    pendingNotificationAction = null
  }

  // JSON File Picker Launcher (SAF document picker — requires zero storage permissions)
  val jsonPickerLauncher = rememberLauncherForActivityResult(
    contract = ActivityResultContracts.OpenDocument()
  ) { uri: Uri? ->
    uri?.let {
      try {
        val content = context.contentResolver.openInputStream(it)?.bufferedReader()?.use { reader ->
          reader.readText()
        }
        if (content != null) {
          pendingImportJsonContent = content
          showImportConfirmDialog = true
        }
      } catch (e: Exception) {
        Toast.makeText(context, "Failed to read file: ${e.message}", Toast.LENGTH_SHORT).show()
      }
    }
  }

  fun handleExportJson() {
    try {
      val json = onExportJson()
      val cacheDir = File(context.cacheDir, "backups").apply { mkdirs() }
      val file = File(cacheDir, "MyExpense_Backup_${System.currentTimeMillis()}.json")
      FileOutputStream(file).use { it.write(json.toByteArray()) }

      val fileUri = FileProvider.getUriForFile(
        context,
        "${context.packageName}.fileprovider",
        file
      )
      val shareIntent = Intent(Intent.ACTION_SEND).apply {
        type = "application/json"
        putExtra(Intent.EXTRA_STREAM, fileUri)
        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
      }
      context.startActivity(Intent.createChooser(shareIntent, "Export My Expense Backup"))
    } catch (e: Exception) {
      Toast.makeText(context, "Export error: ${e.message}", Toast.LENGTH_SHORT).show()
    }
  }

  Scaffold(
    topBar = {
      Box(
        modifier = Modifier
          .fillMaxWidth()
          .background(colors.background)
          .padding(horizontal = 12.dp, vertical = 6.dp)
      ) {
        IconButton(
          onClick = onBackClick,
          modifier = Modifier
            .align(Alignment.CenterStart)
            .testTag("settings_back_button")
        ) {
          Icon(
            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
            contentDescription = "Back",
            tint = colors.textPrimary
          )
        }

        Text(
          text = "Settings",
          fontSize = 21.sp,
          fontWeight = FontWeight.Bold,
          color = colors.textPrimary,
          modifier = Modifier.align(Alignment.Center)
        )
      }
    },
    containerColor = colors.background,
    modifier = modifier.testTag("settings_screen")
  ) { padding ->
    Box(
      modifier = Modifier
        .fillMaxSize()
        .padding(padding),
      contentAlignment = Alignment.TopCenter
    ) {
      // Non-scrollable single-viewport Column with 2 instant-switch tabs
      Column(
        modifier = Modifier
          .fillMaxSize()
          .widthIn(max = 680.dp)
          .padding(horizontal = 20.dp, vertical = 2.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
      ) {
        SegmentedToggle(
          options = listOf("General", "Security & Data"),
          selectedIndex = pagerState.currentPage,
          onSelect = { page -> scope.launch { pagerState.animateScrollToPage(page) } }
        )

        HorizontalPager(
          state = pagerState,
          modifier = Modifier
            .fillMaxWidth()
            .weight(1f)
        ) { page ->
          if (page == 0) {
            // TAB 0: GENERAL (Appearance, Management Hub, Dashboard & Alert toggles)
            Column(
              modifier = Modifier.fillMaxSize(),
              verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
              // Appearance
              Column(modifier = Modifier.fillMaxWidth()) {
                Text(
                  text = "APPEARANCE",
                  fontSize = 11.sp,
                  fontWeight = FontWeight.SemiBold,
                  letterSpacing = 0.5.sp,
                  color = colors.textSecondary
                )
                Spacer(modifier = Modifier.height(6.dp))
                val themeOptions = listOf(AppThemeMode.SYSTEM, AppThemeMode.LIGHT, AppThemeMode.DARK)
                val selectedThemeIdx = themeOptions.indexOf(appSettings.themeMode).coerceAtLeast(0)
                SegmentedToggle(
                  options = listOf("System", "Light", "Dark"),
                  selectedIndex = selectedThemeIdx,
                  onSelect = { index -> onSetThemeMode(themeOptions[index]) },
                  modifier = Modifier.testTag("theme_mode_toggle")
                )
              }

              // Quick Management Bento Tiles
              Column(modifier = Modifier.fillMaxWidth()) {
                Text(
                  text = "MANAGE",
                  fontSize = 11.sp,
                  fontWeight = FontWeight.SemiBold,
                  letterSpacing = 0.5.sp,
                  color = colors.textSecondary
                )
                Spacer(modifier = Modifier.height(6.dp))
                Row(
                  modifier = Modifier.fillMaxWidth(),
                  horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                  SettingsQuickTile(
                    icon = Icons.Default.Category,
                    iconTint = colors.indigoText,
                    bgColor = colors.indigoTint,
                    title = "Categories",
                    subtitle = "${categories.size}",
                    onClick = { showCategoryManagementSheet = true },
                    modifier = Modifier
                      .weight(1f)
                      .testTag("manage_categories_settings_card")
                  )
                  SettingsQuickTile(
                    icon = Icons.Default.Star,
                    iconTint = colors.successText,
                    bgColor = colors.successTint,
                    title = "Goals",
                    subtitle = "Budgets",
                    onClick = onNavigateToAllGoals,
                    modifier = Modifier
                      .weight(1f)
                      .testTag("manage_goals_row")
                  )
                  SettingsQuickTile(
                    icon = Icons.Default.CalendarMonth,
                    iconTint = colors.textPrimary,
                    bgColor = colors.surface,
                    title = "Bills",
                    subtitle = "${bills.count { !it.isPaused }}",
                    onClick = onNavigateToBills,
                    modifier = Modifier
                      .weight(1f)
                      .testTag("manage_bills_row")
                  )
                  SettingsQuickTile(
                    icon = Icons.Default.CheckCircle,
                    iconTint = BachatSuccess,
                    bgColor = colors.successTint,
                    title = "Habits",
                    subtitle = "${habits.count { !it.isPaused }}",
                    onClick = onNavigateToHabits,
                    modifier = Modifier
                      .weight(1f)
                      .testTag("manage_habits_row")
                  )
                }
              }

              // Preferences & Notifications
              Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(6.dp)
              ) {
                Text(
                  text = "PREFERENCES & ALERTS",
                  fontSize = 11.sp,
                  fontWeight = FontWeight.SemiBold,
                  letterSpacing = 0.5.sp,
                  color = colors.textSecondary
                )

                ToggleSwitchRow(
                  title = "Show Goals on Dashboard",
                  subtitle = "Display spending limits on home",
                  checked = appSettings.showGoalsOnDashboard,
                  onCheckedChange = { onSetShowGoalsOnDashboard(it) },
                  verticalPadding = 9.dp,
                  modifier = Modifier.testTag("show_goals_toggle")
                )

                ToggleSwitchRow(
                  title = "Show Habits on Dashboard",
                  subtitle = "Display daily habit progress on home",
                  checked = appSettings.showHabitsOnDashboard,
                  onCheckedChange = { onSetShowHabitsOnDashboard(it) },
                  verticalPadding = 9.dp,
                  modifier = Modifier.testTag("show_habits_toggle")
                )

                ToggleSwitchRow(
                  title = "Show Due Bills on Dashboard",
                  subtitle = "Only shows when due within 2 days",
                  checked = appSettings.showBillsOnDashboard,
                  onCheckedChange = { onSetShowBillsOnDashboard(it) },
                  verticalPadding = 9.dp,
                  modifier = Modifier.testTag("show_bills_toggle")
                )

                ToggleSwitchRow(
                  title = "Daily Habit Reminders",
                  subtitle = "On-time notifications for active habits",
                  checked = appSettings.habitRemindersEnabled,
                  onCheckedChange = { checked ->
                    if (!checked) {
                      onSetHabitRemindersEnabled(false)
                    } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                      ContextCompat.checkSelfPermission(
                        context,
                        Manifest.permission.POST_NOTIFICATIONS
                      ) != PackageManager.PERMISSION_GRANTED
                    ) {
                      pendingNotificationAction = { onSetHabitRemindersEnabled(true) }
                      notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                    } else {
                      onSetHabitRemindersEnabled(true)
                    }
                  },
                  verticalPadding = 9.dp,
                  modifier = Modifier.testTag("habit_reminders_toggle")
                )

                ToggleSwitchRow(
                  title = "Goal & overspend alerts",
                  subtitle = "Notify when limits are approached",
                  checked = appSettings.goalAlertsEnabled,
                  onCheckedChange = { checked ->
                    if (!checked) {
                      onSetGoalAlertsEnabled(false)
                    } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                      ContextCompat.checkSelfPermission(
                        context,
                        Manifest.permission.POST_NOTIFICATIONS
                      ) != PackageManager.PERMISSION_GRANTED
                    ) {
                      pendingNotificationAction = { onSetGoalAlertsEnabled(true) }
                      notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                    } else {
                      onSetGoalAlertsEnabled(true)
                    }
                  },
                  verticalPadding = 9.dp,
                  modifier = Modifier.testTag("goal_alerts_toggle")
                )
              }
            }
          } else {
            // TAB 1: SECURITY & DATA BACKUP
            Column(
              modifier = Modifier.fillMaxSize(),
              verticalArrangement = Arrangement.SpaceBetween
            ) {
              Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                // Security Controls
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                  Text(
                    text = "SECURITY",
                    fontSize = 11.sp,
                    fontWeight = FontWeight.SemiBold,
                    letterSpacing = 0.5.sp,
                    color = colors.textSecondary
                  )

                  ToggleSwitchRow(
                    title = "Lock Secret Transactions",
                    subtitle = "Require PIN or biometric to view",
                    checked = appSettings.secretLockEnabled,
                    onCheckedChange = { checked ->
                      if (checked && appSettings.pinHash.isEmpty()) {
                        onNavigateToPinSetup()
                      } else {
                        onSetSecretLockEnabled(checked)
                      }
                    }
                  )

                  if (appSettings.pinHash.isNotEmpty()) {
                    ToggleSwitchRow(
                      title = "Use Biometric Instead",
                      subtitle = "Fingerprint or face unlock",
                      checked = appSettings.useBiometric,
                      onCheckedChange = { onSetUseBiometric(it) }
                    )

                    Row(
                      modifier = Modifier.fillMaxWidth(),
                      horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                      Row(
                        modifier = Modifier
                          .weight(1f)
                          .clip(RoundedCornerShape(16.dp))
                          .background(colors.surface)
                          .clickable { onNavigateToPinSetup() }
                          .padding(horizontal = 14.dp, vertical = 14.dp)
                          .testTag("change_pin_row"),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                      ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                          Icon(
                            imageVector = Icons.Default.LockReset,
                            contentDescription = null,
                            tint = colors.ink,
                            modifier = Modifier.size(18.dp)
                          )
                          Spacer(modifier = Modifier.width(8.dp))
                          Text(
                            text = "Change PIN",
                            fontSize = 13.5.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = colors.textPrimary
                          )
                        }
                        Icon(
                          imageVector = Icons.AutoMirrored.Filled.ArrowForwardIos,
                          contentDescription = null,
                          tint = colors.textSecondary,
                          modifier = Modifier.size(12.dp)
                        )
                      }

                      Row(
                        modifier = Modifier
                          .weight(1f)
                          .clip(RoundedCornerShape(16.dp))
                          .background(colors.dangerTint)
                          .clickable { showRemovePinConfirmDialog = true }
                          .padding(horizontal = 14.dp, vertical = 14.dp)
                          .testTag("remove_pin_row"),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.Center
                      ) {
                        Icon(
                          imageVector = Icons.Default.DeleteOutline,
                          contentDescription = null,
                          tint = colors.dangerText,
                          modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                          text = "Remove PIN",
                          fontSize = 13.5.sp,
                          fontWeight = FontWeight.SemiBold,
                          color = colors.dangerText
                        )
                      }
                    }
                  }
                }

                // Data Backup
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                  Text(
                    text = "DATA BACKUP",
                    fontSize = 11.sp,
                    fontWeight = FontWeight.SemiBold,
                    letterSpacing = 0.5.sp,
                    color = colors.textSecondary
                  )

                  Row(
                    modifier = Modifier
                      .fillMaxWidth()
                      .clip(RoundedCornerShape(18.dp))
                      .background(colors.successTint)
                      .clickable { handleExportJson() }
                      .padding(horizontal = 16.dp, vertical = 14.dp)
                      .testTag("export_json_row"),
                    verticalAlignment = Alignment.CenterVertically
                  ) {
                    Box(
                      modifier = Modifier
                        .size(36.dp)
                        .clip(CircleShape)
                        .background(colors.cardBackground),
                      contentAlignment = Alignment.Center
                    ) {
                      Icon(
                        imageVector = Icons.Default.ArrowUpward,
                        contentDescription = null,
                        tint = colors.successText,
                        modifier = Modifier.size(18.dp)
                      )
                    }
                    Spacer(modifier = Modifier.width(12.dp))
                    Column(modifier = Modifier.weight(1f)) {
                      Text(
                        text = "Export JSON",
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Bold,
                        color = colors.textPrimary
                      )
                      Text(
                        text = "Backup transactions, goals, bills & habits",
                        fontSize = 12.sp,
                        color = colors.textSecondary
                      )
                    }
                  }

                  Row(
                    modifier = Modifier
                      .fillMaxWidth()
                      .clip(RoundedCornerShape(18.dp))
                      .background(colors.dangerTint)
                      .clickable { jsonPickerLauncher.launch(arrayOf("application/json", "text/plain", "*/*")) }
                      .padding(horizontal = 16.dp, vertical = 14.dp)
                      .testTag("import_json_row"),
                    verticalAlignment = Alignment.CenterVertically
                  ) {
                    Box(
                      modifier = Modifier
                        .size(36.dp)
                        .clip(CircleShape)
                        .background(colors.cardBackground),
                      contentAlignment = Alignment.Center
                    ) {
                      Icon(
                        imageVector = Icons.Default.ArrowDownward,
                        contentDescription = null,
                        tint = colors.dangerText,
                        modifier = Modifier.size(18.dp)
                      )
                    }
                    Spacer(modifier = Modifier.width(12.dp))
                    Column(modifier = Modifier.weight(1f)) {
                      Text(
                        text = "Import JSON",
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Bold,
                        color = colors.textPrimary
                      )
                      Text(
                        text = "Restore or replace database from backup",
                        fontSize = 12.sp,
                        color = colors.textSecondary
                      )
                    }
                  }
                }
              }

              Box(
                modifier = Modifier
                  .fillMaxWidth()
                  .padding(bottom = 16.dp),
                contentAlignment = Alignment.Center
              ) {
                Text(
                  text = "My Expense v2.0",
                  fontSize = 13.sp,
                  fontWeight = FontWeight.Medium,
                  color = colors.textSecondary
                )
              }
            }
          }
        }
      }
    }
  }

  // ConfirmDialog for JSON Import
  if (showImportConfirmDialog && pendingImportJsonContent != null) {
    ConfirmDialog(
      title = "Replace all data?",
      message = "This will overwrite your existing transactions, goals, categories, and bills. This can't be undone.",
      confirmText = "Replace",
      cancelText = "Cancel",
      onConfirm = {
        val content = pendingImportJsonContent ?: return@ConfirmDialog
        onImportJson(content) {
          Toast.makeText(context, "Data successfully restored!", Toast.LENGTH_SHORT).show()
        }
        pendingImportJsonContent = null
      },
      onDismiss = {
        showImportConfirmDialog = false
        pendingImportJsonContent = null
      }
    )
  }

  // ConfirmDialog for Remove PIN
  if (showRemovePinConfirmDialog) {
    ConfirmDialog(
      title = "Remove Security PIN?",
      message = "Secret transactions will no longer be locked behind a PIN or biometric check.",
      confirmText = "Remove",
      cancelText = "Cancel",
      onConfirm = {
        onClearPin()
      },
      onDismiss = {
        showRemovePinConfirmDialog = false
      }
    )
  }

  // Category Management BottomSheet
  if (showCategoryManagementSheet) {
    CategoryManagementSheet(
      categories = categories,
      onDismiss = { showCategoryManagementSheet = false },
      onAddCategory = onAddCategory,
      onUpdateCategory = onUpdateCategory,
      onDeleteCategory = onDeleteCategory,
      onResetDefaults = onResetCategories
    )
  }
}

@Composable
private fun SettingsQuickTile(
  icon: ImageVector,
  iconTint: Color,
  bgColor: Color,
  title: String,
  subtitle: String,
  onClick: () -> Unit,
  modifier: Modifier = Modifier
) {
  val colors = BachatTheme.colors
  Column(
    modifier = modifier
      .clip(RoundedCornerShape(18.dp))
      .background(bgColor)
      .border(0.8.dp, colors.divider, RoundedCornerShape(18.dp))
      .clickable(onClick = onClick)
      .padding(horizontal = 6.dp, vertical = 10.dp),
    horizontalAlignment = Alignment.CenterHorizontally
  ) {
    Box(
      modifier = Modifier
        .size(34.dp)
        .clip(CircleShape)
        .background(colors.cardBackground)
        .border(0.8.dp, colors.divider, CircleShape),
      contentAlignment = Alignment.Center
    ) {
      Icon(
        imageVector = icon,
        contentDescription = title,
        tint = iconTint,
        modifier = Modifier.size(18.dp)
      )
    }
    Spacer(modifier = Modifier.height(6.dp))
    Text(
      text = title,
      fontSize = 13.sp,
      fontWeight = FontWeight.Bold,
      color = colors.textPrimary,
      maxLines = 1,
      overflow = TextOverflow.Ellipsis
    )
    Text(
      text = subtitle,
      fontSize = 11.sp,
      color = colors.textSecondary,
      maxLines = 1,
      overflow = TextOverflow.Ellipsis
    )
  }
}
