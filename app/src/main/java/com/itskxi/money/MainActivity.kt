package com.itskxi.money

import android.Manifest
import android.content.ComponentName
import android.content.Intent
import android.graphics.Color
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.toArgb
import androidx.core.graphics.drawable.toDrawable
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import com.itskxi.money.data.capture.PaymentNotificationListener
import com.itskxi.money.domain.TransactionType
import com.itskxi.money.ui.MoneyApp
import com.itskxi.money.ui.budgets.BudgetAlerts
import com.itskxi.money.ui.capture.EntryRequest
import com.itskxi.money.ui.capture.PaymentPrompts
import com.itskxi.money.ui.me.HealthNotices
import com.itskxi.money.ui.quick.QuickAdd
import com.itskxi.money.ui.theme.ThemePalette
import com.itskxi.money.ui.theme.transition.AnimatedMoneyTheme
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.conflate
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.merge
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {
    /** Entry asked for by the widget, a shortcut or the tile; the add sheet opens for it. */
    private var quickAdd by mutableStateOf<TransactionType?>(null)

    /** A notice about something that has stopped was tapped; the Me tab says more. */
    private var openMe by mutableStateOf(false)

    /** Asked for by the notification of a payment. */
    private var entryRequest by mutableStateOf<EntryRequest?>(null)

    private val askToNotify = registerForActivityResult(ActivityResultContracts.RequestPermission()) {}

    override fun onCreate(savedInstanceState: Bundle?) {
        val container = (application as MoneyApplication).container
        val preferences = container.preferences
        dress(ThemePalette.of(preferences.paletteName.value))
        super.onCreate(savedInstanceState)
        // Not again after a rotation, when Android hands over the same intent.
        // Nor from the list of recent apps, which hands over the one that started the app last time.
        if (savedInstanceState == null && intent.flags and Intent.FLAG_ACTIVITY_LAUNCHED_FROM_HISTORY == 0) {
            quickAdd = QuickAdd.typeOf(intent)
            openMe = HealthNotices.isRequest(intent)
            entryRequest = PaymentPrompts.requestOf(intent)
        }
        // What is on the screens was worked out with the old currencies, so all of them start again.
        val seen = container.currencySettings.changes.value
        lifecycleScope.launch {
            container.currencySettings.changes.first { it != seen }
            startActivity(Intent.makeRestartActivityTask(ComponentName(this@MainActivity, MainActivity::class.java)))
        }
        // As long as the app is in front, the Me tab follows everything that can stop.
        lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.STARTED) {
                with(container) {
                    merge(
                        captureRepository.observe(), captureRepository.observeUnread(), captureRepository.rules, captureApps.chosen,
                        preferences.captureWanted, PaymentNotificationListener.isConnected,
                        backupSettings.lastError, backupSettings.lastBackupAt, backupSettings.driveConnected, backupSettings.autoBackup,
                    ).conflate().collect { health.check(tell = false) }
                }
            }
        }
        // Only somebody who relies on it is asked, and only once.
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.RESUMED) {
                preferences.captureWanted.combine(container.backupSettings.driveConnected) { payments, backup -> payments || backup }.first { it }
                if (!BudgetAlerts.canNotify(this@MainActivity) && container.health.askOnce()) askToNotify.launch(Manifest.permission.POST_NOTIFICATIONS)
            }
        }
        setContent {
            val palette by preferences.paletteName.collectAsStateWithLifecycle()
            AnimatedMoneyTheme(ThemePalette.of(palette), onShown = ::dress) {
                MoneyApp(quickAdd = quickAdd, onQuickAddOpened = { quickAdd = null }, openMe = openMe, onMeOpened = { openMe = false }, entryRequest = entryRequest, onEntryRequestOpened = { entryRequest = null })
            }
        }
    }

    /** Everything around the Compose content: system bar icons, the window behind it, and the next start. */
    private fun dress(palette: ThemePalette) {
        val dark = palette.colors.isDark
        val bars = if (dark) SystemBarStyle.dark(Color.TRANSPARENT) else SystemBarStyle.light(Color.TRANSPARENT, Color.TRANSPARENT)
        enableEdgeToEdge(statusBarStyle = bars, navigationBarStyle = bars)
        window.setBackgroundDrawable(palette.colors.bgCanvas.toArgb().toDrawable())
        splashScreen.setSplashScreenTheme(if (dark) R.style.Theme_Money_Dark else R.style.Theme_Money)
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        QuickAdd.typeOf(intent)?.let { quickAdd = it }
        if (HealthNotices.isRequest(intent)) openMe = true
        PaymentPrompts.requestOf(intent)?.let { entryRequest = it }
    }

    /** Every time the app comes to the front: today's exchange rate, then the entries that are due. */
    override fun onStart() {
        super.onStart()
        val container = (application as MoneyApplication).container
        PaymentNotificationListener.wakeUp(this)
        // Remembered, so the Me tab can tell when Android takes the access away again.
        if (PaymentNotificationListener.isAllowed(this)) container.preferences.setCaptureWanted(true)
        container.applicationScope.launch { container.appUpdater.check() }
        // Payments that came before their account did, for example before a backup was restored.
        container.applicationScope.launch { container.captureRepository.recordWaiting() }
        container.applicationScope.launch {
            // First without waiting for the network, then again for rules that needed a rate.
            container.recurringRepository.generateDue()
            container.fxRates.refresh()
            container.recurringRepository.generateDue()
        }
    }
}
