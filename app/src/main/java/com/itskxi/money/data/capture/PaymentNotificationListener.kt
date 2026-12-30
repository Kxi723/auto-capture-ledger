package com.itskxi.money.data.capture

import android.app.Notification
import android.app.NotificationManager
import android.content.ComponentName
import android.content.Context
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import com.itskxi.money.MoneyApplication
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withTimeoutOrNull
import java.time.Instant
import java.time.LocalDateTime
import java.time.ZoneId

/**
 * Receives notifications once the owner allows it in the phone's settings. Android hands over every
 * app's notifications, so the first lines look only at the package name and let go of all but the apps
 * the owner chose, without reading their words.
 */
class PaymentNotificationListener : NotificationListenerService() {

    private val container get() = (application as MoneyApplication).container

    override fun onNotificationPosted(sbn: StatusBarNotification?) {
        val hear = sbn?.let(::reader) ?: return
        container.hearing.trySend(hear)
    }

    /** Reads what is still shown and came while Android had stopped the app. */
    override fun onListenerConnected() {
        connected.value = true
        val heard = container.heardUntil
        heard.start(System.currentTimeMillis())
        val missed = runCatching { activeNotifications }.getOrNull().orEmpty().filter { heard.missed(it.postTime) }.sortedBy { it.postTime }.mapNotNull(::reader)
        missed.forEach { container.hearing.trySend(it) }
    }

    override fun onListenerDisconnected() {
        connected.value = false
        wakeUp(this)
    }

    override fun onDestroy() {
        connected.value = false
        super.onDestroy()
    }

    /** What to do with a notification, or null when it is of no interest. Its words are not looked at unless the app was chosen. */
    private fun reader(sbn: StatusBarNotification): (suspend () -> Unit)? {
        val packageName = sbn.packageName
        if (!container.captureApps.reads(packageName)) return null
        val notification = sbn.notification ?: return null
        // A group's summary repeats its members; ongoing ones are progress bars and the like.
        if (sbn.isOngoing || notification.flags and Notification.FLAG_GROUP_SUMMARY != 0) return null
        val (title, text) = notification.words()
        val time = sbn.postTime
        return {
            container.captureRepository.capture(packageName, title, text, LocalDateTime.ofInstant(Instant.ofEpochMilli(time), ZoneId.systemDefault()))
            container.heardUntil.heard(time)
        }
    }

    companion object {
        private val connected = MutableStateFlow(false)

        /** Whether Android hands over notifications now. */
        val isConnected: StateFlow<Boolean> = connected.asStateFlow()

        /** Whether Android hands over notifications now. Asks for it again if not, and gives it [waitMillis]. */
        suspend fun isListening(context: Context, waitMillis: Long): Boolean {
            if (connected.value) return true
            wakeUp(context)
            return withTimeoutOrNull(waitMillis) { connected.first { it } } != null
        }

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
