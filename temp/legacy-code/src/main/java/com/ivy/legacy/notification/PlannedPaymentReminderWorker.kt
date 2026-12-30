package com.ivy.wallet.domain.deprecated.logic.notification

import android.app.PendingIntent
import android.content.Context
import androidx.core.app.NotificationCompat
import androidx.hilt.work.HiltWorker
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import com.ivy.base.legacy.SharedPrefs
import com.ivy.base.legacy.stringRes
import com.ivy.base.time.TimeConverter
import com.ivy.base.time.TimeProvider
import com.ivy.data.db.dao.read.TransactionDao
import com.ivy.data.db.entity.TransactionEntity
import com.ivy.domain.AppStarter
import com.ivy.legacy.utils.atEndOfDay
import com.ivy.ui.R
import com.ivy.wallet.android.notification.IvyNotificationChannel
import com.ivy.wallet.android.notification.NotificationService
import dagger.assisted.Assisted
import dagger.assisted.AssistedInject
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** Notifies on the day a planned payment is due and still unpaid. */
@HiltWorker
class PlannedPaymentReminderWorker @AssistedInject constructor(
    @Assisted appContext: Context,
    @Assisted params: WorkerParameters,
    private val transactionDao: TransactionDao,
    private val notificationService: NotificationService,
    private val sharedPrefs: SharedPrefs,
    private val appStarter: AppStarter,
    private val timeProvider: TimeProvider,
    private val timeConverter: TimeConverter,
) : CoroutineWorker(appContext, params) {

    companion object {
        const val NOTIFICATION_ID = 2
        private const val MAX_LISTED = 5
    }

    override suspend fun doWork(): Result = withContext(Dispatchers.IO) {
        // The user can switch notifications off after the work has been scheduled
        if (!sharedPrefs.getBoolean(SharedPrefs.SHOW_NOTIFICATIONS, true)) {
            return@withContext Result.success()
        }

        val today = timeProvider.localDateNow()
        val dueToday = with(timeConverter) {
            transactionDao.findAllDueToBetween(
                startDate = today.atStartOfDay().toUTC(),
                endDate = today.atEndOfDay().toUTC(),
            )
        }.pendingOnly()

        if (dueToday.isNotEmpty()) {
            val lines = dueToday.map { it.reminderLine() }
            val title = if (dueToday.size == 1) {
                stringRes(R.string.planned_payment_due_today_title, dueToday.single().displayTitle())
            } else {
                stringRes(R.string.planned_payments_due_today)
            }

            val notification = notificationService
                .defaultIvyNotification(
                    channel = IvyNotificationChannel.PLANNED_PAYMENT,
                    priority = NotificationCompat.PRIORITY_HIGH
                )
                .setContentTitle(title)
                .setContentText(lines.first())
                .setStyle(
                    NotificationCompat.InboxStyle().also { style ->
                        lines.take(MAX_LISTED).forEach(style::addLine)
                        if (lines.size > MAX_LISTED) {
                            style.setSummaryText("+${lines.size - MAX_LISTED}")
                        }
                    }
                )
                .setContentIntent(
                    PendingIntent.getActivity(
                        applicationContext,
                        NOTIFICATION_ID,
                        appStarter.getRootIntent(),
                        PendingIntent.FLAG_CANCEL_CURRENT or PendingIntent.FLAG_UPDATE_CURRENT
                                or PendingIntent.FLAG_IMMUTABLE
                    )
                )

            notificationService.showNotification(notification, NOTIFICATION_ID)
        }

        Result.success()
    }
}

/** Only unpaid, undeleted payments are worth a reminder. */
internal fun List<TransactionEntity>.pendingOnly(): List<TransactionEntity> =
    filter { it.dateTime == null && !it.isDeleted }

private fun TransactionEntity.displayTitle(): String = title?.takeIf { it.isNotBlank() } ?: "Payment"

private fun TransactionEntity.reminderLine(): String = "${displayTitle()} - ${"%.2f".format(amount)}"
