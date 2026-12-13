package com.example.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import com.example.data.model.CategoryItem
import com.example.data.model.DEFAULT_CATEGORIES
import com.example.data.model.Goal
import com.example.data.model.Habit
import com.example.data.model.RecurringBill
import com.example.data.model.Transaction
import com.example.data.model.TransactionType
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import java.util.Calendar

@Database(
  entities = [Transaction::class, Goal::class, CategoryItem::class, RecurringBill::class, Habit::class],
  version = 8,
  exportSchema = false
)
abstract class BachatDatabase : RoomDatabase() {
  abstract fun transactionDao(): TransactionDao
  abstract fun goalDao(): GoalDao
  abstract fun categoryDao(): CategoryDao
  abstract fun recurringBillDao(): RecurringBillDao
  abstract fun habitDao(): HabitDao

  companion object {
    @Volatile
    private var INSTANCE: BachatDatabase? = null

    private val MIGRATION_6_7 = object : Migration(6, 7) {
      override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL(
          """
          CREATE TABLE IF NOT EXISTS `habits` (
            `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
            `title` TEXT NOT NULL,
            `category` TEXT NOT NULL,
            `iconName` TEXT NOT NULL,
            `colorHex` INTEGER NOT NULL,
            `reminderHour` INTEGER NOT NULL,
            `reminderMinute` INTEGER NOT NULL,
            `reminderEnabled` INTEGER NOT NULL,
            `completedDateKeys` TEXT NOT NULL,
            `isPaused` INTEGER NOT NULL,
            `createdAt` INTEGER NOT NULL
          )
          """.trimIndent()
        )
      }
    }

    private val MIGRATION_7_8 = object : Migration(7, 8) {
      override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL("ALTER TABLE `habits` ADD COLUMN `reminderFrequencyType` TEXT NOT NULL DEFAULT 'DAILY'")
        db.execSQL("ALTER TABLE `habits` ADD COLUMN `intervalHours` INTEGER NOT NULL DEFAULT 1")
        db.execSQL("ALTER TABLE `habits` ADD COLUMN `windowEndHour` INTEGER NOT NULL DEFAULT 22")
        db.execSQL("ALTER TABLE `habits` ADD COLUMN `windowEndMinute` INTEGER NOT NULL DEFAULT 0")
        db.execSQL("ALTER TABLE `habits` ADD COLUMN `dailyProgressDateKey` TEXT NOT NULL DEFAULT ''")
        db.execSQL("ALTER TABLE `habits` ADD COLUMN `dailyDoneCount` INTEGER NOT NULL DEFAULT 0")
      }
    }

    fun getDatabase(context: Context, scope: CoroutineScope): BachatDatabase {
      return INSTANCE ?: synchronized(this) {
        val instance = Room.databaseBuilder(
          context.applicationContext,
          BachatDatabase::class.java,
          "bachat_database"
        )
        .addMigrations(MIGRATION_6_7, MIGRATION_7_8)
        .addCallback(BachatDatabaseCallback(scope))
        .fallbackToDestructiveMigration()
        .build()
        INSTANCE = instance
        
        // Ensure default categories exist if database was already created before
        scope.launch(Dispatchers.IO) {
          try {
            val existing = instance.categoryDao().getCategoryByName("Food")
            if (existing == null) {
              instance.categoryDao().insertCategories(DEFAULT_CATEGORIES)
            }
          } catch (_: Exception) {}
        }

        instance
      }
    }

    private class BachatDatabaseCallback(
      private val scope: CoroutineScope
    ) : RoomDatabase.Callback() {
      override fun onCreate(db: SupportSQLiteDatabase) {
        super.onCreate(db)
        INSTANCE?.let { database ->
          scope.launch(Dispatchers.IO) {
            populateInitialData(
              database.transactionDao(),
              database.goalDao(),
              database.categoryDao(),
              database.recurringBillDao(),
              database.habitDao()
            )
          }
        }
      }
    }

    suspend fun populateInitialData(
      transactionDao: TransactionDao,
      goalDao: GoalDao,
      categoryDao: CategoryDao,
      recurringBillDao: RecurringBillDao,
      habitDao: HabitDao? = null
    ) {
      categoryDao.insertCategories(DEFAULT_CATEGORIES)
      val now = Calendar.getInstance()
      val year = now.get(Calendar.YEAR)
      val month = now.get(Calendar.MONTH)

      // 14th of this month, 21:10
      val cal14 = Calendar.getInstance().apply {
        set(year, month, 14, 21, 10, 0)
        set(Calendar.MILLISECOND, 0)
      }

      // 1st of this month, 21:10
      val cal01 = Calendar.getInstance().apply {
        set(year, month, 1, 21, 10, 0)
        set(Calendar.MILLISECOND, 0)
      }

      // Last month dates for comparison (Total = 1178)
      val calLastMonth = Calendar.getInstance().apply {
        add(Calendar.MONTH, -1)
        set(Calendar.DAY_OF_MONTH, 15)
        set(Calendar.HOUR_OF_DAY, 14)
      }
      val calLastMonth2 = Calendar.getInstance().apply {
        add(Calendar.MONTH, -1)
        set(Calendar.DAY_OF_MONTH, 5)
        set(Calendar.HOUR_OF_DAY, 10)
      }

      val initialTransactions = listOf(
        // Income to make total balance ₹3,156 (3505 - 349 = 3156)
        Transaction(
          title = "Salary",
          amount = 3505.0,
          type = TransactionType.INCOME,
          category = "Salary",
          accountTag = "Bank",
          timestamp = cal01.timeInMillis,
          isAuto = false,
          isSecret = false,
          note = "Monthly salary"
        ),
        // Food expense ₹200 on 14th
        Transaction(
          title = "Food",
          amount = 200.0,
          type = TransactionType.EXPENSE,
          category = "Food",
          accountTag = "UPI",
          timestamp = cal14.timeInMillis,
          isAuto = false,
          isSecret = false,
          note = "Dinner"
        ),
        // Personal/Health expense ₹149 on 1st with Netflix note
        Transaction(
          title = "Personal/Health",
          amount = 149.0,
          type = TransactionType.EXPENSE,
          category = "Personal/Health",
          accountTag = "UPI",
          timestamp = cal01.timeInMillis,
          isAuto = true,
          isSecret = false,
          note = "Netflix"
        ),
        // Last month transactions for comparison (Total = ₹1,178)
        Transaction(
          title = "Food",
          amount = 678.0,
          type = TransactionType.EXPENSE,
          category = "Food",
          accountTag = "UPI",
          timestamp = calLastMonth.timeInMillis,
          isAuto = false,
          isSecret = false,
          note = "Groceries"
        ),
        Transaction(
          title = "Transport",
          amount = 500.0,
          type = TransactionType.EXPENSE,
          category = "Transport",
          accountTag = "UPI",
          timestamp = calLastMonth2.timeInMillis,
          isAuto = false,
          isSecret = false,
          note = "Fuel"
        )
      )

      val initialGoals = listOf(
        Goal(
          title = "Food Budget",
          cadence = "monthly",
          category = "Food",
          targetAmount = 5000.0
        ),
        Goal(
          title = "Transport Budget",
          cadence = "monthly",
          category = "Transport",
          targetAmount = 2500.0
        ),
        Goal(
          title = "Personal/Health Budget",
          cadence = "monthly",
          category = "Personal/Health",
          targetAmount = 2000.0
        )
      )

      val initialBills = listOf(
        RecurringBill(
          title = "Netflix Subscription",
          amount = 149.0,
          category = "Personal/Health",
          dueDayOfMonth = 1,
          cadence = "Monthly",
          accountTag = "UPI",
          note = "Standard plan",
          isAutoPay = true,
          lastPaidMonthKey = String.format(java.util.Locale.US, "%d-%02d", year, month + 1)
        ),
        RecurringBill(
          title = "Airtel Broadband WiFi",
          amount = 799.0,
          category = "Housing",
          dueDayOfMonth = 10,
          cadence = "Monthly",
          accountTag = "UPI",
          note = "Home fiber internet",
          isAutoPay = false
        ),
        RecurringBill(
          title = "Apartment Maintenance / Rent",
          amount = 12000.0,
          category = "Housing",
          dueDayOfMonth = 5,
          cadence = "Monthly",
          accountTag = "Bank",
          note = "Monthly rent & maintenance",
          isAutoPay = false
        ),
        RecurringBill(
          title = "Cult.fit / Gym Membership",
          amount = 1500.0,
          category = "Personal/Health",
          dueDayOfMonth = 15,
          cadence = "Monthly",
          accountTag = "UPI",
          note = "Fitness subscription",
          isAutoPay = false
        )
      )

      val initialHabits = listOf(
        Habit(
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
        ),
        Habit(
          title = "Daily Expense Check-in",
          category = "Finance",
          iconName = "AccountBalanceWallet",
          colorHex = 0xFF4338CA,
          reminderHour = 20,
          reminderMinute = 30,
          reminderEnabled = true
        ),
        Habit(
          title = "Morning Walk 20 mins",
          category = "Fitness",
          iconName = "FitnessCenter",
          colorHex = 0xFF10B981,
          reminderHour = 7,
          reminderMinute = 30,
          reminderEnabled = true
        )
      )

      transactionDao.insertTransactions(initialTransactions)
      goalDao.insertGoals(initialGoals)
      recurringBillDao.insertBills(initialBills)
      habitDao?.insertHabits(initialHabits)
    }
  }
}
