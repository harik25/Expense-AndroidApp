package com.example.ui.goals

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.TrackChanges
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.model.Goal
import com.example.data.model.Transaction
import com.example.data.model.TransactionType
import com.example.data.model.formatRupee
import com.example.data.model.goalPeriodStartMillis
import com.example.ui.components.AppCard
import com.example.ui.components.EmptyState
import com.example.ui.components.GoalCard
import com.example.ui.components.RowActionPopup
import com.example.ui.theme.BachatDanger
import com.example.ui.theme.BachatSuccess
import com.example.ui.theme.BachatTheme

@Composable
fun AllGoalsScreen(
  goals: List<Goal>,
  transactions: List<Transaction>,
  onBackClick: () -> Unit,
  onOpenNewGoal: () -> Unit,
  onEditGoal: (Goal) -> Unit,
  onDeleteGoal: (Goal) -> Unit,
  modifier: Modifier = Modifier
) {
  var selectedGoalForAction by remember { mutableStateOf<Goal?>(null) }
  val colors = BachatTheme.colors

  val goalSpendPairs = remember(goals, transactions) {
    goals.map { goal ->
      val periodStart = goalPeriodStartMillis(goal.cadence)
      val spent = transactions.filter {
        !it.isSecret &&
          it.type == TransactionType.EXPENSE &&
          it.category.equals(goal.category, ignoreCase = true) &&
          it.timestamp >= periodStart
      }.sumOf { it.amount }
      goal to spent
    }
  }

  val totalTarget = goalSpendPairs.sumOf { it.first.targetAmount }
  val totalSpent = goalSpendPairs.sumOf { it.second }
  val onTrackCount = goalSpendPairs.count { it.second <= it.first.targetAmount }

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
            .testTag("goals_back_button")
        ) {
          Icon(
            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
            contentDescription = "Back",
            tint = colors.textPrimary
          )
        }

        Text(
          text = "All Goals",
          fontSize = 21.sp,
          fontWeight = FontWeight.Bold,
          color = colors.textPrimary,
          modifier = Modifier.align(Alignment.Center)
        )
      }
    },
    containerColor = colors.background,
    modifier = modifier.testTag("all_goals_screen")
  ) { padding ->
    Box(
      modifier = Modifier
        .fillMaxSize()
        .padding(padding),
      contentAlignment = Alignment.TopCenter
    ) {
      // Non-scrollable screen frame with fixed header summary, bounded list, and bottom action bar
      Column(
        modifier = Modifier
          .fillMaxSize()
          .widthIn(max = 680.dp)
          .padding(horizontal = 20.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
      ) {
        if (goals.isNotEmpty()) {
          AppCard(modifier = Modifier.fillMaxWidth()) {
            Row(
              modifier = Modifier.fillMaxWidth(),
              horizontalArrangement = Arrangement.SpaceBetween,
              verticalAlignment = Alignment.CenterVertically
            ) {
              Column {
                Text(text = "BUDGETED", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = colors.textSecondary)
                Text(text = formatRupee(totalTarget), fontSize = 16.sp, fontWeight = FontWeight.ExtraBold, color = colors.textPrimary)
              }
              Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text(text = "SPENT", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = colors.textSecondary)
                Text(
                  text = formatRupee(totalSpent),
                  fontSize = 16.sp,
                  fontWeight = FontWeight.Bold,
                  color = if (totalSpent > totalTarget) colors.dangerText else colors.textPrimary
                )
              }
              Column(horizontalAlignment = Alignment.End) {
                Text(text = "ON TRACK", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = colors.textSecondary)
                Text(
                  text = "$onTrackCount / ${goals.size}",
                  fontSize = 16.sp,
                  fontWeight = FontWeight.Bold,
                  color = if (onTrackCount == goals.size) colors.successText else colors.dangerText
                )
              }
            }
          }
        }

        if (goals.isEmpty()) {
          Box(
            modifier = Modifier
              .fillMaxWidth()
              .weight(1f),
            contentAlignment = Alignment.Center
          ) {
            EmptyState(
              icon = Icons.Default.TrackChanges,
              message = "No goals yet",
              helperText = "Tap New Goal below to set your first spending limit"
            )
          }
        } else {
          LazyColumn(
            modifier = Modifier
              .fillMaxWidth()
              .weight(1f),
            verticalArrangement = Arrangement.spacedBy(12.dp),
            contentPadding = PaddingValues(bottom = 8.dp)
          ) {
            items(goalSpendPairs, key = { it.first.id }) { (goal, spent) ->
              GoalCard(
                goal = goal,
                spentAmount = spent,
                onClick = { selectedGoalForAction = goal }
              )
            }
          }
        }

        Button(
          onClick = onOpenNewGoal,
          shape = RoundedCornerShape(999.dp),
          colors = ButtonDefaults.buttonColors(
            containerColor = colors.ink,
            contentColor = colors.onInk
          ),
          contentPadding = PaddingValues(horizontal = 16.dp, vertical = 10.dp),
          modifier = Modifier
            .fillMaxWidth()
            .padding(bottom = 16.dp)
            .height(50.dp)
            .testTag("new_goal_fab")
        ) {
          Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(
              imageVector = Icons.Default.Add,
              contentDescription = null,
              modifier = Modifier.size(20.dp)
            )
            Spacer(modifier = Modifier.width(6.dp))
            Text(
              text = "New Goal",
              fontSize = 15.5.sp,
              fontWeight = FontWeight.Bold,
              maxLines = 1
            )
          }
        }
      }
    }
  }

  selectedGoalForAction?.let { goal ->
    RowActionPopup(
      onDismiss = { selectedGoalForAction = null },
      onEdit = { onEditGoal(goal) },
      onDelete = { onDeleteGoal(goal) }
    )
  }
}
