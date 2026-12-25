package com.itskxi.money.data

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.itskxi.money.ui.theme.ThemePalette
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class UiPreferencesTest {
    @Test
    fun choicesSurviveARestart() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val first = SharedPrefsUiPreferences(context)
        assertEquals(true to ThemePalette.Light, first.countPending.value to ThemePalette.of(first.paletteName.value))
        first.setCountPending(false)
        first.setPaletteName(ThemePalette.Dark.name)
        val second = SharedPrefsUiPreferences(context)
        assertEquals(false to ThemePalette.Dark, second.countPending.value to ThemePalette.of(second.paletteName.value))
        assertEquals(ThemePalette.Light, ThemePalette.of("SkyBlue"))
    }
}
