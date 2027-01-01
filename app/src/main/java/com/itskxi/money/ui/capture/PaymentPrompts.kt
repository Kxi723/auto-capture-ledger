package com.itskxi.money.ui.capture

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.Bundle
import com.itskxi.money.AppContainer
import com.itskxi.money.MainActivity
import com.itskxi.money.MoneyApplication
import com.itskxi.money.R
import com.itskxi.money.data.db.TransactionEntity
import com.itskxi.money.domain.TransactionStatus
import com.itskxi.money.domain.TransactionType
import com.itskxi.money.ui.budgets.BudgetAlerts
import com.itskxi.money.ui.formatMoney
import com.itskxi.money.ui.keptIcon
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/** What a tap on the notification of a payment asks for. */
data class EntryRequest(val entryId: String, val kind: Kind) {
    enum class Kind { Edit, ChooseCategory }
}

/**
 * Asks to confirm a payment right after it was made, while the owner still knows what it was for. Silent, because the
 * payment app has just rung. The entry waits in the ledger all the same.
 */
object PaymentPrompts {
    private const val CHANNEL = "payments"
    private const val ID = 3
    private const val ACTION_CONFIRM = "com.itskxi.money.action.CONFIRM"
    private const val ACTION_EDIT = "com.itskxi.money.action.EDIT"
    private const val ACTION_CATEGORY = "com.itskxi.money.action.CATEGORY"
    private const val EXTRA_ENTRY = "entry"
    private const val EXTRA_VERSION = "version"
    private val oneAtATime = Mutex()
    private const val DAY = 24 * 60 * 60 * 1000L
    private val UNSORTED = setOf("expense.other", "income.other")

    fun requestOf(intent: Intent?): EntryRequest? {
        val id = intent?.getStringExtra(EXTRA_ENTRY) ?: return null
        return when (intent.action) {
            ACTION_EDIT -> EntryRequest(id, EntryRequest.Kind.Edit)
            ACTION_CATEGORY -> EntryRequest(id, EntryRequest.Kind.ChooseCategory)
            else -> null
        }
    }

    /** @param person who was paid or sent the money; shown here, whether or not it is noted. */
    suspend fun show(context: Context, container: AppContainer, entryId: String, person: String?) = oneAtATime.withLock {
        if (!container.captureAccounts.asksAfterPaying || !BudgetAlerts.canNotify(context)) return@withLock
        val entry = container.transactionRepository.byId(entryId)?.takeIf { it.status == TransactionStatus.PENDING && it.deletedAt == null } ?: return@withLock
        val accounts = container.accountRepository.observeAll().first().associateBy { it.id }
        val from = accounts[entry.accountId] ?: return@withLock
        val money = formatMoney(entry.amountSen, from.currency, hide = container.preferences.hideAmounts.value)
        val title = when (entry.type) {
            TransactionType.INCOME -> R.string.prompt_received
            TransactionType.TRANSFER -> R.string.prompt_moved
            else -> R.string.prompt_spent
        }
        val category = entry.categoryId?.let { container.database.categoryDao().byId(it)?.name }
        val where = entry.toAccountId?.let { to -> context.getString(R.string.prompt_route, from.name, accounts[to]?.name.orEmpty()) } ?: from.name

        val manager = context.getSystemService(NotificationManager::class.java)
        manager.createNotificationChannel(
            NotificationChannel(CHANNEL, context.getString(R.string.prompt_channel), NotificationManager.IMPORTANCE_DEFAULT).apply {
                setSound(null, null)
                enableVibration(false)
            },
        )
        val confirm = action(context, R.string.prompt_confirm, broadcast(context, entryId))
        val choose = action(context, R.string.prompt_category, open(context, ACTION_CATEGORY, entryId))
        val actions = when {
            entry.type == TransactionType.TRANSFER -> listOf(confirm)
            // Nothing is known about it yet, so choosing comes first.
            entry.categoryId in UNSORTED -> listOf(choose, confirm)
            else -> listOf(confirm, choose)
        }
        val notification = Notification.Builder(context, CHANNEL)
            .keptIcon()
            .setContentTitle(context.getString(title, money))
            .setContentText(listOfNotNull(category, person, where).joinToString(" \u00B7 "))
            .setContentIntent(open(context, ACTION_EDIT, entryId))
            .setActions(*actions.toTypedArray())
            // Not on a locked phone at all, whatever it shows of other apps.
            .setVisibility(Notification.VISIBILITY_SECRET)
            .addExtras(Bundle().apply { putString(EXTRA_VERSION, entry.updatedAt.toString()) })
            .setAutoCancel(true)
            .setTimeoutAfter(DAY)
            .build()
        // The owner may have been faster in the app.
        if (container.transactionRepository.byId(entryId)?.waitsAs(entry.updatedAt.toString()) == true) manager.notify(entryId, ID, notification)
    }

    private fun TransactionEntity.waitsAs(version: String?) = status == TransactionStatus.PENDING && deletedAt == null && updatedAt.toString() == version

    /** Takes away those whose entry was confirmed, changed or deleted in the app, and all of them when amounts are hidden now. */
    suspend fun tidy(context: Context, container: AppContainer) = oneAtATime.withLock {
        val manager = context.getSystemService(NotificationManager::class.java)
        for (shown in manager.activeNotifications) {
            val entryId = shown.tag?.takeIf { shown.id == ID } ?: continue
            val version = shown.notification.extras.getString(EXTRA_VERSION)
            if (container.preferences.hideAmounts.value || container.transactionRepository.byId(entryId)?.waitsAs(version) != true) hide(context, entryId)
        }
    }

    fun hide(context: Context, entryId: String) = context.getSystemService(NotificationManager::class.java).cancel(entryId, ID)

    private fun action(context: Context, label: Int, intent: PendingIntent) = Notification.Action.Builder(null, context.getString(label), intent)
        // Not from a locked phone in somebody else's hand.
        .setAuthenticationRequired(true).build()

    private fun open(context: Context, action: String, entryId: String): PendingIntent = PendingIntent.getActivity(
        context, entryId.hashCode(),
        Intent(context, MainActivity::class.java).setAction(action).putExtra(EXTRA_ENTRY, entryId)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP),
        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
    )

    private fun broadcast(context: Context, entryId: String): PendingIntent = PendingIntent.getBroadcast(
        context, entryId.hashCode(), Intent(context, ConfirmReceiver::class.java).setAction(ACTION_CONFIRM).putExtra(EXTRA_ENTRY, entryId),
        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
    )

    /** "Confirm" in the notification: done without opening the app. */
    class ConfirmReceiver : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            val entryId = intent.getStringExtra(EXTRA_ENTRY)?.takeIf { intent.action == ACTION_CONFIRM } ?: return
            val container = (context.applicationContext as MoneyApplication).container
            val pending = goAsync()
            container.applicationScope.launch {
                try {
                    container.transactionRepository.confirm(entryId)
                    hide(context, entryId)
                } finally {
                    pending.finish()
                }
            }
        }
    }
}
