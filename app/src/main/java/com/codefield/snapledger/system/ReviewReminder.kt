package com.codefield.snapledger.system

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import androidx.work.CoroutineWorker
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import androidx.work.workDataOf
import com.codefield.snapledger.LedgerApplication
import com.codefield.snapledger.MainActivity
import com.codefield.snapledger.R
import com.codefield.snapledger.logic.MoneyFormat
import com.codefield.snapledger.logic.MonthlyStats
import com.codefield.snapledger.logic.RateTable
import com.codefield.snapledger.logic.ReminderSchedule
import com.codefield.snapledger.model.Money
import java.time.Duration
import java.time.YearMonth
import java.time.ZoneId
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter
import kotlinx.coroutines.flow.first

class ReviewReminder(private val context: Context) {
    fun schedule(replace: Boolean = false) {
        val now = ZonedDateTime.now()
        val request = OneTimeWorkRequestBuilder<ReviewReminderWorker>()
            .setInitialDelay(Duration.between(now, ReminderSchedule.next(now)))
            .build()
        val policy = if (replace) ExistingWorkPolicy.REPLACE else ExistingWorkPolicy.KEEP
        WorkManager.getInstance(context).enqueueUniqueWork(WORK_MONTHLY, policy, request)
    }

    fun cancel() {
        WorkManager.getInstance(context).cancelUniqueWork(WORK_MONTHLY)
    }

    fun sendNow(month: YearMonth) {
        val request = OneTimeWorkRequestBuilder<ReviewReminderWorker>()
            .setInputData(workDataOf(KEY_MONTH to month.toString()))
            .build()
        WorkManager.getInstance(context).enqueueUniqueWork(WORK_TEST, ExistingWorkPolicy.REPLACE, request)
    }

    internal fun notify(month: YearMonth, total: Money) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) return
        val manager = context.getSystemService(NotificationManager::class.java)
        manager.createNotificationChannel(
            NotificationChannel(CHANNEL, context.getString(R.string.reminder_channel), NotificationManager.IMPORTANCE_DEFAULT)
        )
        val locale = context.resources.configuration.locales[0]
        val monthText = month.format(DateTimeFormatter.ofPattern(context.getString(R.string.review_month_short_pattern), locale))
        val open = Intent(context, MainActivity::class.java)
            .putExtra(EXTRA_MONTH, month.toString())
            .addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP)
        val pending = PendingIntent.getActivity(
            context, month.hashCode(), open, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        val notification = NotificationCompat.Builder(context, CHANNEL)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle(context.getString(R.string.reminder_title, monthText))
            .setContentText(context.getString(R.string.reminder_text, MoneyFormat.format(total)))
            .setContentIntent(pending)
            .setAutoCancel(true)
            .build()
        NotificationManagerCompat.from(context).notify(NOTIFICATION_ID, notification)
    }

    companion object {
        const val EXTRA_MONTH = "open_review_month"
        internal const val KEY_MONTH = "month"
        private const val CHANNEL = "monthly_review"
        private const val WORK_MONTHLY = "monthly_review_reminder"
        private const val WORK_TEST = "monthly_review_test"
        private const val NOTIFICATION_ID = 1001
    }
}

class ReviewReminderWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result {
        val container = (applicationContext as LedgerApplication).container
        val testMonth = inputData.getString(ReviewReminder.KEY_MONTH)
        if (testMonth == null) {
            if (!container.settings.reviewReminder) return Result.success()
            container.reviewReminder.schedule(replace = true)
        }
        val zone = ZoneId.systemDefault()
        val month = testMonth?.let(YearMonth::parse) ?: YearMonth.now(zone).minusMonths(1)
        val entries = container.repository.observeEntries().first()
        val rates = RateTable(container.repository.observeRates().first())
        val summary = MonthlyStats.summarize(entries, month, container.settings.homeCurrency, rates, zone)
        if (summary.entryCount > 0) container.reviewReminder.notify(month, Money(summary.totalMinor, summary.currency))
        return Result.success()
    }
}
