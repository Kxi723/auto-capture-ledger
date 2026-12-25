package com.itskxi.money

import android.content.Intent
import android.graphics.Color
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.setValue
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.lifecycleScope
import com.itskxi.money.data.capture.PaymentNotificationListener
import com.itskxi.money.domain.TransactionType
import com.itskxi.money.ui.MoneyApp
import com.itskxi.money.ui.lock.LockRoute
import com.itskxi.money.ui.quick.QuickAdd
import com.itskxi.money.ui.theme.MoneyTheme
import com.itskxi.money.ui.theme.ThemePalette
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {
    /** Entry asked for by the widget, a shortcut or the tile; the add sheet opens for it once unlocked. */
    private var quickAdd by mutableStateOf<TransactionType?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        // The design is light only, so system bar icons stay dark on every phone theme.
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.light(Color.TRANSPARENT, Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.light(Color.TRANSPARENT, Color.TRANSPARENT),
        )
        super.onCreate(savedInstanceState)
        // Not again after a rotation, when Android hands over the same intent.
        if (savedInstanceState == null) quickAdd = QuickAdd.typeOf(intent)
        val container = (application as MoneyApplication).container
        val lock = container.appLock
        lifecycleScope.launch {
            // With the lock on, the recent apps list shows no picture of the ledger either.
            lock.enabled.collect { on -> if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) setRecentsScreenshotEnabled(!on) }
        }
        setContent {
            val palette by container.preferences.paletteName.collectAsStateWithLifecycle()
            MoneyTheme(ThemePalette.of(palette)) {
                val locked by lock.locked.collectAsStateWithLifecycle(minActiveState = Lifecycle.State.CREATED)
                // Removed, not covered, while locked: sheets and dialogs are windows of their own and would
                // stay on top. The holder keeps the tab and open pages for when it comes back.
                val saved = rememberSaveableStateHolder()
                if (locked) LockRoute(onUnlocked = lock::unlock) else saved.SaveableStateProvider("app") {
                    MoneyApp(quickAdd = quickAdd, onQuickAddOpened = { quickAdd = null })
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        QuickAdd.typeOf(intent)?.let { quickAdd = it }
    }

    override fun onStop() {
        super.onStop()
        (application as MoneyApplication).container.appLock.onBackground()
    }

    /** Every time the app comes to the front: today's exchange rate, then the entries that are due. */
    override fun onStart() {
        super.onStart()
        val container = (application as MoneyApplication).container
        container.appLock.onForeground()
        PaymentNotificationListener.wakeUp(this)
        container.applicationScope.launch {
            // First without waiting for the network, then again for rules that needed a rate.
            container.recurringRepository.generateDue()
            container.fxRates.refresh()
            container.recurringRepository.generateDue()
        }
    }
}
