package com.example.ui.dashboard

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.BarChart
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.ReceiptLong
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.TrackChanges
import androidx.compose.material.icons.filled.TrendingDown
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.model.Goal
import com.example.data.model.Habit
import com.example.data.model.RecurringBill
import com.example.data.model.Transaction
import com.example.data.model.formatRupee
import com.example.ui.DashboardUiState
import com.example.ui.components.AppCard
import com.example.ui.components.BadgePill
import com.example.ui.components.DashboardGoalCard
import com.example.ui.components.DashboardHabitCard
import com.example.ui.components.EmptyState
import com.example.ui.components.RowActionPopup
import com.example.ui.components.StatColumn
import com.example.ui.components.TransactionRow
import com.example.ui.theme.BachatAccentIndigo
import com.example.ui.theme.BachatDanger
import com.example.ui.theme.BachatSuccess
import com.example.ui.theme.BachatTheme
import com.example.ui.theme.BachatWarning
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale

@Composable
fun DashboardScreen(
  uiState: DashboardUiState,
  showGoals: Boolean = true,
  showBills: Boolean = true,
  showHabits: Boolean = true,
  goalAlertsEnabled: Boolean = true,
  onNavigateToGoals: () -> Unit,
  onNavigateToHabits: () -> Unit = {},
  onToggleHabitToday: (Habit) -> Unit = {},
  onNavigateToSettings: () -> Unit = {},
  onNavigateToHistory: () -> Unit = {},
  onNavigateToBills: () -> Unit = {},
  onPayBill: (RecurringBill) -> Unit = {},
  onOpenNewTransaction: () -> Unit,
  onEditTransaction: (Transaction) -> Unit = {},
  onDeleteTransaction: (Transaction) -> Unit = {},
  onEditGoal: (Goal) -> Unit = {},
  onDeleteGoal: (Goal) -> Unit = {},
  modifier: Modifier = Modifier
) {
  val colors = BachatTheme.colors
  var selectedTxForAction by remember { mutableStateOf<Transaction?>(null) }
  var selectedGoalForAction by remember { mutableStateOf<Goal?>(null) }
  val todayLabel = remember {
    SimpleDateFormat("EEE, dd MMM", Locale.getDefault()).format(Calendar.getInstance().time)
  }

  BoxWithConstraints(
    modifier = Modifier
      .fillMaxSize()
      .background(colors.background),
    contentAlignment = Alignment.TopCenter
  ) {
    val isCompactHeight = maxHeight < 580.dp
    // Non-scrollable single-viewport Column layout
    Column(
      modifier = modifier
        .fillMaxSize()
        .widthIn(max = 680.dp)
        .padding(horizontal = 20.dp)
        .testTag("dashboard_screen"),
      verticalArrangement = Arrangement.spacedBy(if (isCompactHeight) 4.dp else 9.dp)
    ) {
      Spacer(modifier = Modifier.height(if (isCompactHeight) 0.dp else 2.dp))

      // 1. Header: Dashboard Title + Today Date + Settings
      Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
      ) {
        if (isCompactHeight) {
          Row(
            verticalAlignment = Alignment.Bottom,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
          ) {
            Text(
              text = "Dashboard",
              fontSize = 20.sp,
              fontWeight = FontWeight.Bold,
              color = colors.textPrimary,
              modifier = Modifier.testTag("dashboard_title")
            )
            Text(
              text = todayLabel,
              fontSize = 11.5.sp,
              fontWeight = FontWeight.Medium,
              color = colors.textSecondary
            )
          }
        } else {
          Column {
            Text(
              text = "Dashboard",
              fontSize = 25.sp,
              fontWeight = FontWeight.Bold,
              color = colors.textPrimary,
              modifier = Modifier.testTag("dashboard_title")
            )
            Text(
              text = todayLabel,
              fontSize = 12.sp,
              fontWeight = FontWeight.Medium,
              color = colors.textSecondary
            )
          }
        }

        IconButton(
          onClick = onNavigateToSettings,
          modifier = Modifier
            .size(if (isCompactHeight) 36.dp else 44.dp)
            .clip(CircleShape)
            .background(colors.surface)
            .testTag("settings_button")
        ) {
          Icon(
            imageVector = Icons.Default.Settings,
            contentDescription = "Settings",
            tint = colors.ink,
            modifier = Modifier.size(if (isCompactHeight) 18.dp else 20.dp)
          )
        }
      }

      // 2. Hero Balance Card
      AppCard(
        contentPadding = if (isCompactHeight) 8.dp else 14.dp,
        modifier = Modifier
          .fillMaxWidth()
          .testTag("total_balance_card")
      ) {
        Column(
          modifier = Modifier.fillMaxWidth(),
          horizontalAlignment = Alignment.CenterHorizontally
        ) {
          if (isCompactHeight) {
            Row(
              modifier = Modifier.fillMaxWidth(),
              horizontalArrangement = Arrangement.SpaceBetween,
              verticalAlignment = Alignment.CenterVertically
            ) {
              Text(
                text = "Total Balance",
                fontSize = 12.sp,
                fontWeight = FontWeight.Medium,
                color = colors.textSecondary
              )
              Text(
                text = formatRupee(uiState.totalBalance),
                fontSize = 20.sp,
                fontWeight = FontWeight.ExtraBold,
                color = colors.textPrimary,
                modifier = Modifier.testTag("total_balance_text")
              )
            }
          } else {
            Text(
              text = "Total Balance",
              fontSize = 13.sp,
              fontWeight = FontWeight.Medium,
              color = colors.textSecondary
            )
            Spacer(modifier = Modifier.height(2.dp))
            Text(
              text = formatRupee(uiState.totalBalance),
              fontSize = 34.sp,
              fontWeight = FontWeight.ExtraBold,
              color = colors.textPrimary,
              modifier = Modifier.testTag("total_balance_text")
            )
          }

          Spacer(modifier = Modifier.height(if (isCompactHeight) 4.dp else 12.dp))

          // 3 Stat Columns (Today, Week, Month)
          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceAround
          ) {
            StatColumn(
              icon = Icons.Default.TrendingDown,
              iconBgColor = colors.dangerTint,
              iconTint = BachatDanger,
              caption = "TODAY",
              value = formatRupee(uiState.todayExpense),
              valueColor = if (uiState.todayExpense > 0) BachatDanger else colors.textPrimary,
              compact = isCompactHeight
            )

            StatColumn(
              icon = Icons.Default.CalendarMonth,
              iconBgColor = colors.successTint,
              iconTint = BachatSuccess,
              caption = "WEEK",
              value = formatRupee(uiState.weekExpense),
              valueColor = if (uiState.weekExpense > 0) BachatDanger else colors.textPrimary,
              compact = isCompactHeight
            )

            StatColumn(
              icon = Icons.Default.BarChart,
              iconBgColor = colors.surface,
              iconTint = colors.textSecondary,
              caption = "MONTH",
              value = formatRupee(uiState.monthExpense),
              valueColor = if (uiState.monthExpense > 0) BachatDanger else colors.textPrimary,
              compact = isCompactHeight
            )
          }
        }
      }

      // 3. Compact Overspend Alert Strip (keeps single-screen viewport tight)
      if (goalAlertsEnabled && uiState.overspendAlerts.isNotEmpty()) {
        val alert = uiState.overspendAlerts.firstOrNull { it.isExceeded } ?: uiState.overspendAlerts.first()
        val isExceeded = alert.isExceeded
        val bg = if (isExceeded) colors.dangerTint else colors.warningTint
        val accent = if (isExceeded) BachatDanger else BachatWarning

        Surface(
          shape = RoundedCornerShape(14.dp),
          color = bg,
          border = BorderStroke(1.dp, accent.copy(alpha = 0.35f)),
          modifier = Modifier
            .fillMaxWidth()
            .clickable { onNavigateToGoals() }
            .testTag("overspend_alert_banner")
        ) {
          Row(
            modifier = Modifier
              .fillMaxWidth()
              .padding(horizontal = 12.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
          ) {
            Row(
              verticalAlignment = Alignment.CenterVertically,
              modifier = Modifier.weight(1f)
            ) {
              Icon(
                imageVector = if (isExceeded) Icons.Default.ErrorOutline else Icons.Default.Warning,
                contentDescription = null,
                tint = accent,
                modifier = Modifier.size(16.dp)
              )
              Spacer(modifier = Modifier.width(8.dp))
              Text(
                text = if (isExceeded) {
                  "${alert.category} over budget by ${formatRupee(alert.overspendAmount)}"
                } else {
                  "${alert.category} at ${alert.percentageUsed.toInt()}% of budget"
                },
                fontSize = 12.sp,
                fontWeight = FontWeight.SemiBold,
                color = colors.textPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
              )
            }
            if (uiState.overspendAlerts.size > 1) {
              BadgePill(
                text = "+${uiState.overspendAlerts.size - 1}",
                backgroundColor = colors.cardBackground,
                textColor = if (isExceeded) colors.dangerText else colors.warningText
              )
            }
          }
        }
      }

      // 4. Compact Due Bill Strip (if enabled and due <= 2 days or overdue)
      if (showBills && uiState.upcomingBills.isNotEmpty()) {
        val urgentBill = uiState.upcomingBills.first()
        val now = remember { Calendar.getInstance() }
        val daysLeft = urgentBill.daysUntilDue(now)
        val statusLabel = when {
          daysLeft < 0 -> "Overdue"
          daysLeft == 0 -> "Due today"
          else -> "In ${daysLeft}d"
        }

        Surface(
          shape = RoundedCornerShape(16.dp),
          color = colors.cardBackground,
          border = BorderStroke(1.dp, colors.divider),
          modifier = Modifier
            .fillMaxWidth()
            .clickable { onNavigateToBills() }
            .testTag("dashboard_recurring_bills_section")
        ) {
          Row(
            modifier = Modifier
              .fillMaxWidth()
              .padding(horizontal = 12.dp, vertical = 9.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
          ) {
            Row(
              verticalAlignment = Alignment.CenterVertically,
              modifier = Modifier.weight(1f).padding(end = 8.dp)
            ) {
              Box(
                modifier = Modifier
                  .size(32.dp)
                  .clip(CircleShape)
                  .background(if (daysLeft < 0) colors.dangerTint else colors.indigoTint),
                contentAlignment = Alignment.Center
              ) {
                Icon(
                  imageVector = Icons.Default.CalendarMonth,
                  contentDescription = null,
                  tint = if (daysLeft < 0) BachatDanger else BachatAccentIndigo,
                  modifier = Modifier.size(16.dp)
                )
              }
              Spacer(modifier = Modifier.width(10.dp))
              Column {
                Text(
                  text = "${urgentBill.title} • ${formatRupee(urgentBill.amount)}",
                  fontSize = 13.sp,
                  fontWeight = FontWeight.Bold,
                  color = colors.textPrimary,
                  maxLines = 1,
                  overflow = TextOverflow.Ellipsis
                )
                Text(
                  text = if (uiState.upcomingBills.size > 1) {
                    "$statusLabel · +${uiState.upcomingBills.size - 1} more bill"
                  } else {
                    "$statusLabel · ${urgentBill.dueScheduleLabel()}"
                  },
                  fontSize = 11.sp,
                  color = if (daysLeft < 0) BachatDanger else colors.textSecondary,
                  maxLines = 1,
                  overflow = TextOverflow.Ellipsis
                )
              }
            }

            Button(
              onClick = { onPayBill(urgentBill) },
              shape = RoundedCornerShape(999.dp),
              colors = ButtonDefaults.buttonColors(
                containerColor = if (daysLeft < 0) BachatDanger else colors.ink,
                contentColor = if (daysLeft < 0) Color.White else colors.onInk
              ),
              contentPadding = PaddingValues(horizontal = 14.dp, vertical = 6.dp)
            ) {
              Text("Pay", fontSize = 12.sp, fontWeight = FontWeight.Bold, maxLines = 1)
            }
          }
        }
      }

      // 5. Top Goal Card (if enabled)
      if (showGoals) {
        if (uiState.topGoal != null) {
          DashboardGoalCard(
            goal = uiState.topGoal,
            spentAmount = uiState.topGoalSpent,
            onNavigateToGoals = onNavigateToGoals,
            onClick = { selectedGoalForAction = uiState.topGoal },
            contentPadding = if (isCompactHeight) 7.dp else 12.dp,
            compact = isCompactHeight
          )
        } else {
          AppCard(
            contentPadding = if (isCompactHeight) 8.dp else 16.dp,
            modifier = Modifier
              .fillMaxWidth()
              .clickable { onNavigateToGoals() }
              .testTag("dashboard_empty_goal_card")
          ) {
            Row(
              modifier = Modifier.fillMaxWidth(),
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.SpaceBetween
            ) {
              Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                  modifier = Modifier
                    .size(36.dp)
                    .clip(CircleShape)
                    .background(colors.surface),
                  contentAlignment = Alignment.Center
                ) {
                  Icon(
                    imageVector = Icons.Default.TrackChanges,
                    contentDescription = null,
                    tint = colors.ink,
                    modifier = Modifier.size(18.dp)
                  )
                }
                Spacer(modifier = Modifier.width(10.dp))
                Column {
                  Text(
                    text = "No goal set",
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Bold,
                    color = colors.textPrimary
                  )
                  Text(
                    text = "Set a spending limit",
                    fontSize = 11.5.sp,
                    color = colors.textSecondary
                  )
                }
              }
              Icon(
                imageVector = Icons.Default.Add,
                contentDescription = "Add Goal",
                tint = colors.ink,
                modifier = Modifier.size(20.dp)
              )
            }
          }
        }
      }

      // 5b. Daily Habits Card (if enabled)
      if (showHabits) {
        if (uiState.habits.isNotEmpty()) {
          DashboardHabitCard(
            habits = uiState.habits,
            onNavigateToHabits = onNavigateToHabits,
            onToggleHabitToday = onToggleHabitToday,
            contentPadding = if (isCompactHeight) 7.dp else 12.dp,
            compact = isCompactHeight
          )
        } else {
          AppCard(
            contentPadding = if (isCompactHeight) 8.dp else 16.dp,
            modifier = Modifier
              .fillMaxWidth()
              .clickable { onNavigateToHabits() }
              .testTag("dashboard_empty_habit_card")
          ) {
            Row(
              modifier = Modifier.fillMaxWidth(),
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.SpaceBetween
            ) {
              Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                  modifier = Modifier
                    .size(36.dp)
                    .clip(CircleShape)
                    .background(colors.successTint),
                  contentAlignment = Alignment.Center
                ) {
                  Icon(
                    imageVector = Icons.Default.CheckCircle,
                    contentDescription = null,
                    tint = BachatSuccess,
                    modifier = Modifier.size(18.dp)
                  )
                }
                Spacer(modifier = Modifier.width(10.dp))
                Column {
                  Text(
                    text = "No daily habits yet",
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Bold,
                    color = colors.textPrimary
                  )
                  Text(
                    text = "Track habits with on-time reminders",
                    fontSize = 11.5.sp,
                    color = colors.textSecondary
                  )
                }
              }
              Icon(
                imageVector = Icons.Default.Add,
                contentDescription = "Add Habit",
                tint = colors.ink,
                modifier = Modifier.size(20.dp)
              )
            }
          }
        }
      }

      // 6. Today's Transactions Section filling remaining viewport height (non-scrollable outer screen)
      Column(
        modifier = Modifier
          .fillMaxWidth()
          .weight(1f)
      ) {
        Row(
          modifier = Modifier.fillMaxWidth(),
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.SpaceBetween
        ) {
          Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
          ) {
            Text(
              text = "Today",
              fontSize = 18.sp,
              fontWeight = FontWeight.Bold,
              color = colors.textPrimary
            )
            if (uiState.todayTransactions.isNotEmpty()) {
              BadgePill(
                text = "${uiState.todayTransactions.size}",
                backgroundColor = colors.surface,
                textColor = colors.textSecondary
              )
            }
          }

          Text(
            text = "History →",
            fontSize = 13.sp,
            fontWeight = FontWeight.SemiBold,
            color = colors.indigoText,
            modifier = Modifier
              .clickable { onNavigateToHistory() }
              .padding(horizontal = 4.dp, vertical = 2.dp)
          )
        }

        Spacer(modifier = Modifier.height(if (isCompactHeight) 2.dp else 6.dp))

        if (uiState.todayTransactions.isEmpty()) {
          Box(
            modifier = Modifier
              .fillMaxWidth()
              .weight(1f)
              .clip(RoundedCornerShape(20.dp))
              .clickable { onOpenNewTransaction() },
            contentAlignment = Alignment.Center
          ) {
            EmptyState(
              icon = Icons.Default.ReceiptLong,
              message = "No spending today — great job!",
              helperText = "Tap + below to log an expense or income",
              compact = isCompactHeight
            )
          }
        } else {
          LazyColumn(
            modifier = Modifier
              .fillMaxWidth()
              .weight(1f),
            contentPadding = PaddingValues(bottom = 8.dp)
          ) {
            items(uiState.todayTransactions, key = { it.id }) { transaction ->
              TransactionRow(
                transaction = transaction,
                onClick = { selectedTxForAction = transaction }
              )
              HorizontalDivider(color = colors.divider, thickness = 0.6.dp)
            }
          }
        }
      }

      // Fixed bottom dock clearance
      Spacer(modifier = Modifier.height(if (isCompactHeight) 4.dp else 78.dp))
    }

    // RowActionPopup for Transactions
    selectedTxForAction?.let { tx ->
      RowActionPopup(
        onDismiss = { selectedTxForAction = null },
        onEdit = { onEditTransaction(tx) },
        onDelete = { onDeleteTransaction(tx) }
      )
    }

    // RowActionPopup for Goals
    selectedGoalForAction?.let { goal ->
      RowActionPopup(
        onDismiss = { selectedGoalForAction = null },
        onEdit = { onEditGoal(goal) },
        onDelete = { onDeleteGoal(goal) }
      )
    }
  }
}
