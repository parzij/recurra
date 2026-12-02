package com.parzij.recurra.notification

import android.Manifest
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import com.parzij.recurra.MainActivity
import com.parzij.recurra.R
import com.parzij.recurra.domain.model.SubscriptionReminder
import java.security.MessageDigest
import java.text.NumberFormat
import java.time.format.DateTimeFormatter
import java.util.Locale

internal const val REMINDER_CHANNEL = "subscription_reminders"
private const val TAG_PREFIX = "recurra-reminder:"
private const val NOTIFICATION_ID = 1

data class ReminderDestination(val uid: String, val subscriptionId: String) {
    companion object {
        internal const val ACTION = "com.parzij.recurra.OPEN_REMINDER"
        internal const val UID = "reminder_uid"
        internal const val SUBSCRIPTION = "reminder_subscription"

        fun from(intent: Intent?): ReminderDestination? {
            if (intent?.action != ACTION) return null
            val uid = intent.getStringExtra(UID)?.takeIf(String::isNotBlank) ?: return null
            val subscription = intent.getStringExtra(SUBSCRIPTION)
                ?.takeIf { it.isNotBlank() && '/' !in it && it != "." && it != ".." } ?: return null
            return ReminderDestination(uid, subscription)
        }
    }
}

internal fun reminderTag(uid: String, reminder: SubscriptionReminder): String =
    "${subscriptionPrefix(uid, reminder.subscriptionId)}${reminder.paymentDate}:${reminder.type.name}"

private fun ownerPrefix(uid: String) = "$TAG_PREFIX${uid.digest()}:"
private fun subscriptionPrefix(uid: String, subscriptionId: String) = "${ownerPrefix(uid)}${subscriptionId.digest()}:"
private fun String.digest() = MessageDigest.getInstance("SHA-256").digest(toByteArray())
    .joinToString("") { "%02x".format(it) }

internal class NotificationHelper(private val context: Context) : ReminderPublisher {
    private val manager get() = context.getSystemService(NotificationManager::class.java)

    fun createChannel() {
        val channel = NotificationChannel(
            REMINDER_CHANNEL,
            context.getString(R.string.reminders_channel),
            NotificationManager.IMPORTANCE_DEFAULT,
        ).apply {
            lockscreenVisibility = Notification.VISIBILITY_PRIVATE
        }
        manager.createNotificationChannel(channel)
    }

    override fun available(): Boolean =
        (Build.VERSION.SDK_INT < 33 || ContextCompat.checkSelfPermission(
            context, Manifest.permission.POST_NOTIFICATIONS,
        ) == PackageManager.PERMISSION_GRANTED) && manager.areNotificationsEnabled() &&
            (manager.getNotificationChannel(REMINDER_CHANNEL)?.importance ?: NotificationManager.IMPORTANCE_NONE) >
            NotificationManager.IMPORTANCE_NONE

    override fun reconcile(uid: String?, validTags: Set<String>?) {
        val prefix = uid?.let(::ownerPrefix)
        for (notification in manager.activeNotifications) {
            val tag = notification.tag ?: continue
            if (tag.startsWith(TAG_PREFIX) &&
                (prefix == null || !tag.startsWith(prefix) || (validTags != null && tag !in validTags))
            ) manager.cancel(tag, notification.id)
        }
    }

    override fun cancelSubscription(uid: String, subscriptionId: String) {
        val prefix = subscriptionPrefix(uid, subscriptionId)
        for (notification in manager.activeNotifications) {
            if (notification.tag?.startsWith(prefix) == true) manager.cancel(notification.tag, notification.id)
        }
    }

    override fun publish(uid: String, reminder: SubscriptionReminder, alreadyDelivered: Boolean): Boolean {
        if (!available()) return false
        val tag = reminderTag(uid, reminder)
        val active = manager.activeNotifications.firstOrNull { it.tag == tag }?.notification
        if (alreadyDelivered && active == null) return false
        val title = if (reminder.daysUntilPayment == 1) {
            context.getString(R.string.reminder_tomorrow, reminder.title)
        } else {
            context.resources.getQuantityString(
                R.plurals.reminder_in_days, reminder.daysUntilPayment, reminder.title, reminder.daysUntilPayment,
            )
        }
        val locale = Locale.forLanguageTag("ru-RU")
        val date = reminder.paymentDate.format(DateTimeFormatter.ofPattern("d MMMM", locale))
        val price = NumberFormat.getIntegerInstance(locale).format(reminder.price)
        val text = context.getString(R.string.reminder_body, date, price)
        if (active?.extras?.getCharSequence(Notification.EXTRA_TITLE)?.toString() == title &&
            active.extras?.getCharSequence(Notification.EXTRA_TEXT)?.toString() == text
        ) return true

        val intent = Intent(context, MainActivity::class.java)
            .setAction(ReminderDestination.ACTION)
            .setData(Uri.Builder().scheme("recurra").authority("reminder").appendPath(tag).build())
            .putExtra(ReminderDestination.UID, uid)
            .putExtra(ReminderDestination.SUBSCRIPTION, reminder.subscriptionId)
            .addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP)
        val pending = PendingIntent.getActivity(
            context, 0, intent, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        val notification = NotificationCompat.Builder(context, REMINDER_CHANNEL)
            .setSmallIcon(R.drawable.ic_reminder_notification)
            .setContentTitle(title)
            .setContentText(text)
            .setStyle(NotificationCompat.BigTextStyle().bigText(text))
            .setContentIntent(pending)
            .setVisibility(NotificationCompat.VISIBILITY_PRIVATE)
            .setOnlyAlertOnce(true)
            .setAutoCancel(true)
            .build()

        return try {
            if (!available()) return false
            manager.notify(tag, NOTIFICATION_ID, notification)
            available()
        } catch (_: SecurityException) {
            false
        }
    }
}
