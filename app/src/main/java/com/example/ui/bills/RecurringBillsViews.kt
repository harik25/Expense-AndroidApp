package com.example.ui.bills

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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Autorenew
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.EventRepeat
import androidx.compose.material.icons.filled.ReceiptLong
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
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
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.model.CategoryItem
import com.example.data.model.DEFAULT_CATEGORIES
import com.example.data.model.RecurringBill
import com.example.data.model.TransactionType
import com.example.data.model.formatRupee
import com.example.ui.components.AppCard
import com.example.ui.components.BachatFilterChip
import com.example.ui.components.EmptyState
import com.example.ui.components.RecurringBillRowItem
import com.example.ui.components.RowActionPopup
import com.example.ui.theme.BachatAccentIndigo
import com.example.ui.theme.BachatDanger
import com.example.ui.theme.BachatSuccess
import com.example.ui.theme.BachatTheme
import java.util.Calendar
import java.util.Locale

private enum class BillFilter(val label: String) {
  ALL("All"),
  DUE("Due"),
  PAID("Paid"),
  PAUSED("Paused")
}

@Composable
fun RecurringBillsScreen(
  bills: List<RecurringBill>,
  categories: List<CategoryItem>,
  onBackClick: () -> Unit,
  onOpenNewBill: () -> Unit,
  onPayBill: (RecurringBill) -> Unit,
  onEditBill: (RecurringBill) -> Unit,
  onDeleteBill: (RecurringBill) -> Unit,
  onTogglePauseBill: (RecurringBill) -> Unit = {},
  modifier: Modifier = Modifier
) {
  val now = remember { Calendar.getInstance() }
  val currentMonthKey = String.format(
    Locale.US,
    "%d-%02d",
    now.get(Calendar.YEAR),
    now.get(Calendar.MONTH) + 1
  )

  var selectedBillForAction by remember { mutableStateOf<RecurringBill?>(null) }
  var selectedFilter by remember { mutableStateOf(BillFilter.ALL) }
  val colors = BachatTheme.colors

  val activeBills = bills.filter { !it.isPaused }
  val totalMonthlyCommitment = activeBills.sumOf { it.amount }
  val totalPaidThisPeriod = activeBills.filter { it.isPaidForCurrentPeriod(now) }.sumOf { it.amount }
  val totalPendingThisPeriod = (totalMonthlyCommitment - totalPaidThisPeriod).coerceAtLeast(0.0)

  val filteredBills = remember(bills, selectedFilter) {
    when (selectedFilter) {
      BillFilter.ALL -> bills
      BillFilter.DUE -> bills.filter { !it.isPaused && !it.isPaidForCurrentPeriod(now) }
      BillFilter.PAID -> bills.filter { !it.isPaused && it.isPaidForCurrentPeriod(now) }
      BillFilter.PAUSED -> bills.filter { it.isPaused }
    }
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
          modifier = Modifier.align(Alignment.CenterStart).testTag("bills_back_button")
        ) {
          Icon(
            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
            contentDescription = "Back",
            tint = colors.textPrimary
          )
        }

        Text(
          text = "Recurring Bills",
          fontSize = 20.sp,
          fontWeight = FontWeight.Bold,
          color = colors.textPrimary,
          modifier = Modifier.align(Alignment.Center)
        )

        IconButton(
          onClick = onOpenNewBill,
          modifier = Modifier
            .size(38.dp)
            .clip(CircleShape)
            .background(colors.ink)
            .align(Alignment.CenterEnd)
            .testTag("add_bill_top_button")
        ) {
          Icon(
            imageVector = Icons.Default.Add,
            contentDescription = "Add Bill",
            tint = colors.onInk,
            modifier = Modifier.size(20.dp)
          )
        }
      }
    },
    containerColor = colors.background,
    modifier = modifier.testTag("recurring_bills_screen")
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
        AppCard(modifier = Modifier.fillMaxWidth().testTag("bills_summary_card")) {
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
                    .background(colors.indigoTint),
                  contentAlignment = Alignment.Center
                ) {
                  Icon(
                    imageVector = Icons.Default.EventRepeat,
                    contentDescription = null,
                    tint = colors.indigoText,
                    modifier = Modifier.size(16.dp)
                  )
                }
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                  text = "Subscriptions & Bills",
                  fontSize = 14.sp,
                  fontWeight = FontWeight.Bold,
                  color = colors.textPrimary
                )
              }
              Text(
                text = "${activeBills.count { it.isPaidForCurrentPeriod(now) }}/${activeBills.size} Paid",
                fontSize = 12.sp,
                fontWeight = FontWeight.SemiBold,
                color = colors.textSecondary
              )
            }

            Spacer(modifier = Modifier.height(10.dp))

            Row(
              modifier = Modifier.fillMaxWidth(),
              horizontalArrangement = Arrangement.SpaceBetween
            ) {
              Column(modifier = Modifier.weight(1f)) {
                Text(text = "COMMITTED", fontSize = 10.5.sp, fontWeight = FontWeight.Bold, color = colors.textSecondary)
                Spacer(modifier = Modifier.height(2.dp))
                Text(text = formatRupee(totalMonthlyCommitment), fontSize = 16.sp, fontWeight = FontWeight.ExtraBold, color = colors.textPrimary)
              }

              Column(modifier = Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                Text(text = "PAID", fontSize = 10.5.sp, fontWeight = FontWeight.Bold, color = colors.textSecondary)
                Spacer(modifier = Modifier.height(2.dp))
                Text(text = formatRupee(totalPaidThisPeriod), fontSize = 16.sp, fontWeight = FontWeight.Bold, color = colors.successText)
              }

              Column(modifier = Modifier.weight(1f), horizontalAlignment = Alignment.End) {
                Text(text = "PENDING", fontSize = 10.5.sp, fontWeight = FontWeight.Bold, color = colors.textSecondary)
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                  text = formatRupee(totalPendingThisPeriod),
                  fontSize = 16.sp,
                  fontWeight = FontWeight.Bold,
                  color = if (totalPendingThisPeriod > 0) colors.dangerText else colors.textSecondary
                )
              }
            }
          }
        }

        Spacer(modifier = Modifier.height(10.dp))

        // Instant Filter Pills
        Row(
          modifier = Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState()),
          horizontalArrangement = Arrangement.spacedBy(8.dp),
          verticalAlignment = Alignment.CenterVertically
        ) {
          BillFilter.values().forEach { filter ->
            val count = when (filter) {
              BillFilter.ALL -> bills.size
              BillFilter.DUE -> bills.count { !it.isPaused && !it.isPaidForCurrentPeriod(now) }
              BillFilter.PAID -> bills.count { !it.isPaused && it.isPaidForCurrentPeriod(now) }
              BillFilter.PAUSED -> bills.count { it.isPaused }
            }
            BachatFilterChip(
              label = "${filter.label} ($count)",
              selected = selectedFilter == filter,
              onClick = { selectedFilter = filter }
            )
          }
        }

        Spacer(modifier = Modifier.height(10.dp))

        // Bounded List Space (non-overlapping with summary & bottom action button)
        Box(
          modifier = Modifier
            .fillMaxWidth()
            .weight(1f)
        ) {
          if (filteredBills.isEmpty()) {
            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
              EmptyState(
                icon = Icons.Default.ReceiptLong,
                message = if (bills.isEmpty()) "No recurring bills tracked yet" else "No ${selectedFilter.label.lowercase()} bills",
                helperText = if (bills.isEmpty()) "Add rent, WiFi, or subscriptions below" else "Try switching the filter pill above"
              )
            }
          } else {
            LazyColumn(
              modifier = Modifier.fillMaxSize(),
              verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
              items(filteredBills, key = { it.id }) { bill ->
                RecurringBillRowItem(
                  bill = bill,
                  currentMonthKey = currentMonthKey,
                  onPayClick = { onPayBill(bill) },
                  onEditClick = { selectedBillForAction = bill }
                )
              }
            }
          }
        }

        Spacer(modifier = Modifier.height(10.dp))

        // Fixed Non-Overlapping Primary Action Button
        Button(
          onClick = onOpenNewBill,
          shape = RoundedCornerShape(999.dp),
          colors = ButtonDefaults.buttonColors(
            containerColor = colors.ink,
            contentColor = colors.onInk
          ),
          contentPadding = PaddingValues(horizontal = 16.dp, vertical = 10.dp),
          modifier = Modifier
            .fillMaxWidth()
            .height(50.dp)
            .testTag("fab_add_bill")
        ) {
          Icon(imageVector = Icons.Default.Add, contentDescription = null, modifier = Modifier.size(18.dp))
          Spacer(modifier = Modifier.width(8.dp))
          Text(text = "Add Recurring Bill", fontSize = 15.sp, fontWeight = FontWeight.Bold, maxLines = 1)
        }

        Spacer(modifier = Modifier.height(12.dp))
      }
    }
  }

  selectedBillForAction?.let { bill ->
    RowActionPopup(
      onDismiss = { selectedBillForAction = null },
      onEdit = { onEditBill(bill) },
      onDelete = { onDeleteBill(bill) },
      secondaryActionLabel = if (bill.isPaused) "Resume Bill" else "Pause Bill",
      onSecondaryAction = { onTogglePauseBill(bill) }
    )
  }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun NewRecurringBillSheet(
  editingBill: RecurringBill? = null,
  categories: List<CategoryItem>,
  onDismiss: () -> Unit,
  onSave: (
    title: String,
    amount: Double,
    category: String,
    dueDayOfMonth: Int,
    cadence: String,
    accountTag: String,
    note: String,
    isAutoPay: Boolean
  ) -> Unit
) {
  val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
  val colors = BachatTheme.colors

  val effectiveCategories = if (categories.isNotEmpty()) categories else DEFAULT_CATEGORIES
  val availableCategories = effectiveCategories.filter { it.type == TransactionType.EXPENSE }.map { it.name }.ifEmpty { effectiveCategories.map { it.name } }

  var title by remember { mutableStateOf(editingBill?.title ?: "") }
  var amountText by remember { mutableStateOf(editingBill?.let { "%.0f".format(it.amount) } ?: "") }
  var selectedCategory by remember {
    mutableStateOf(editingBill?.category ?: availableCategories.firstOrNull() ?: "Housing")
  }
  var dueDay by remember { mutableStateOf(editingBill?.dueDayOfMonth?.toString() ?: "5") }
  var cadence by remember { mutableStateOf(editingBill?.cadence ?: "Monthly") }
  var accountTag by remember { mutableStateOf(editingBill?.accountTag ?: "UPI") }
  var note by remember { mutableStateOf(editingBill?.note ?: "") }
  var isAutoPay by remember { mutableStateOf(editingBill?.isAutoPay ?: false) }

  ModalBottomSheet(
    onDismissRequest = onDismiss,
    sheetState = sheetState,
    containerColor = colors.cardBackground,
    shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp)
  ) {
    Column(
      modifier = Modifier
        .fillMaxWidth()
        .imePadding()
        .padding(horizontal = 20.dp, vertical = 6.dp)
        .testTag("new_recurring_bill_sheet")
    ) {
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
      ) {
        Text(
          text = if (editingBill != null) "Edit Recurring Bill" else "Add Recurring Bill",
          fontSize = 18.sp,
          fontWeight = FontWeight.Bold,
          color = colors.textPrimary
        )
        IconButton(onClick = onDismiss, modifier = Modifier.size(32.dp)) {
          Icon(Icons.Default.Close, contentDescription = "Close", tint = colors.textSecondary, modifier = Modifier.size(20.dp))
        }
      }

      Spacer(modifier = Modifier.height(8.dp))

      // Bill Title
      OutlinedTextField(
        value = title,
        onValueChange = { title = it },
        label = { Text("Bill Name (e.g. Netflix, Rent, WiFi)", fontSize = 12.5.sp) },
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
        modifier = Modifier.fillMaxWidth().testTag("bill_title_input")
      )

      Spacer(modifier = Modifier.height(8.dp))

      // Recurrence Frequency / Cadence
      val cadenceOptions = listOf("Once", "Weekly", "Monthly", "Yearly")
      Row(
        modifier = Modifier
          .fillMaxWidth()
          .horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(8.dp)
      ) {
        cadenceOptions.forEach { opt ->
          BachatFilterChip(
            label = opt,
            selected = cadence.equals(opt, ignoreCase = true),
            onClick = {
              cadence = opt
              if (opt.equals("Weekly", ignoreCase = true)) {
                val cur = dueDay.toIntOrNull() ?: 1
                if (cur > 7 || cur < 1) dueDay = "1"
              }
            }
          )
        }
      }

      Spacer(modifier = Modifier.height(8.dp))

      // Amount & Due Day Row
      Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        OutlinedTextField(
          value = amountText,
          onValueChange = { input ->
            if (input.isEmpty() || input.matches(Regex("^\\d*\\.?\\d{0,2}$"))) amountText = input
          },
          label = { Text("Amount (₹)", fontSize = 12.5.sp) },
          keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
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
          modifier = Modifier.weight(1.15f).testTag("bill_amount_input")
        )

        val dueDayLabel = if (cadence == "Weekly") "Day (1-7)" else "Due Day (1-31)"
        OutlinedTextField(
          value = dueDay,
          onValueChange = {
            val num = it.toIntOrNull()
            val maxDay = if (cadence == "Weekly") 7 else 31
            if (it.isEmpty() || (num != null && num in 1..maxDay)) {
              dueDay = it
            }
          },
          label = { Text(dueDayLabel, fontSize = 12.5.sp) },
          keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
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
          modifier = Modifier.weight(0.85f).testTag("bill_dueday_input")
        )
      }

      Spacer(modifier = Modifier.height(8.dp))

      // Category Horizontal Chips
      Row(
        modifier = Modifier
          .fillMaxWidth()
          .horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(6.dp)
      ) {
        availableCategories.forEach { cat ->
          BachatFilterChip(
            label = cat,
            selected = selectedCategory.equals(cat, ignoreCase = true),
            onClick = { selectedCategory = cat }
          )
        }
      }

      Spacer(modifier = Modifier.height(8.dp))

      // Payment Method + Auto-Pay Toggle in One Compact Row
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically
      ) {
        Row(
          modifier = Modifier
            .weight(1f)
            .horizontalScroll(rememberScrollState()),
          horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
          listOf("UPI", "Bank", "Cash").forEach { tag ->
            BachatFilterChip(
              label = tag,
              selected = accountTag == tag,
              onClick = { accountTag = tag }
            )
          }
        }

        Row(
          modifier = Modifier
            .clip(RoundedCornerShape(999.dp))
            .background(if (isAutoPay) colors.ink else colors.surface)
            .border(0.8.dp, if (isAutoPay) colors.ink else colors.divider, RoundedCornerShape(999.dp))
            .clickable { isAutoPay = !isAutoPay }
            .padding(horizontal = 12.dp, vertical = 8.dp),
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
          Icon(
            imageVector = Icons.Default.Autorenew,
            contentDescription = null,
            tint = if (isAutoPay) colors.onInk else colors.textPrimary,
            modifier = Modifier.size(14.dp)
          )
          Text(
            text = if (isAutoPay) "Auto-Pay On" else "Auto-Pay",
            fontSize = 12.sp,
            fontWeight = FontWeight.Bold,
            color = if (isAutoPay) colors.onInk else colors.textPrimary,
            maxLines = 1
          )
        }
      }

      Spacer(modifier = Modifier.height(8.dp))

      // Optional Note
      OutlinedTextField(
        value = note,
        onValueChange = { note = it },
        label = { Text("Note (Optional)", fontSize = 12.5.sp) },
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
        modifier = Modifier.fillMaxWidth().testTag("bill_note_input")
      )

      Spacer(modifier = Modifier.height(14.dp))

      // Save Button
      Button(
        onClick = {
          val amt = amountText.toDoubleOrNull() ?: 0.0
          val maxDay = if (cadence == "Weekly") 7 else 31
          val day = (dueDay.toIntOrNull() ?: 1).coerceIn(1, maxDay)
          if (title.isNotBlank() && amt > 0) {
            onSave(title.trim(), amt, selectedCategory, day, cadence, accountTag, note.trim(), isAutoPay)
          }
        },
        enabled = title.isNotBlank() && (amountText.toDoubleOrNull() ?: 0.0) > 0,
        shape = RoundedCornerShape(999.dp),
        colors = ButtonDefaults.buttonColors(
          containerColor = colors.ink,
          contentColor = colors.onInk,
          disabledContainerColor = colors.surface,
          disabledContentColor = colors.textSecondary
        ),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 10.dp),
        modifier = Modifier
          .fillMaxWidth()
          .height(48.dp)
          .testTag("save_bill_button")
      ) {
        Text(
          text = if (editingBill != null) "Update Recurring Bill" else "Add Recurring Bill",
          fontSize = 15.sp,
          fontWeight = FontWeight.Bold,
          maxLines = 1
        )
      }

      Spacer(modifier = Modifier.height(14.dp))
    }
  }
}
