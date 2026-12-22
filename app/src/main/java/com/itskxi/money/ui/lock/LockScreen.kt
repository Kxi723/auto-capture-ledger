package com.itskxi.money.ui.lock

import androidx.activity.compose.LocalActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.LifecycleResumeEffect
import com.itskxi.money.R
import com.itskxi.money.ui.icons.MoneyIcons
import com.itskxi.money.ui.theme.MoneyRadius
import com.itskxi.money.ui.theme.MoneyTheme

/** Shown instead of the app while it is locked. The system prompt opens by itself; the button asks again. */
@Composable
fun LockRoute(onUnlocked: () -> Unit) {
    val activity = LocalActivity.current ?: return
    val unlocked by rememberUpdatedState(onUnlocked)
    val title = stringResource(R.string.lock_prompt_title)
    fun ask() {
        // The owner removed the phone's screen lock (which needs the PIN): there is nothing left to ask.
        if (DeviceAuth.isAvailable(activity)) DeviceAuth.ask(activity, title) { unlocked() } else unlocked()
    }
    // Once by itself; asking on every resume would bring the prompt back each time it is cancelled.
    var asked by remember { mutableStateOf(false) }
    LifecycleResumeEffect(activity) {
        if (!asked) {
            asked = true
            ask()
        }
        onPauseOrDispose { }
    }
    LockScreen(onUnlock = ::ask)
}

@Composable
fun LockScreen(onUnlock: () -> Unit, modifier: Modifier = Modifier) {
    val colors = MoneyTheme.colors
    Column(
        modifier.fillMaxSize().background(colors.bgCanvas),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Box(Modifier.size(72.dp).clip(CircleShape).background(colors.bgAccentSoft), contentAlignment = Alignment.Center) {
            Icon(MoneyIcons.Lock, contentDescription = null, tint = colors.accentInk, modifier = Modifier.size(30.dp))
        }
        Spacer(Modifier.height(18.dp))
        Text(stringResource(R.string.lock_title), style = MoneyTheme.type.pageTitle, color = colors.inkPrimary)
        Spacer(Modifier.height(20.dp))
        Button(
            onClick = onUnlock,
            shape = RoundedCornerShape(MoneyRadius.Tile),
            colors = ButtonDefaults.buttonColors(containerColor = colors.accent, contentColor = colors.onAccent),
            modifier = Modifier.height(48.dp),
        ) {
            Text(stringResource(R.string.lock_unlock), fontSize = 15.sp, fontWeight = FontWeight.Bold)
        }
    }
}

@Preview(widthDp = 384, heightDp = 832)
@Composable
private fun LockScreenPreview() {
    MoneyTheme { LockScreen(onUnlock = {}) }
}
