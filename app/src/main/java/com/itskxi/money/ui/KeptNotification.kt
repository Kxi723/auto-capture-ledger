package com.itskxi.money.ui

import android.app.Notification
import androidx.compose.ui.graphics.toArgb
import com.itskxi.money.R
import com.itskxi.money.ui.theme.DustyBlueColors

/** The purse in the blue of the app, so that every notification is recognised as one of Kept. */
internal fun Notification.Builder.keptIcon(): Notification.Builder =
    setSmallIcon(R.drawable.ic_notification).setColor(DustyBlueColors.accent.toArgb())
