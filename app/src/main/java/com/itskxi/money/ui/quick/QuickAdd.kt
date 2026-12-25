package com.itskxi.money.ui.quick

import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import android.service.quicksettings.TileService
import androidx.core.content.pm.ShortcutInfoCompat
import androidx.core.content.pm.ShortcutManagerCompat
import androidx.core.graphics.drawable.IconCompat
import com.itskxi.money.MainActivity
import com.itskxi.money.R
import com.itskxi.money.domain.ADD_SHEET_TYPES
import com.itskxi.money.domain.TransactionType

/** Opens the app straight at the add sheet, from the widget, a shortcut or the quick settings tile. */
object QuickAdd {
    private const val ACTION = "com.itskxi.money.action.ADD"
    private const val EXTRA_TYPE = "type"

    fun intent(context: Context, type: TransactionType): Intent = Intent(context, MainActivity::class.java)
        .setAction(ACTION)
        .putExtra(EXTRA_TYPE, type.name)
        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP)

    /** The kind of entry [intent] asks for, or null when it only opens the app. */
    fun typeOf(intent: Intent?): TransactionType? {
        if (intent?.action != ACTION) return null
        return ADD_SHEET_TYPES.firstOrNull { it.name == intent.getStringExtra(EXTRA_TYPE) } ?: TransactionType.EXPENSE
    }

    /** @param type also keeps the pending intents of different kinds apart. */
    fun pendingIntent(context: Context, type: TransactionType): PendingIntent = PendingIntent.getActivity(
        context, 100 + type.ordinal, intent(context, type), PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
    )

    /** The menu shown by holding the app's icon. Set in code, because the test app has another package name. */
    fun publishShortcuts(context: Context) {
        val shortcuts = listOf(
            Triple(TransactionType.EXPENSE, R.string.quick_expense, R.drawable.ic_quick_add),
            Triple(TransactionType.INCOME, R.string.quick_income, R.drawable.ic_quick_income),
            Triple(TransactionType.TRANSFER, R.string.quick_transfer, R.drawable.ic_quick_transfer),
        ).mapIndexed { rank, (type, label, icon) ->
            ShortcutInfoCompat.Builder(context, "add_${type.name.lowercase()}")
                .setShortLabel(context.getString(label))
                .setIcon(IconCompat.createWithResource(context, icon))
                .setIntent(intent(context, type))
                .setRank(rank)
                .build()
        }
        ShortcutManagerCompat.setDynamicShortcuts(context, shortcuts)
    }
}

/** The "Add expense" button in the phone's quick settings panel. */
class QuickAddTile : TileService() {
    override fun onStartListening() {
        super.onStartListening()
        // Not a switch: it always looks ready to press.
        qsTile?.apply {
            state = android.service.quicksettings.Tile.STATE_INACTIVE
            updateTile()
        }
    }

    override fun onClick() {
        super.onClick()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            startActivityAndCollapse(QuickAdd.pendingIntent(this, TransactionType.EXPENSE))
        } else {
            @Suppress("DEPRECATION", "StartActivityAndCollapseDeprecated")
            startActivityAndCollapse(QuickAdd.intent(this, TransactionType.EXPENSE))
        }
    }
}
