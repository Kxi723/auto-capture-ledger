package com.itskxi.money

import android.graphics.Color
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import com.itskxi.money.ui.MoneyApp
import com.itskxi.money.ui.theme.MoneyTheme
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        // The design is light only, so system bar icons stay dark on every phone theme.
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.light(Color.TRANSPARENT, Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.light(Color.TRANSPARENT, Color.TRANSPARENT),
        )
        super.onCreate(savedInstanceState)
        setContent {
            MoneyTheme {
                MoneyApp()
            }
        }
    }

    /** Every time the app comes to the front: today's exchange rate, then the entries that are due. */
    override fun onStart() {
        super.onStart()
        val container = (application as MoneyApplication).container
        container.applicationScope.launch {
            // First without waiting for the network, then again for rules that needed a rate.
            container.recurringRepository.generateDue()
            container.fxRates.refresh()
            container.recurringRepository.generateDue()
        }
    }
}
