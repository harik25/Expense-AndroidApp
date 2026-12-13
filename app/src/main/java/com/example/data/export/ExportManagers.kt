package com.example.data.export

import android.content.Context
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import com.example.data.model.CategoryItem
import com.example.data.model.Goal
import com.example.data.model.Habit
import com.example.data.model.RecurringBill
import com.example.data.model.Transaction
import com.example.data.model.TransactionType
import com.example.data.model.formatRupee
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

data class BackupData(
  val transactions: List<Transaction>,
  val goals: List<Goal>,
  val categories: List<CategoryItem>,
  val recurringBills: List<RecurringBill>,
  val habits: List<Habit> = emptyList()
)

object JsonBackupManager {

  fun exportToJson(
    transactions: List<Transaction>,
    goals: List<Goal>,
    categories: List<CategoryItem> = emptyList(),
    recurringBills: List<RecurringBill> = emptyList(),
    habits: List<Habit> = emptyList()
  ): String {
    val root = JSONObject()
    root.put("version", 3)

    val txArray = JSONArray()
    for (tx in transactions) {
      val obj = JSONObject()
      obj.put("id", tx.id)
      obj.put("title", tx.title)
      obj.put("amount", tx.amount)
      obj.put("type", tx.type.name)
      obj.put("category", tx.category)
      obj.put("accountTag", tx.accountTag)
      obj.put("timestamp", tx.timestamp)
      obj.put("isAuto", tx.isAuto)
      obj.put("isSecret", tx.isSecret)
      obj.put("note", tx.note)
      obj.put("receiptUri", tx.receiptUri ?: "")
      txArray.put(obj)
    }
    root.put("transactions", txArray)

    val goalArray = JSONArray()
    for (goal in goals) {
      val obj = JSONObject()
      obj.put("id", goal.id)
      obj.put("title", goal.title)
      obj.put("cadence", goal.cadence)
      obj.put("category", goal.category)
      obj.put("targetAmount", goal.targetAmount)
      goalArray.put(obj)
    }
    root.put("goals", goalArray)

    val catArray = JSONArray()
    for (cat in categories) {
      val obj = JSONObject()
      obj.put("id", cat.id)
      obj.put("name", cat.name)
      obj.put("type", cat.type.name)
      obj.put("iconName", cat.iconName)
      obj.put("colorHex", cat.colorHex)
      obj.put("isDefault", cat.isDefault)
      catArray.put(obj)
    }
    root.put("categories", catArray)

    val billArray = JSONArray()
    for (bill in recurringBills) {
      val obj = JSONObject()
      obj.put("id", bill.id)
      obj.put("title", bill.title)
      obj.put("amount", bill.amount)
      obj.put("category", bill.category)
      obj.put("dueDayOfMonth", bill.dueDayOfMonth)
      obj.put("cadence", bill.cadence)
      obj.put("accountTag", bill.accountTag)
      obj.put("note", bill.note)
      obj.put("isAutoPay", bill.isAutoPay)
      obj.put("lastPaidMonthKey", bill.lastPaidMonthKey)
      obj.put("isPaused", bill.isPaused)
      billArray.put(obj)
    }
    root.put("recurringBills", billArray)

    val habitArray = JSONArray()
    for (habit in habits) {
      val obj = JSONObject()
      obj.put("id", habit.id)
      obj.put("title", habit.title)
      obj.put("category", habit.category)
      obj.put("iconName", habit.iconName)
      obj.put("colorHex", habit.colorHex)
      obj.put("reminderHour", habit.reminderHour)
      obj.put("reminderMinute", habit.reminderMinute)
      obj.put("reminderEnabled", habit.reminderEnabled)
      obj.put("completedDateKeys", habit.completedDateKeys)
      obj.put("isPaused", habit.isPaused)
      obj.put("createdAt", habit.createdAt)
      obj.put("reminderFrequencyType", habit.reminderFrequencyType)
      obj.put("intervalHours", habit.intervalHours)
      obj.put("windowEndHour", habit.windowEndHour)
      obj.put("windowEndMinute", habit.windowEndMinute)
      obj.put("dailyProgressDateKey", habit.dailyProgressDateKey)
      obj.put("dailyDoneCount", habit.dailyDoneCount)
      habitArray.put(obj)
    }
    root.put("habits", habitArray)

    return root.toString(2)
  }

  fun importFromJson(jsonString: String): Pair<List<Transaction>, List<Goal>> {
    val backup = importFromJsonDetailed(jsonString)
    return Pair(backup.transactions, backup.goals)
  }

  fun importFromJsonDetailed(jsonString: String): BackupData {
    val root = JSONObject(jsonString)
    val transactions = mutableListOf<Transaction>()
    val goals = mutableListOf<Goal>()
    val categories = mutableListOf<CategoryItem>()
    val recurringBills = mutableListOf<RecurringBill>()
    val habits = mutableListOf<Habit>()

    if (root.has("transactions")) {
      val txArray = root.getJSONArray("transactions")
      for (i in 0 until txArray.length()) {
        val obj = txArray.getJSONObject(i)
        val receipt = obj.optString("receiptUri", "")
        transactions.add(
          Transaction(
            id = obj.optLong("id", 0),
            title = obj.optString("title", ""),
            amount = obj.optDouble("amount", 0.0),
            type = if (obj.optString("type") == "INCOME") TransactionType.INCOME else TransactionType.EXPENSE,
            category = obj.optString("category", "Food"),
            accountTag = obj.optString("accountTag", "UPI"),
            timestamp = obj.optLong("timestamp", System.currentTimeMillis()),
            isAuto = obj.optBoolean("isAuto", false),
            isSecret = obj.optBoolean("isSecret", false),
            note = obj.optString("note", ""),
            receiptUri = if (receipt.isBlank()) null else receipt
          )
        )
      }
    }

    if (root.has("goals")) {
      val goalArray = root.getJSONArray("goals")
      for (i in 0 until goalArray.length()) {
        val obj = goalArray.getJSONObject(i)
        goals.add(
          Goal(
            id = obj.optLong("id", 0),
            title = obj.optString("title", "Budget"),
            cadence = obj.optString("cadence", "monthly"),
            category = obj.optString("category", "Food"),
            targetAmount = obj.optDouble("targetAmount", 1000.0)
          )
        )
      }
    }

    if (root.has("categories")) {
      val catArray = root.getJSONArray("categories")
      for (i in 0 until catArray.length()) {
        val obj = catArray.getJSONObject(i)
        val catName = obj.optString("name", "")
        if (catName.isNotBlank()) {
          categories.add(
            CategoryItem(
              id = obj.optLong("id", 0),
              name = catName,
              type = if (obj.optString("type") == "INCOME") TransactionType.INCOME else TransactionType.EXPENSE,
              iconName = obj.optString("iconName", "Restaurant"),
              colorHex = obj.optLong("colorHex", 0xFF4338CA),
              isDefault = obj.optBoolean("isDefault", false)
            )
          )
        }
      }
    }

    if (root.has("recurringBills")) {
      val billArray = root.getJSONArray("recurringBills")
      for (i in 0 until billArray.length()) {
        val obj = billArray.getJSONObject(i)
        val billTitle = obj.optString("title", "")
        if (billTitle.isNotBlank()) {
          recurringBills.add(
            RecurringBill(
              id = obj.optLong("id", 0),
              title = billTitle,
              amount = obj.optDouble("amount", 0.0),
              category = obj.optString("category", "Housing"),
              dueDayOfMonth = obj.optInt("dueDayOfMonth", 1),
              cadence = obj.optString("cadence", "Monthly"),
              accountTag = obj.optString("accountTag", "UPI"),
              note = obj.optString("note", ""),
              isAutoPay = obj.optBoolean("isAutoPay", false),
              lastPaidMonthKey = obj.optString("lastPaidMonthKey", ""),
              isPaused = obj.optBoolean("isPaused", false)
            )
          )
        }
      }
    }

    if (root.has("habits")) {
      val habitArray = root.getJSONArray("habits")
      for (i in 0 until habitArray.length()) {
        val obj = habitArray.getJSONObject(i)
        val habitTitle = obj.optString("title", "")
        if (habitTitle.isNotBlank()) {
          habits.add(
            Habit(
              id = obj.optLong("id", 0),
              title = habitTitle,
              category = obj.optString("category", "Health"),
              iconName = obj.optString("iconName", "FitnessCenter"),
              colorHex = obj.optLong("colorHex", 0xFF10B981),
              reminderHour = obj.optInt("reminderHour", 8),
              reminderMinute = obj.optInt("reminderMinute", 0),
              reminderEnabled = obj.optBoolean("reminderEnabled", true),
              completedDateKeys = obj.optString("completedDateKeys", ""),
              isPaused = obj.optBoolean("isPaused", false),
              createdAt = obj.optLong("createdAt", System.currentTimeMillis()),
              reminderFrequencyType = obj.optString("reminderFrequencyType", Habit.FREQUENCY_DAILY),
              intervalHours = obj.optInt("intervalHours", 1),
              windowEndHour = obj.optInt("windowEndHour", 22),
              windowEndMinute = obj.optInt("windowEndMinute", 0),
              dailyProgressDateKey = obj.optString("dailyProgressDateKey", ""),
              dailyDoneCount = obj.optInt("dailyDoneCount", 0)
            )
          )
        }
      }
    }

    return BackupData(
      transactions = transactions,
      goals = goals,
      categories = categories,
      recurringBills = recurringBills,
      habits = habits
    )
  }
}

object PdfExportManager {

  fun generateActivityPdf(
    context: Context,
    transactions: List<Transaction>,
    periodLabel: String
  ): File {
    val pdfDocument = PdfDocument()
    try {
      val titlePaint = Paint().apply {
        color = Color.parseColor("#111827")
        textSize = 20f
        typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        isAntiAlias = true
      }

      val subPaint = Paint().apply {
        color = Color.parseColor("#6B7280")
        textSize = 11f
        isAntiAlias = true
      }

      val headerBgPaint = Paint().apply {
        color = Color.parseColor("#F8F9FA")
        style = Paint.Style.FILL
      }

      val headerTextPaint = Paint().apply {
        color = Color.parseColor("#111827")
        textSize = 10.5f
        typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        isAntiAlias = true
      }

      val headerAmountPaint = Paint(headerTextPaint).apply {
        textAlign = Paint.Align.RIGHT
      }

      val rowTextPaint = Paint().apply {
        color = Color.parseColor("#111827")
        textSize = 10f
        isAntiAlias = true
      }

      val expenseAmountPaint = Paint().apply {
        color = Color.parseColor("#FF4D4D")
        textSize = 10.5f
        typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        isAntiAlias = true
        textAlign = Paint.Align.RIGHT
      }

      val incomeAmountPaint = Paint().apply {
        color = Color.parseColor("#22C55E")
        textSize = 10.5f
        typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        isAntiAlias = true
        textAlign = Paint.Align.RIGHT
      }

      val linePaint = Paint().apply {
        color = Color.parseColor("#E5E7EB")
        strokeWidth = 1f
      }

      val sdf = SimpleDateFormat("dd MMMM yyyy, HH:mm", Locale.getDefault())
      val generatedStr = sdf.format(Date())
      val dateFmt = SimpleDateFormat("dd MMM, HH:mm", Locale.getDefault())

      var pageNumber = 1
      var page = pdfDocument.startPage(PdfDocument.PageInfo.Builder(595, 842, pageNumber).create())
      var canvas = page.canvas

      fun drawPageHeader(isFirstPage: Boolean): Float {
        var curY = 48f
        if (isFirstPage) {
          canvas.drawText("My Expense — Activity & Expense Report", 40f, curY, titlePaint)
          curY += 18f
          canvas.drawText("Period: $periodLabel  |  Generated on: $generatedStr", 40f, curY, subPaint)
          curY += 22f
        } else {
          canvas.drawText("My Expense — Activity Report (Page $pageNumber)", 40f, curY, subPaint)
          curY += 16f
        }
        canvas.drawRect(40f, curY, 555f, curY + 24f, headerBgPaint)
        canvas.drawText("DATE & TIME", 48f, curY + 16f, headerTextPaint)
        canvas.drawText("CATEGORY", 160f, curY + 16f, headerTextPaint)
        canvas.drawText("TAG", 265f, curY + 16f, headerTextPaint)
        canvas.drawText("NOTE", 320f, curY + 16f, headerTextPaint)
        canvas.drawText("AMOUNT", 545f, curY + 16f, headerAmountPaint)
        return curY + 30f
      }

      var y = drawPageHeader(isFirstPage = true)
      var totalExpense = 0.0
      var totalIncome = 0.0

      for (tx in transactions) {
        if (y > 770f) {
          pdfDocument.finishPage(page)
          pageNumber++
          page = pdfDocument.startPage(PdfDocument.PageInfo.Builder(595, 842, pageNumber).create())
          canvas = page.canvas
          y = drawPageHeader(isFirstPage = false)
        }

        if (tx.type == TransactionType.EXPENSE) totalExpense += tx.amount else totalIncome += tx.amount

        val dateStr = dateFmt.format(Date(tx.timestamp))
        canvas.drawText(dateStr, 48f, y + 14f, rowTextPaint)
        val catLabel = tx.category + if (tx.isAuto) " (AUTO)" else ""
        canvas.drawText(if (catLabel.length > 18) catLabel.take(15) + "..." else catLabel, 160f, y + 14f, rowTextPaint)
        canvas.drawText(tx.accountTag, 265f, y + 14f, rowTextPaint)
        val noteStr = if (tx.note.isNotBlank()) tx.note else if (tx.title.isNotBlank()) tx.title else "—"
        canvas.drawText(if (noteStr.length > 26) noteStr.take(23) + "..." else noteStr, 320f, y + 14f, rowTextPaint)

        val amountStr = (if (tx.type == TransactionType.EXPENSE) "-" else "+") + formatRupee(tx.amount)
        val p = if (tx.type == TransactionType.EXPENSE) expenseAmountPaint else incomeAmountPaint
        canvas.drawText(amountStr, 545f, y + 14f, p)

        canvas.drawLine(40f, y + 22f, 555f, y + 22f, linePaint)
        y += 26f
      }

      if (y > 785f) {
        pdfDocument.finishPage(page)
        pageNumber++
        page = pdfDocument.startPage(PdfDocument.PageInfo.Builder(595, 842, pageNumber).create())
        canvas = page.canvas
        y = 56f
      } else {
        y += 16f
      }

      val summaryIncomePaint = Paint(incomeAmountPaint).apply { textAlign = Paint.Align.LEFT }
      val summaryExpensePaint = Paint(expenseAmountPaint).apply { textAlign = Paint.Align.LEFT }
      canvas.drawText("Total Income: ${formatRupee(totalIncome)}", 48f, y, summaryIncomePaint)
      canvas.drawText("Total Expense: ${formatRupee(totalExpense)}", 260f, y, summaryExpensePaint)
      canvas.drawText("Entries: ${transactions.size}", 470f, y, subPaint)

      pdfDocument.finishPage(page)

      val outputDir = File(context.cacheDir, "reports").apply { mkdirs() }
      val outputFile = File(outputDir, "Expense_Activity_${System.currentTimeMillis()}.pdf")
      FileOutputStream(outputFile).use { fos ->
        pdfDocument.writeTo(fos)
      }
      return outputFile
    } finally {
      pdfDocument.close()
    }
  }
}
