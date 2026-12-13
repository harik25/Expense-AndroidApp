package com.example.ui.transaction

import android.app.DatePickerDialog
import android.app.TimePickerDialog
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AddPhotoAlternate
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.LockOpen
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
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
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import coil.compose.AsyncImage
import com.example.data.local.ReceiptStorage
import com.example.data.model.CategoryItem
import com.example.data.model.DEFAULT_CATEGORIES
import com.example.data.model.Transaction
import com.example.data.model.TransactionType
import com.example.ui.components.CategoryIconButton
import com.example.ui.components.SegmentedToggle
import com.example.ui.components.getCategoryIcon
import com.example.ui.theme.BachatDanger
import com.example.ui.theme.BachatSuccess
import com.example.ui.theme.BachatTheme
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun NewTransactionSheet(
  editingTransaction: Transaction? = null,
  categories: List<CategoryItem> = emptyList(),
  onDismiss: () -> Unit,
  onSaveTransaction: (
    title: String,
    amount: Double,
    type: TransactionType,
    category: String,
    accountTag: String,
    timestamp: Long,
    isSecret: Boolean,
    note: String,
    receiptUri: String?
  ) -> Unit
) {
  val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
  val context = LocalContext.current
  val keyboardController = LocalSoftwareKeyboardController.current
  val coroutineScope = rememberCoroutineScope()
  val colors = BachatTheme.colors

  fun handleDismiss() {
    keyboardController?.hide()
    onDismiss()
  }

  val isEditing = editingTransaction != null
  var transactionType by remember {
    mutableStateOf(editingTransaction?.type ?: TransactionType.EXPENSE)
  }
  var selectedCategory by remember {
    mutableStateOf(editingTransaction?.category ?: "Food")
  }
  var amountInput by remember {
    mutableStateOf(if (editingTransaction != null) editingTransaction.amount.toString().removeSuffix(".0") else "")
  }
  var selectedAccountTag by remember {
    mutableStateOf(editingTransaction?.accountTag ?: "UPI")
  }
  var note by remember {
    mutableStateOf(editingTransaction?.note ?: "")
  }
  var isSecret by remember {
    mutableStateOf(editingTransaction?.isSecret ?: false)
  }
  var receiptUriString by remember {
    mutableStateOf(editingTransaction?.receiptUri)
  }
  var showReceiptPreview by remember { mutableStateOf(false) }

  var selectedCalendar by remember {
    mutableStateOf(Calendar.getInstance().apply {
      if (editingTransaction != null) {
        timeInMillis = editingTransaction.timestamp
      }
    })
  }

  val photoPickerLauncher = rememberLauncherForActivityResult(
    contract = ActivityResultContracts.PickVisualMedia()
  ) { uri: Uri? ->
    uri?.let { sourceUri ->
      coroutineScope.launch(Dispatchers.IO) {
        val persisted = ReceiptStorage.persistReceiptImage(context, sourceUri) ?: sourceUri.toString()
        withContext(Dispatchers.Main) {
          receiptUriString = persisted
        }
      }
    }
  }

  val isExpense = transactionType == TransactionType.EXPENSE
  val activeAccentColor = if (isExpense) BachatDanger else BachatSuccess
  val activeTextColor = if (isExpense) colors.dangerText else colors.successText
  val shortDateFormat = remember { SimpleDateFormat("dd MMM, hh:mm a", Locale.getDefault()) }

  ModalBottomSheet(
    onDismissRequest = { handleDismiss() },
    sheetState = sheetState,
    shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
    containerColor = colors.cardBackground,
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
        .imePadding()
        .padding(horizontal = 20.dp, vertical = 4.dp)
        .testTag("new_transaction_sheet")
    ) {
      // Header
      Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
      ) {
        Text(
          text = if (isEditing) "Edit Transaction" else "New Transaction",
          fontSize = 18.sp,
          fontWeight = FontWeight.Bold,
          color = colors.textPrimary
        )
        IconButton(
          onClick = { handleDismiss() },
          modifier = Modifier.size(32.dp)
        ) {
          Icon(
            imageVector = Icons.Default.Close,
            contentDescription = "Close",
            tint = colors.textSecondary,
            modifier = Modifier.size(20.dp)
          )
        }
      }

      Spacer(modifier = Modifier.height(8.dp))

      val effectiveCategories = if (categories.isNotEmpty()) categories else DEFAULT_CATEGORIES
      val expenseCategoryList = effectiveCategories.filter { it.type == TransactionType.EXPENSE }
      val incomeCategoryList = effectiveCategories.filter { it.type == TransactionType.INCOME }

      // 1. Expense / Income Segmented Toggle
      SegmentedToggle(
        options = listOf("Expense", "Income"),
        selectedIndex = if (isExpense) 0 else 1,
        onSelect = { index ->
          if (index == 0) {
            transactionType = TransactionType.EXPENSE
            if (expenseCategoryList.none { it.name.equals(selectedCategory, ignoreCase = true) }) {
              selectedCategory = expenseCategoryList.firstOrNull()?.name ?: "Food"
            }
          } else {
            transactionType = TransactionType.INCOME
            if (incomeCategoryList.none { it.name.equals(selectedCategory, ignoreCase = true) }) {
              selectedCategory = incomeCategoryList.firstOrNull()?.name ?: "Salary"
            }
          }
        },
        selectedTextColor = activeTextColor
      )

      Spacer(modifier = Modifier.height(8.dp))

      // 2. Hero Amount Box
      Box(
        modifier = Modifier
          .fillMaxWidth()
          .clip(RoundedCornerShape(16.dp))
          .background(colors.surface)
          .border(0.8.dp, colors.divider, RoundedCornerShape(16.dp))
          .padding(horizontal = 16.dp, vertical = 4.dp),
        contentAlignment = Alignment.Center
      ) {
        Row(
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.Center,
          modifier = Modifier.fillMaxWidth()
        ) {
          Text(
            text = "₹",
            fontSize = 28.sp,
            fontWeight = FontWeight.Bold,
            color = activeTextColor
          )
          Spacer(modifier = Modifier.width(6.dp))
          OutlinedTextField(
            value = amountInput,
            onValueChange = { input ->
              if (input.isEmpty() || input.matches(Regex("^\\d*\\.?\\d{0,2}$"))) {
                amountInput = input
              }
            },
            placeholder = {
              Text(
                text = "0",
                fontSize = 28.sp,
                fontWeight = FontWeight.ExtraBold,
                color = colors.textSecondary.copy(alpha = 0.55f)
              )
            },
            textStyle = TextStyle(
              fontSize = 28.sp,
              fontWeight = FontWeight.ExtraBold,
              color = activeTextColor,
              textAlign = TextAlign.Start
            ),
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
            singleLine = true,
            colors = OutlinedTextFieldDefaults.colors(
              focusedContainerColor = Color.Transparent,
              unfocusedContainerColor = Color.Transparent,
              focusedBorderColor = Color.Transparent,
              unfocusedBorderColor = Color.Transparent,
              focusedTextColor = activeTextColor,
              unfocusedTextColor = activeTextColor,
              focusedPlaceholderColor = colors.textSecondary.copy(alpha = 0.55f),
              unfocusedPlaceholderColor = colors.textSecondary.copy(alpha = 0.55f),
              cursorColor = activeTextColor
            ),
            modifier = Modifier
              .weight(1f, fill = false)
              .testTag("amount_input_field")
          )
        }
      }

      Spacer(modifier = Modifier.height(8.dp))

      // 3. Category Horizontal Strip
      Row(
        modifier = Modifier
          .fillMaxWidth()
          .horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(8.dp)
      ) {
        val currentCategoryList = if (isExpense) expenseCategoryList else incomeCategoryList
        val currentBaseColor = activeAccentColor
        val currentTintColor = if (isExpense) colors.dangerTint else colors.successTint

        currentCategoryList.forEach { cat ->
          CategoryIconButton(
            label = cat.name,
            icon = getCategoryIcon(cat.name, cat.iconName),
            selected = selectedCategory.equals(cat.name, ignoreCase = true),
            onClick = { selectedCategory = cat.name },
            baseColor = currentBaseColor,
            tintColor = currentTintColor
          )
        }
      }

      Spacer(modifier = Modifier.height(8.dp))

      // 4. Account Tag Selector
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically
      ) {
        listOf("UPI", "Bank", "Cash").forEach { tag ->
          val isSelected = selectedAccountTag == tag
          Box(
            modifier = Modifier
              .weight(1f)
              .clip(RoundedCornerShape(12.dp))
              .background(if (isSelected) colors.ink else colors.surface)
              .border(0.8.dp, if (isSelected) colors.ink else colors.divider, RoundedCornerShape(12.dp))
              .clickable { selectedAccountTag = tag }
              .padding(vertical = 9.dp)
              .testTag("tag_$tag"),
            contentAlignment = Alignment.Center
          ) {
            Text(
              text = tag,
              fontSize = 12.5.sp,
              fontWeight = FontWeight.Bold,
              color = if (isSelected) colors.onInk else colors.textPrimary
            )
          }
        }
      }

      Spacer(modifier = Modifier.height(8.dp))

      // 5. Compact Quick Options Row (Date/Time + Receipt + Secret)
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically
      ) {
        // Date & Time Pill
        Row(
          modifier = Modifier
            .weight(1.35f)
            .height(44.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(colors.surface)
            .border(0.8.dp, colors.divider, RoundedCornerShape(12.dp))
            .clickable {
              val currentYear = selectedCalendar.get(Calendar.YEAR)
              val currentMonth = selectedCalendar.get(Calendar.MONTH)
              val currentDay = selectedCalendar.get(Calendar.DAY_OF_MONTH)

              DatePickerDialog(
                context,
                { _, y, m, d ->
                  val hour = selectedCalendar.get(Calendar.HOUR_OF_DAY)
                  val min = selectedCalendar.get(Calendar.MINUTE)
                  TimePickerDialog(
                    context,
                    { _, h, mn ->
                      selectedCalendar = Calendar.getInstance().apply {
                        set(y, m, d, h, mn, 0)
                      }
                    },
                    hour,
                    min,
                    false
                  ).show()
                },
                currentYear,
                currentMonth,
                currentDay
              ).show()
            }
            .padding(horizontal = 10.dp),
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
          Icon(
            imageVector = Icons.Default.CalendarMonth,
            contentDescription = "Select Date & Time",
            tint = colors.textPrimary,
            modifier = Modifier.size(16.dp)
          )
          Text(
            text = shortDateFormat.format(selectedCalendar.time),
            fontSize = 11.5.sp,
            fontWeight = FontWeight.SemiBold,
            color = colors.textPrimary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
          )
        }

        // Receipt Pill
        Row(
          modifier = Modifier
            .weight(1f)
            .height(44.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(if (!receiptUriString.isNullOrBlank()) colors.indigoTint else colors.surface)
            .border(0.8.dp, if (!receiptUriString.isNullOrBlank()) colors.indigoText.copy(alpha = 0.35f) else colors.divider, RoundedCornerShape(12.dp))
            .clickable {
              if (!receiptUriString.isNullOrBlank()) {
                showReceiptPreview = true
              } else {
                photoPickerLauncher.launch(
                  PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                )
              }
            }
            .padding(horizontal = 10.dp),
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.Center
        ) {
          if (!receiptUriString.isNullOrBlank()) {
            AsyncImage(
              model = receiptUriString,
              contentDescription = "Receipt thumbnail",
              contentScale = ContentScale.Crop,
              modifier = Modifier.size(24.dp).clip(RoundedCornerShape(6.dp))
            )
            Spacer(modifier = Modifier.width(6.dp))
            Text(
              text = "Receipt",
              fontSize = 11.5.sp,
              fontWeight = FontWeight.Bold,
              color = colors.indigoText,
              maxLines = 1,
              overflow = TextOverflow.Ellipsis,
              modifier = Modifier.weight(1f)
            )
            Icon(
              imageVector = Icons.Default.Close,
              contentDescription = "Remove receipt",
              tint = colors.dangerText,
              modifier = Modifier
                .size(16.dp)
                .clickable { receiptUriString = null }
            )
          } else {
            Icon(
              imageVector = Icons.Default.AddPhotoAlternate,
              contentDescription = "Attach Receipt",
              tint = colors.textPrimary,
              modifier = Modifier.size(16.dp)
            )
            Spacer(modifier = Modifier.width(4.dp))
            Text(
              text = "Receipt",
              fontSize = 11.5.sp,
              fontWeight = FontWeight.SemiBold,
              color = colors.textPrimary,
              maxLines = 1
            )
          }
        }

        // Secret Pill Toggle
        Row(
          modifier = Modifier
            .height(44.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(if (isSecret) colors.ink else colors.surface)
            .border(0.8.dp, if (isSecret) colors.ink else colors.divider, RoundedCornerShape(12.dp))
            .clickable { isSecret = !isSecret }
            .padding(horizontal = 12.dp),
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
          Icon(
            imageVector = if (isSecret) Icons.Default.Lock else Icons.Default.LockOpen,
            contentDescription = "Toggle Secret",
            tint = if (isSecret) colors.onInk else colors.textPrimary,
            modifier = Modifier.size(15.dp)
          )
          Text(
            text = "Secret",
            fontSize = 11.5.sp,
            fontWeight = FontWeight.Bold,
            color = if (isSecret) colors.onInk else colors.textPrimary,
            maxLines = 1
          )
        }
      }

      Spacer(modifier = Modifier.height(8.dp))

      // 6. Compact Note Input (unclipped height >= 52dp with explicit text/cursor/placeholder colors)
      OutlinedTextField(
        value = note,
        onValueChange = { note = it },
        placeholder = { Text("Note (optional) — e.g. Lunch, Uber, Coffee", fontSize = 13.sp, color = colors.textSecondary) },
        singleLine = true,
        textStyle = TextStyle(fontSize = 13.5.sp, color = colors.textPrimary),
        shape = RoundedCornerShape(12.dp),
        colors = OutlinedTextFieldDefaults.colors(
          focusedContainerColor = colors.surface,
          unfocusedContainerColor = colors.surface,
          focusedBorderColor = colors.ink,
          unfocusedBorderColor = colors.divider,
          focusedTextColor = colors.textPrimary,
          unfocusedTextColor = colors.textPrimary,
          focusedPlaceholderColor = colors.textSecondary,
          unfocusedPlaceholderColor = colors.textSecondary,
          cursorColor = colors.ink
        ),
        modifier = Modifier
          .fillMaxWidth()
          .heightIn(min = 52.dp)
          .testTag("note_input")
      )

      Spacer(modifier = Modifier.height(12.dp))

      // 7. Footer Action Buttons
      val parsedAmount = amountInput.toDoubleOrNull() ?: 0.0
      val isSaveEnabled = parsedAmount > 0.0

      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(10.dp)
      ) {
        Button(
          onClick = { handleDismiss() },
          shape = RoundedCornerShape(999.dp),
          colors = ButtonDefaults.buttonColors(
            containerColor = BachatDanger,
            contentColor = Color.White
          ),
          contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
          modifier = Modifier
            .weight(0.35f)
            .height(46.dp)
            .testTag("cancel_button")
        ) {
          Text(
            text = "Cancel",
            fontSize = 14.sp,
            fontWeight = FontWeight.Bold,
            maxLines = 1
          )
        }

        Button(
          onClick = {
            if (isSaveEnabled) {
              keyboardController?.hide()
              onSaveTransaction(
                if (note.isNotBlank()) note.trim() else selectedCategory,
                parsedAmount,
                transactionType,
                selectedCategory,
                selectedAccountTag,
                selectedCalendar.timeInMillis,
                isSecret,
                note.trim(),
                receiptUriString
              )
            }
          },
          enabled = isSaveEnabled,
          shape = RoundedCornerShape(999.dp),
          colors = ButtonDefaults.buttonColors(
            containerColor = colors.ink,
            contentColor = colors.onInk,
            disabledContainerColor = colors.surface,
            disabledContentColor = colors.textSecondary
          ),
          contentPadding = PaddingValues(horizontal = 16.dp, vertical = 10.dp),
          modifier = Modifier
            .weight(0.65f)
            .height(46.dp)
            .testTag("save_transaction_button")
        ) {
          Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center
          ) {
            Icon(
              imageVector = Icons.Default.Check,
              contentDescription = null,
              modifier = Modifier.size(16.dp)
            )
            Spacer(modifier = Modifier.width(6.dp))
            Text(
              text = if (isEditing) "Update" else "Save",
              fontSize = 15.sp,
              fontWeight = FontWeight.Bold,
              maxLines = 1
            )
          }
        }
      }

      Spacer(modifier = Modifier.height(12.dp))
    }
  }

  if (showReceiptPreview && !receiptUriString.isNullOrBlank()) {
    Dialog(onDismissRequest = { showReceiptPreview = false }) {
      Surface(
        shape = RoundedCornerShape(20.dp),
        color = colors.cardBackground,
        modifier = Modifier.fillMaxWidth()
      ) {
        Column(modifier = Modifier.padding(16.dp)) {
          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
          ) {
            Text(
              text = "Attached Receipt",
              fontSize = 16.sp,
              fontWeight = FontWeight.Bold,
              color = colors.textPrimary
            )
            IconButton(onClick = { showReceiptPreview = false }, modifier = Modifier.size(32.dp)) {
              Icon(Icons.Default.Close, contentDescription = "Close preview", tint = colors.textSecondary)
            }
          }
          Spacer(modifier = Modifier.height(8.dp))
          AsyncImage(
            model = receiptUriString,
            contentDescription = "Receipt full preview",
            contentScale = ContentScale.Fit,
            modifier = Modifier
              .fillMaxWidth()
              .heightIn(min = 200.dp, max = 420.dp)
              .clip(RoundedCornerShape(12.dp))
          )
        }
      }
    }
  }
}
