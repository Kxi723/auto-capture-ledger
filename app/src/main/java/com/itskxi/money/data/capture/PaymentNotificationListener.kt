package com.itskxi.money.data.capture

import android.app.Notification
import android.app.NotificationManager
import android.content.ComponentName
import android.content.Context
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import com.itskxi.money.MoneyApplication
import com.itskxi.money.domain.PaymentApp
import kotlinx.coroutines.launch
import java.time.Instant
import java.time.LocalDateTime
import java.time.ZoneId

/**
 * Receives notifications once the owner allows it in the phone's settings. Android hands over every
 * app's notifications, so the first line looks only at the package name and lets go of all but the
 * payment apps, without reading their words.
 */
class PaymentNotificationListener : NotificationListenerService() {

    override fun onNotificationPosted(sbn: StatusBarNotification?) {
        val packageName = sbn?.packageName ?: return
        if (PaymentApp.of(packageName) == null) return
        val notification = sbn.notification ?: return
        // A group's summary repeats its members; ongoing ones are progress bars and the like.
        if (sbn.isOngoing || notification.flags and Notification.FLAG_GROUP_SUMMARY != 0) return
        val (title, text) = notification.words()
        val postedAt = LocalDateTime.ofInstant(Instant.ofEpochMilli(sbn.postTime), ZoneId.systemDefault())
        val container = (application as MoneyApplication).container
        container.applicationScope.launch { container.captureRepository.capture(packageName, title, text, postedAt) }
    }

    companion object {
        fun component(context: Context) = ComponentName(context, PaymentNotificationListener::class.java)

        /** True when the owner allowed notification access. */
        fun isAllowed(context: Context): Boolean = context.getSystemService(NotificationManager::class.java)
            .isNotificationListenerAccessGranted(component(context))

        /** Phones sometimes stop the listener to save battery; opening the app starts it again. */
        fun wakeUp(context: Context) {
            if (isAllowed(context)) requestRebind(component(context))
        }
    }
}

/** Title and fullest text of a notification, whichever style it uses. */
internal fun Notification.words(): Pair<String, String> {
    fun read(key: String) = extras.getCharSequence(key)?.toString().orEmpty()
    val lines = extras.getCharSequenceArray(Notification.EXTRA_TEXT_LINES)?.joinToString("\n").orEmpty()
    val text = listOf(read(Notification.EXTRA_BIG_TEXT), read(Notification.EXTRA_TEXT), lines).maxBy { it.length }
    return read(Notification.EXTRA_TITLE).ifEmpty { read(Notification.EXTRA_TITLE_BIG) } to text
}
