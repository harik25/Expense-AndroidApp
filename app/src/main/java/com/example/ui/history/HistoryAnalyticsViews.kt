package com.example.ui.history

import android.app.DatePickerDialog
import android.content.Intent
import android.widget.Toast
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
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.AllInclusive
import androidx.compose.material.icons.filled.ArrowDownward
import androidx.compose.material.icons.filled.ArrowUpward
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DateRange
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.PictureAsPdf
import androidx.compose.material.icons.filled.ReceiptLong
import androidx.compose.material.icons.filled.TrendingDown
import androidx.compose.material.icons.filled.TrendingUp
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.FileProvider
import com.example.data.model.AccountTag
import com.example.data.model.CategoryItem
import com.example.data.model.DEFAULT_CATEGORIES
import com.example.data.model.SortDirection
import com.example.data.model.SortField
import com.example.data.model.TimePeriod
import com.example.data.model.Transaction
import com.example.data.model.TransactionType
import com.example.data.model.VisibilityFilter
import com.example.data.model.formatRupee
import com.example.ui.AnalyticsUiState
import com.example.ui.FilterState
import com.example.ui.components.AppCard
import com.example.ui.components.BachatFilterChip
import com.example.ui.components.BadgePill
import com.example.ui.components.CategoryBudgetProgressCard
import com.example.ui.components.DonutChart
import com.example.ui.components.EmptyState
import com.example.ui.components.MonthOverMonthInsightsCard
import com.example.ui.components.RowActionPopup
import com.example.ui.components.SegmentedToggle
import com.example.ui.components.SpendingComparisonCard
import com.example.ui.components.TransactionRow
import com.example.ui.components.WeeklySpendBarChart
import com.example.ui.components.getCategoryIcon
import com.example.ui.theme.BachatAccentIndigo
import com.example.ui.theme.BachatDanger
import com.example.ui.theme.BachatSuccess
import com.example.ui.theme.BachatTheme
import com.example.ui.theme.BachatWarning
import kotlinx.coroutines.launch
import java.io.File
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HistoryAnalyticsScreen(
  selectedTab: Int,
  onTabSelect: (Int) -> Unit,
  analyticsState: AnalyticsUiState,
  filteredTransactions: List<Transaction>,
  filterState: FilterState,
  categories: List<CategoryItem> = emptyList(),
  isSecretLocked: Boolean,
  onUpdateFilter: (FilterState.() -> FilterState) -> Unit,
  onResetFilter: () -> Unit,
  onExportPdf: () -> File,
  onBackClick: () -> Unit,
  onEditTransaction: (Transaction) -> Unit,
  onDeleteTransaction: (Transaction) -> Unit,
  onRequestSecretUnlock: (() -> Unit) -> Unit,
  onNavigateToGoals: () -> Unit = {},
  modifier: Modifier = Modifier
) {
  val colors = BachatTheme.colors
  var showFilterSheet by remember { mutableStateOf(false) }
  var selectedTxForAction by remember { mutableStateOf<Transaction?>(null) }
  val context = LocalContext.current

  fun handleSharePdf() {
    try {
      val pdfFile = onExportPdf()
      val uri = FileProvider.getUriForFile(
        context,
        "${context.packageName}.fileprovider",
        pdfFile
      )
      val shareIntent = Intent(Intent.ACTION_SEND).apply {
        type = "application/pdf"
        putExtra(Intent.EXTRA_STREAM, uri)
        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
      }
      context.startActivity(Intent.createChooser(shareIntent, "Share Expense Statement"))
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
          modifier = Modifier.align(Alignment.CenterStart).testTag("history_back_button")
        ) {
          Icon(
            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
            contentDescription = "Back",
            tint = colors.textPrimary
          )
        }

        Text(
          text = "History & Analytics",
          fontSize = 20.sp,
          fontWeight = FontWeight.Bold,
          color = colors.textPrimary,
          modifier = Modifier.align(Alignment.Center)
        )

        Box(
          modifier = Modifier
            .size(40.dp)
            .clip(CircleShape)
            .background(colors.ink)
            .align(Alignment.CenterEnd)
            .clickable { showFilterSheet = true }
            .testTag("filter_button"),
          contentAlignment = Alignment.Center
        ) {
          Icon(
            imageVector = Icons.Default.Tune,
            contentDescription = "Filter",
            tint = colors.onInk,
            modifier = Modifier.size(20.dp)
          )
        }
      }
    },
    containerColor = colors.background,
    modifier = modifier.testTag("history_analytics_screen")
  ) { padding ->
    Box(
      modifier = Modifier
        .fillMaxSize()
        .padding(padding),
      contentAlignment = Alignment.TopCenter
    ) {
      // Non-scrollable single-screen frame
      Column(
        modifier = Modifier
          .fillMaxSize()
          .widthIn(max = 680.dp)
          .padding(horizontal = 20.dp)
      ) {
        // Tab selector: Analytics / Activity
        SegmentedToggle(
          options = listOf("Analytics", "Activity"),
          selectedIndex = selectedTab,
          onSelect = { onTabSelect(it) }
        )

        Spacer(modifier = Modifier.height(8.dp))

        // Quick 1-Tap Period Selector Strip
        Row(
          modifier = Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState()),
          horizontalArrangement = Arrangement.spacedBy(8.dp),
          verticalAlignment = Alignment.CenterVertically
        ) {
          listOf(TimePeriod.TODAY, TimePeriod.WEEK, TimePeriod.MONTH, TimePeriod.ALL).forEach { period ->
            val selected = filterState.timePeriod == period
            Box(
              modifier = Modifier
                .clip(RoundedCornerShape(999.dp))
                .background(if (selected) colors.ink else colors.surface)
                .clickable { onUpdateFilter { copy(timePeriod = period) } }
                .padding(horizontal = 12.dp, vertical = 6.dp)
            ) {
              Text(
                text = period.displayName,
                fontSize = 12.sp,
                fontWeight = FontWeight.Bold,
                color = if (selected) colors.onInk else colors.textSecondary
              )
            }
          }
          if (filterState.timePeriod == TimePeriod.CUSTOM) {
            Box(
              modifier = Modifier
                .clip(RoundedCornerShape(999.dp))
                .background(colors.ink)
                .clickable { showFilterSheet = true }
                .padding(horizontal = 12.dp, vertical = 6.dp)
            ) {
              Text(
                text = "Custom",
                fontSize = 12.sp,
                fontWeight = FontWeight.Bold,
                color = colors.onInk
              )
            }
          }
        }

        Spacer(modifier = Modifier.height(10.dp))

        Box(
          modifier = Modifier
            .fillMaxWidth()
            .weight(1f)
        ) {
          if (selectedTab == 0) {
            AnalyticsContent(
              analyticsState = analyticsState,
              filteredTransactions = filteredTransactions,
              onNavigateToGoals = onNavigateToGoals
            )
          } else {
            ActivityContent(
              transactions = filteredTransactions,
              filterState = filterState,
              onResetFilter = onResetFilter,
              onExportPdf = { handleSharePdf() },
              onTransactionClick = { tx -> selectedTxForAction = tx }
            )
          }
        }

        // Fixed clearance for floating bottom dock
        Spacer(modifier = Modifier.height(84.dp))
      }
    }
  }

  // RowActionPopup for Transactions
  selectedTxForAction?.let { tx ->
    RowActionPopup(
      onDismiss = { selectedTxForAction = null },
      onEdit = { onEditTransaction(tx) },
      onDelete = { onDeleteTransaction(tx) }
    )
  }

  // Filter Bottom Sheet
  if (showFilterSheet) {
    FilterSortSheet(
      filterState = filterState,
      categories = categories,
      isSecretLocked = isSecretLocked,
      onDismiss = { showFilterSheet = false },
      onApplyFilter = { updated ->
        onUpdateFilter { updated }
        showFilterSheet = false
      },
      onRequestSecretUnlock = onRequestSecretUnlock
    )
  }
}

@Composable
fun AnalyticsContent(
  analyticsState: AnalyticsUiState,
  filteredTransactions: List<Transaction>,
  onNavigateToGoals: () -> Unit = {}
) {
  val colors = BachatTheme.colors
  val scope = rememberCoroutineScope()
  val insightPagerState = rememberPagerState(pageCount = { 4 })

  // Non-scrollable vertical frame with swipable / tappable insight deck
  Column(
    modifier = Modifier
      .fillMaxSize()
      .testTag("analytics_content"),
    verticalArrangement = Arrangement.spacedBy(10.dp)
  ) {
    // 1. Fixed Cash Flow Summary Card
    AppCard(
      modifier = Modifier
        .fillMaxWidth()
        .testTag("period_summary_card")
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
                .size(22.dp)
                .clip(CircleShape)
                .background(colors.indigoTint),
              contentAlignment = Alignment.Center
            ) {
              Icon(
                imageVector = Icons.Default.TrendingUp,
                contentDescription = null,
                tint = colors.indigoText,
                modifier = Modifier.size(13.dp)
              )
            }
            Spacer(modifier = Modifier.width(6.dp))
            Text(
              text = "SUMMARY • ${analyticsState.periodLabel.uppercase()}",
              fontSize = 11.sp,
              fontWeight = FontWeight.Bold,
              letterSpacing = 0.5.sp,
              color = colors.textSecondary
            )
          }

          if (analyticsState.comparisonPercentage > 0) {
            val isLower = analyticsState.isLower
            BadgePill(
              text = (if (isLower) "↓ " else "↑ ") + "${analyticsState.comparisonPercentage.toInt()}% vs last",
              backgroundColor = if (isLower) colors.successTint else colors.dangerTint,
              textColor = if (isLower) colors.successText else colors.dangerText
            )
          }
        }

        Spacer(modifier = Modifier.height(10.dp))

        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.SpaceBetween,
          verticalAlignment = Alignment.CenterVertically
        ) {
          Column {
            Row(verticalAlignment = Alignment.CenterVertically) {
              Icon(
                imageVector = Icons.Default.ArrowDownward,
                contentDescription = "Income",
                tint = colors.successText,
                modifier = Modifier.size(13.dp)
              )
              Spacer(modifier = Modifier.width(4.dp))
              Text(text = "Income", fontSize = 11.5.sp, color = colors.textSecondary)
            }
            Spacer(modifier = Modifier.height(2.dp))
            Text(
              text = formatRupee(analyticsState.periodIncome),
              fontSize = 15.5.sp,
              fontWeight = FontWeight.Bold,
              color = colors.textPrimary
            )
          }

          Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Row(verticalAlignment = Alignment.CenterVertically) {
              Icon(
                imageVector = Icons.Default.ArrowUpward,
                contentDescription = "Expense",
                tint = colors.dangerText,
                modifier = Modifier.size(13.dp)
              )
              Spacer(modifier = Modifier.width(4.dp))
              Text(text = "Expense", fontSize = 11.5.sp, color = colors.textSecondary)
            }
            Spacer(modifier = Modifier.height(2.dp))
            Text(
              text = formatRupee(analyticsState.periodExpense),
              fontSize = 15.5.sp,
              fontWeight = FontWeight.Bold,
              color = colors.textPrimary
            )
          }

          Column(horizontalAlignment = Alignment.End) {
            Row(verticalAlignment = Alignment.CenterVertically) {
              Icon(
                imageVector = Icons.Default.DateRange,
                contentDescription = "Average",
                tint = colors.textSecondary,
                modifier = Modifier.size(13.dp)
              )
              Spacer(modifier = Modifier.width(4.dp))
              Text(text = "Daily Avg", fontSize = 11.5.sp, color = colors.textSecondary)
            }
            Spacer(modifier = Modifier.height(2.dp))
            Text(
              text = formatRupee(analyticsState.dailyAverage),
              fontSize = 15.5.sp,
              fontWeight = FontWeight.Bold,
              color = colors.textPrimary
            )
          }
        }
      }
    }

    // 2. Compact Alert Strip if overspending or warning
    if (analyticsState.overspendAlerts.isNotEmpty()) {
      val alert = analyticsState.overspendAlerts.firstOrNull { it.isExceeded } ?: analyticsState.overspendAlerts.first()
      val isExceeded = alert.isExceeded
      val accent = if (isExceeded) colors.dangerText else colors.warningText
      Surface(
        shape = RoundedCornerShape(14.dp),
        color = if (isExceeded) colors.dangerTint else colors.warningTint,
        border = BorderStroke(1.dp, accent.copy(alpha = 0.35f)),
        modifier = Modifier
          .fillMaxWidth()
          .clickable { onNavigateToGoals() }
          .testTag("overspend_alert_banner")
      ) {
        Row(
          modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp, vertical = 7.dp),
          verticalAlignment = Alignment.CenterVertically
        ) {
          Icon(
            imageVector = if (isExceeded) Icons.Default.ErrorOutline else Icons.Default.Warning,
            contentDescription = null,
            tint = accent,
            modifier = Modifier.size(15.dp)
          )
          Spacer(modifier = Modifier.width(8.dp))
          Text(
            text = if (isExceeded) {
              "${alert.category} exceeded by ${formatRupee(alert.overspendAmount)}"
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
      }
    }

    // 3. Insight Deck Sub-Tabs (Breakdown | Trends | Budgets | Compare)
    val subTabs = listOf("Breakdown", "Trends", "Budgets", "Compare")
    Row(
      modifier = Modifier
        .fillMaxWidth()
        .clip(RoundedCornerShape(14.dp))
        .background(colors.surface)
        .border(0.8.dp, colors.divider, RoundedCornerShape(14.dp))
        .padding(4.dp),
      horizontalArrangement = Arrangement.spacedBy(4.dp)
    ) {
      subTabs.forEachIndexed { index, label ->
        val isSelected = insightPagerState.currentPage == index
        Box(
          modifier = Modifier
            .weight(1f)
            .clip(RoundedCornerShape(10.dp))
            .background(if (isSelected) colors.selectedSegmentBg else Color.Transparent)
            .clickable { scope.launch { insightPagerState.animateScrollToPage(index) } }
            .padding(vertical = 7.dp, horizontal = 4.dp),
          contentAlignment = Alignment.Center
        ) {
          Text(
            text = label,
            fontSize = 12.sp,
            fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
            color = if (isSelected) colors.ink else colors.textSecondary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
          )
        }
      }
    }

    // 4. Swipeable Insight Deck filling remaining viewport height
    HorizontalPager(
      state = insightPagerState,
      modifier = Modifier
        .fillMaxWidth()
        .weight(1f)
    ) { page ->
      when (page) {
        0 -> {
          // Slide 0: Spending Breakdown Donut Card
          AppCard(
            modifier = Modifier
              .fillMaxSize()
              .testTag("breakdown_card")
          ) {
            Column(
              modifier = Modifier.fillMaxSize(),
              verticalArrangement = Arrangement.SpaceBetween
            ) {
              Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
              ) {
                Text(
                  text = "Spending Breakdown",
                  fontSize = 15.sp,
                  fontWeight = FontWeight.Bold,
                  color = colors.textPrimary
                )

                if (analyticsState.topCategory.isNotBlank() && analyticsState.donutSegments.isNotEmpty()) {
                  BadgePill(
                    text = "Top: ${analyticsState.topCategory}",
                    backgroundColor = colors.surface,
                    textColor = colors.textPrimary,
                    icon = getCategoryIcon(analyticsState.topCategory),
                    iconTint = colors.textPrimary
                  )
                }
              }

              Box(
                modifier = Modifier
                  .fillMaxWidth()
                  .weight(1f),
                contentAlignment = Alignment.Center
              ) {
                DonutChart(
                  totalAmount = analyticsState.periodExpense,
                  segments = analyticsState.donutSegments,
                  modifier = Modifier.fillMaxWidth()
                )
              }
            }
          }
        }

        1 -> {
          // Slide 1: Spending Trend Bar Chart + Period Comparison
          Column(
            modifier = Modifier.fillMaxSize(),
            verticalArrangement = Arrangement.spacedBy(10.dp)
          ) {
            AppCard(
              modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
                .testTag("spending_trend_card")
            ) {
              Column(modifier = Modifier.fillMaxSize()) {
                Text(
                  text = "Spending Trend",
                  fontSize = 15.sp,
                  fontWeight = FontWeight.Bold,
                  color = colors.textPrimary
                )
                Spacer(modifier = Modifier.height(10.dp))
                val expenses = filteredTransactions.filter { it.type == TransactionType.EXPENSE }
                if (expenses.isEmpty() || analyticsState.weeklyBars.isEmpty()) {
                  Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    EmptyState(
                      icon = Icons.Default.TrendingDown,
                      message = "No expenses in this period",
                      helperText = "Expenses appear here as you log them"
                    )
                  }
                } else {
                  WeeklySpendBarChart(
                    items = analyticsState.weeklyBars,
                    activeColor = BachatDanger,
                    baseColor = colors.dangerTint
                  )
                }
              }
            }

            if (analyticsState.lastMonthExpense > 0 || analyticsState.comparisonPercentage > 0) {
              SpendingComparisonCard(
                thisMonthExpense = analyticsState.thisMonthExpense,
                lastMonthExpense = analyticsState.lastMonthExpense,
                comparisonPercentage = analyticsState.comparisonPercentage,
                isLower = analyticsState.isLower,
                periodLabel = analyticsState.periodLabel,
                topCategory = analyticsState.topCategory,
                dailyAverage = analyticsState.dailyAverage
              )
            }
          }
        }

        2 -> {
          // Slide 2: Category Budgets
          if (analyticsState.categoryBudgets.isEmpty()) {
            AppCard(modifier = Modifier.fillMaxSize()) {
              Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                EmptyState(
                  icon = Icons.Default.TrendingUp,
                  message = "No category budgets yet",
                  helperText = "Create a spending goal to track category limits"
                )
              }
            }
          } else {
            Box(modifier = Modifier.fillMaxSize()) {
              CategoryBudgetProgressCard(
                budgets = analyticsState.categoryBudgets,
                onManageBudgets = onNavigateToGoals,
                modifier = Modifier.fillMaxWidth()
              )
            }
          }
        }

        else -> {
          // Slide 3: Month-over-Month Insights
          val momInsight = analyticsState.monthOverMonthInsight
          val hasMom = momInsight != null && (momInsight.thisMonthTotal > 0 || momInsight.lastMonthTotal > 0)
          if (!hasMom || momInsight == null) {
            AppCard(modifier = Modifier.fillMaxSize()) {
              Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                EmptyState(
                  icon = Icons.Default.TrendingUp,
                  message = "No month comparison yet",
                  helperText = "Log expenses across months to unlock insights"
                )
              }
            }
          } else {
            Box(modifier = Modifier.fillMaxSize()) {
              MonthOverMonthInsightsCard(
                insight = momInsight,
                modifier = Modifier.fillMaxWidth()
              )
            }
          }
        }
      }
    }
  }
}

@Composable
fun ActivityContent(
  transactions: List<Transaction>,
  filterState: FilterState,
  onResetFilter: () -> Unit,
  onExportPdf: () -> Unit,
  onTransactionClick: (Transaction) -> Unit
) {
  val colors = BachatTheme.colors
  val hasActiveFilter = filterState.timePeriod != TimePeriod.MONTH ||
    filterState.accountTag != AccountTag.ALL ||
    filterState.transactionType != "ALL" ||
    !filterState.category.equals("All", ignoreCase = true) ||
    filterState.visibility != VisibilityFilter.STANDARD ||
    filterState.sortField != SortField.DATE ||
    filterState.sortDirection != SortDirection.DESC

  Column(
    modifier = Modifier
      .fillMaxSize()
      .testTag("activity_content"),
    verticalArrangement = Arrangement.spacedBy(8.dp)
  ) {
    // Fixed Top Header Row
    Row(
      modifier = Modifier.fillMaxWidth(),
      horizontalArrangement = Arrangement.SpaceBetween,
      verticalAlignment = Alignment.CenterVertically
    ) {
      Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
      ) {
        Text(
          text = "${transactions.size} Transactions",
          fontSize = 15.5.sp,
          fontWeight = FontWeight.Bold,
          color = colors.textPrimary
        )
        if (filterState.visibility == VisibilityFilter.SECRET) {
          BadgePill(
            text = "Secret",
            backgroundColor = colors.indigoTint,
            textColor = colors.indigoText,
            icon = Icons.Default.Lock,
            iconTint = colors.indigoText
          )
        }
      }

      Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
      ) {
        if (hasActiveFilter) {
          Box(
            modifier = Modifier
              .clip(RoundedCornerShape(999.dp))
              .background(colors.surface)
              .clickable { onResetFilter() }
              .padding(horizontal = 10.dp, vertical = 7.dp)
              .testTag("reset_filters_chip")
          ) {
            Text(
              text = "Reset",
              fontSize = 12.sp,
              fontWeight = FontWeight.Bold,
              color = colors.textPrimary
            )
          }
        }

        Button(
          onClick = onExportPdf,
          shape = RoundedCornerShape(999.dp),
          colors = ButtonDefaults.buttonColors(
            containerColor = colors.successTint,
            contentColor = colors.successText
          ),
          border = BorderStroke(1.dp, colors.successText.copy(alpha = 0.28f)),
          contentPadding = PaddingValues(horizontal = 12.dp, vertical = 7.dp),
          modifier = Modifier.testTag("export_pdf_button")
        ) {
          Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(
              imageVector = Icons.Default.PictureAsPdf,
              contentDescription = null,
              tint = colors.successText,
              modifier = Modifier.size(15.dp)
            )
            Spacer(modifier = Modifier.width(5.dp))
            Text(
              text = "Export PDF",
              fontSize = 12.sp,
              fontWeight = FontWeight.Bold,
              maxLines = 1
            )
          }
        }
      }
    }

    if (transactions.isEmpty()) {
      Box(
        modifier = Modifier
          .fillMaxWidth()
          .weight(1f),
        contentAlignment = Alignment.Center
      ) {
        EmptyState(
          icon = Icons.Default.ReceiptLong,
          message = "No transactions found",
          helperText = "Try changing or resetting your active filters"
        )
      }
    } else {
      LazyColumn(
        modifier = Modifier
          .fillMaxWidth()
          .weight(1f),
        contentPadding = PaddingValues(bottom = 8.dp),
        verticalArrangement = Arrangement.spacedBy(2.dp)
      ) {
        items(transactions, key = { it.id }) { tx ->
          TransactionRow(
            transaction = tx,
            onClick = { onTransactionClick(tx) }
          )
          HorizontalDivider(color = colors.divider, thickness = 0.6.dp)
        }
      }
    }
  }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FilterSortSheet(
  filterState: FilterState,
  categories: List<CategoryItem> = emptyList(),
  isSecretLocked: Boolean,
  onDismiss: () -> Unit,
  onApplyFilter: (FilterState) -> Unit,
  onRequestSecretUnlock: (() -> Unit) -> Unit
) {
  val colors = BachatTheme.colors
  val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
  val context = LocalContext.current

  var localState by remember { mutableStateOf(filterState) }

  val dateFmt = SimpleDateFormat("dd MMM yyyy", Locale.getDefault())

  ModalBottomSheet(
    onDismissRequest = onDismiss,
    sheetState = sheetState,
    shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
    containerColor = colors.cardBackground,
    dragHandle = {
      Box(
        modifier = Modifier
          .padding(top = 10.dp, bottom = 4.dp)
          .size(width = 36.dp, height = 4.dp)
          .clip(RoundedCornerShape(999.dp))
          .background(colors.textSecondary.copy(alpha = 0.3f))
      )
    }
  ) {
    // Non-scrollable compact filter modal
    Column(
      modifier = Modifier
        .fillMaxWidth()
        .imePadding()
        .padding(horizontal = 20.dp, vertical = 6.dp)
        .testTag("filter_sort_sheet"),
      verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
      ) {
        Text(
          text = "Filter & Sort",
          fontSize = 19.sp,
          fontWeight = FontWeight.Bold,
          color = colors.textPrimary
        )

        IconButton(onClick = onDismiss, modifier = Modifier.size(32.dp)) {
          Icon(
            imageVector = Icons.Default.Close,
            contentDescription = "Close",
            tint = colors.textSecondary,
            modifier = Modifier.size(20.dp)
          )
        }
      }

      // 1. TIME PERIOD (horizontal compact tiles)
      Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(
          text = "TIME PERIOD",
          fontSize = 11.sp,
          fontWeight = FontWeight.SemiBold,
          letterSpacing = 0.5.sp,
          color = colors.textSecondary
        )
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
          TimePeriod.values().forEach { period ->
            TimePeriodTile(
              period = period,
              selected = localState.timePeriod == period,
              onClick = { localState = localState.copy(timePeriod = period) },
              modifier = Modifier.weight(1f)
            )
          }
        }

        if (localState.timePeriod == TimePeriod.CUSTOM) {
          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
          ) {
            Box(
              modifier = Modifier
                .weight(1f)
                .clip(RoundedCornerShape(12.dp))
                .background(colors.surface)
                .clickable {
                  val cal = Calendar.getInstance().apply { timeInMillis = localState.customStartDate.coerceAtLeast(1L) }
                  DatePickerDialog(context, { _, y, m, d ->
                    val chosen = Calendar.getInstance().apply { set(y, m, d, 0, 0, 0) }.timeInMillis
                    localState = localState.copy(customStartDate = chosen)
                  }, cal.get(Calendar.YEAR), cal.get(Calendar.MONTH), cal.get(Calendar.DAY_OF_MONTH)).show()
                }
                .padding(8.dp)
            ) {
              Column {
                Text("From", fontSize = 10.sp, color = colors.textSecondary)
                Text(
                  text = if (localState.customStartDate > 0) dateFmt.format(Date(localState.customStartDate)) else "Select",
                  fontSize = 12.sp,
                  fontWeight = FontWeight.Bold,
                  color = colors.textPrimary
                )
              }
            }

            Box(
              modifier = Modifier
                .weight(1f)
                .clip(RoundedCornerShape(12.dp))
                .background(colors.surface)
                .clickable {
                  val cal = Calendar.getInstance().apply { timeInMillis = localState.customEndDate }
                  DatePickerDialog(context, { _, y, m, d ->
                    val chosen = Calendar.getInstance().apply { set(y, m, d, 23, 59, 59) }.timeInMillis
                    localState = localState.copy(customEndDate = chosen)
                  }, cal.get(Calendar.YEAR), cal.get(Calendar.MONTH), cal.get(Calendar.DAY_OF_MONTH)).show()
                }
                .padding(8.dp)
            ) {
              Column {
                Text("To", fontSize = 10.sp, color = colors.textSecondary)
                Text(
                  text = dateFmt.format(Date(localState.customEndDate)),
                  fontSize = 12.sp,
                  fontWeight = FontWeight.Bold,
                  color = colors.textPrimary
                )
              }
            }
          }
        }
      }

      // 2. SORT BY + DIRECTION
      Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(
          text = "SORT BY",
          fontSize = 11.sp,
          fontWeight = FontWeight.SemiBold,
          letterSpacing = 0.5.sp,
          color = colors.textSecondary
        )
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.spacedBy(8.dp),
          verticalAlignment = Alignment.CenterVertically
        ) {
          BachatFilterChip(
            label = "Date",
            selected = localState.sortField == SortField.DATE,
            onClick = { localState = localState.copy(sortField = SortField.DATE) }
          )
          BachatFilterChip(
            label = "Amount",
            selected = localState.sortField == SortField.AMOUNT,
            onClick = { localState = localState.copy(sortField = SortField.AMOUNT) }
          )
          Spacer(modifier = Modifier.weight(1f))
          Box(
            modifier = Modifier
              .clip(RoundedCornerShape(999.dp))
              .background(colors.surface)
              .border(0.8.dp, colors.divider, RoundedCornerShape(999.dp))
              .clickable {
                localState = localState.copy(
                  sortDirection = if (localState.sortDirection == SortDirection.DESC) SortDirection.ASC else SortDirection.DESC
                )
              }
              .padding(horizontal = 10.dp, vertical = 7.dp)
          ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
              Icon(
                imageVector = if (localState.sortDirection == SortDirection.DESC) Icons.Default.ArrowDownward else Icons.Default.ArrowUpward,
                contentDescription = null,
                tint = colors.textPrimary,
                modifier = Modifier.size(14.dp)
              )
              Spacer(modifier = Modifier.width(4.dp))
              Text(
                text = if (localState.sortDirection == SortDirection.DESC) "High -> Low" else "Low -> High",
                fontSize = 11.5.sp,
                fontWeight = FontWeight.Bold,
                color = colors.textPrimary
              )
            }
          }
        }
      }

      // 3. VISIBILITY + TYPE side by side
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(10.dp)
      ) {
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
          Text(
            text = "VISIBILITY",
            fontSize = 11.sp,
            fontWeight = FontWeight.SemiBold,
            letterSpacing = 0.5.sp,
            color = colors.textSecondary
          )
          Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            BachatFilterChip(
              label = "Standard",
              selected = localState.visibility == VisibilityFilter.STANDARD,
              onClick = { localState = localState.copy(visibility = VisibilityFilter.STANDARD) }
            )
            BachatFilterChip(
              label = "Secret",
              selected = localState.visibility == VisibilityFilter.SECRET,
              icon = if (isSecretLocked) Icons.Default.Lock else null,
              onClick = {
                if (isSecretLocked) {
                  val pendingFilter = localState.copy(visibility = VisibilityFilter.SECRET)
                  onDismiss()
                  onRequestSecretUnlock {
                    onApplyFilter(pendingFilter)
                  }
                } else {
                  localState = localState.copy(visibility = VisibilityFilter.SECRET)
                }
              }
            )
          }
        }
      }

      // 4. TYPE + ACCOUNT (horizontal row)
      Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(
          text = "TYPE & ACCOUNT",
          fontSize = 11.sp,
          fontWeight = FontWeight.SemiBold,
          letterSpacing = 0.5.sp,
          color = colors.textSecondary
        )
        Row(
          modifier = Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState()),
          horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
          listOf("ALL", "EXPENSE", "INCOME").forEach { type ->
            BachatFilterChip(
              label = type.lowercase().replaceFirstChar { it.uppercase() },
              selected = localState.transactionType == type,
              onClick = { localState = localState.copy(transactionType = type) }
            )
          }
          Spacer(modifier = Modifier.width(6.dp))
          AccountTag.values().forEach { tag ->
            BachatFilterChip(
              label = tag.displayName,
              selected = localState.accountTag == tag,
              onClick = { localState = localState.copy(accountTag = tag) }
            )
          }
        }
      }

      // 5. CATEGORY
      Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(
          text = "CATEGORY",
          fontSize = 11.sp,
          fontWeight = FontWeight.SemiBold,
          letterSpacing = 0.5.sp,
          color = colors.textSecondary
        )
        val allAvailableCategoryNames = buildList {
          add("All")
          val names = (if (categories.isNotEmpty()) categories else DEFAULT_CATEGORIES).map { it.name }.distinct()
          addAll(names)
        }
        Row(
          modifier = Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState()),
          horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
          allAvailableCategoryNames.forEach { catName ->
            BachatFilterChip(
              label = catName,
              selected = localState.category.equals(catName, ignoreCase = true),
              onClick = { localState = localState.copy(category = catName) }
            )
          }
        }
      }

      Spacer(modifier = Modifier.height(4.dp))

      // Action buttons: Reset & Apply
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(10.dp)
      ) {
        Button(
          onClick = { localState = FilterState() },
          shape = RoundedCornerShape(999.dp),
          colors = ButtonDefaults.buttonColors(
            containerColor = colors.surface,
            contentColor = colors.textPrimary
          ),
          contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
          modifier = Modifier.weight(0.35f).height(46.dp)
        ) {
          Text("Reset", fontSize = 14.sp, fontWeight = FontWeight.Bold, maxLines = 1)
        }

        Button(
          onClick = { onApplyFilter(localState) },
          shape = RoundedCornerShape(999.dp),
          colors = ButtonDefaults.buttonColors(
            containerColor = colors.ink,
            contentColor = colors.onInk
          ),
          contentPadding = PaddingValues(horizontal = 16.dp, vertical = 10.dp),
          modifier = Modifier.weight(0.65f).height(46.dp).testTag("apply_filter_button")
        ) {
          Text("Apply Filters", fontSize = 15.sp, fontWeight = FontWeight.Bold, maxLines = 1)
        }
      }

      Spacer(modifier = Modifier.height(14.dp))
    }
  }
}

@Composable
fun TimePeriodTile(
  period: TimePeriod,
  selected: Boolean,
  onClick: () -> Unit,
  modifier: Modifier = Modifier
) {
  val colors = BachatTheme.colors
  val bgColor = if (selected) colors.ink else colors.surface
  val contentColor = if (selected) colors.onInk else colors.textPrimary

  Box(
    modifier = modifier
      .clip(RoundedCornerShape(14.dp))
      .background(bgColor)
      .border(0.8.dp, if (selected) colors.ink else colors.divider, RoundedCornerShape(14.dp))
      .clickable(onClick = onClick)
      .padding(vertical = 8.dp, horizontal = 4.dp),
    contentAlignment = Alignment.Center
  ) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
      Icon(
        imageVector = when (period) {
          TimePeriod.TODAY -> Icons.Default.CalendarMonth
          TimePeriod.WEEK -> Icons.Default.DateRange
          TimePeriod.MONTH -> Icons.Default.CalendarMonth
          TimePeriod.ALL -> Icons.Default.AllInclusive
          TimePeriod.CUSTOM -> Icons.Default.Tune
        },
        contentDescription = period.displayName,
        tint = contentColor,
        modifier = Modifier.size(16.dp)
      )
      Spacer(modifier = Modifier.height(4.dp))
      Text(
        text = period.displayName,
        fontSize = 10.5.sp,
        fontWeight = FontWeight.Bold,
        color = contentColor,
        maxLines = 1
      )
    }
  }
}
