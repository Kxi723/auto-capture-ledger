package com.itskxi.money.ui.ai

import android.Manifest
import android.content.ActivityNotFoundException
import android.content.pm.PackageManager
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import com.itskxi.money.R
import com.itskxi.money.domain.AiInput
import com.itskxi.money.ui.icons.MoneyIcons
import com.itskxi.money.ui.theme.MoneyTheme
import kotlinx.coroutines.delay

/** Shorter than this is a tap, not talking. */
private const val MIN_TALK_MILLIS = 500L
private const val MAX_TALK_MILLIS = 55_000L

/**
 * The note field with the camera and microphone buttons beside it. While talking or reading, a short
 * message takes the note's place.
 *
 * @param reading what is being read now, or null.
 * @param onReceipt a photo to read; it is a file of the camera or the gallery.
 * @param onVoice a finished recording ([VoiceRecorder.MIME_TYPE]).
 * @param onProblem a sentence to show the owner.
 */
@Composable
fun AiRow(
    reading: AiInput?,
    onReceipt: (Uri) -> Unit,
    onVoice: (ByteArray) -> Unit,
    onProblem: (String) -> Unit,
    modifier: Modifier = Modifier,
    note: @Composable () -> Unit,
) {
    val colors = MoneyTheme.colors
    val context = LocalContext.current
    val resources = LocalResources.current
    val haptics = LocalHapticFeedback.current
    val recorder = remember(context) { VoiceRecorder(context) }
    var talking by remember { mutableStateOf(false) }
    var talkingSince by remember { mutableLongStateOf(0L) }
    val problem by rememberUpdatedState(onProblem)
    val voice by rememberUpdatedState(onVoice)
    val receipt by rememberUpdatedState(onReceipt)
    val busy by rememberUpdatedState(reading != null)

    val microphone = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        problem(resources.getString(if (granted) R.string.ai_hold_to_talk else R.string.ai_no_microphone))
    }

    fun startTalking() {
        if (busy || talking) return
        if (ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
            microphone.launch(Manifest.permission.RECORD_AUDIO)
            return
        }
        if (recorder.start()) {
            haptics.performHapticFeedback(HapticFeedbackType.LongPress)
            talkingSince = System.currentTimeMillis()
            talking = true
        } else {
            problem(resources.getString(R.string.ai_microphone_busy))
        }
    }

    fun stopTalking() {
        if (!talking) return
        talking = false
        val short = System.currentTimeMillis() - talkingSince < MIN_TALK_MILLIS
        val bytes = recorder.stop()
        if (short || bytes == null) problem(resources.getString(R.string.ai_hold_to_talk)) else voice(bytes)
    }

    DisposableEffect(recorder) { onDispose { recorder.cancel() } }
    LaunchedEffect(talking) {
        if (talking) {
            delay(MAX_TALK_MILLIS)
            stopTalking()
        }
    }

    Row(modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        Box(Modifier.weight(1f)) {
            when {
                talking -> Message(stringResource(R.string.ai_listening), working = false)
                reading == AiInput.Receipt -> Message(stringResource(R.string.ai_reading_receipt), working = true)
                reading == AiInput.Voice -> Message(stringResource(R.string.ai_reading_voice), working = true)
                else -> note()
            }
        }
        ReceiptButton(enabled = reading == null && !talking, onPicked = { receipt(it) }, onNoCamera = { problem(resources.getString(R.string.ai_no_camera)) })
        val talkLabel = stringResource(R.string.ai_hold_to_talk)
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .size(44.dp)
                .clip(CircleShape)
                .background(if (talking) colors.accent else colors.bgAccentSoft)
                .semantics {
                    contentDescription = talkLabel
                    role = Role.Button
                    // Holding is hard with a screen reader, so there a press starts and another one ends.
                    onClick {
                        if (talking) stopTalking() else startTalking()
                        true
                    }
                }
                .pointerInput(Unit) {
                    awaitEachGesture {
                        awaitFirstDown().consume()
                        startTalking()
                        // Taking every movement keeps the page from scrolling away under the finger.
                        do {
                            val event = awaitPointerEvent()
                            event.changes.forEach { it.consume() }
                        } while (event.changes.any { it.pressed })
                        stopTalking()
                    }
                },
        ) {
            Icon(
                MoneyIcons.Mic,
                contentDescription = null,
                tint = if (talking) colors.onAccent else colors.accentInk,
                modifier = Modifier.size(20.dp),
            )
        }
    }
}

@Composable
private fun ReceiptButton(enabled: Boolean, onPicked: (Uri) -> Unit, onNoCamera: () -> Unit) {
    val colors = MoneyTheme.colors
    val context = LocalContext.current
    var choosing by remember { mutableStateOf(false) }
    val camera = rememberLauncherForActivityResult(ActivityResultContracts.TakePicture()) { taken ->
        if (taken) onPicked(ReceiptPhoto.target(context)) else ReceiptPhoto.deleteTarget(context)
    }
    val gallery = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { it?.let(onPicked) }
    Box {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .size(44.dp)
                .clip(CircleShape)
                .background(colors.bgAccentSoft)
                .clickable(enabled = enabled, role = Role.Button) { choosing = true },
        ) {
            Icon(MoneyIcons.Camera, stringResource(R.string.ai_scan_receipt), tint = colors.accentInk, modifier = Modifier.size(20.dp))
        }
        DropdownMenu(expanded = choosing, onDismissRequest = { choosing = false }, containerColor = colors.bgSurface) {
            DropdownMenuItem(
                text = { Text(stringResource(R.string.ai_take_photo), color = colors.inkPrimary) },
                onClick = {
                    choosing = false
                    try {
                        camera.launch(ReceiptPhoto.target(context))
                    } catch (_: ActivityNotFoundException) {
                        onNoCamera()
                    }
                },
            )
            DropdownMenuItem(
                text = { Text(stringResource(R.string.ai_choose_photo), color = colors.inkPrimary) },
                onClick = {
                    choosing = false
                    gallery.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                },
            )
        }
    }
}

@Composable
private fun Message(text: String, working: Boolean) {
    val colors = MoneyTheme.colors
    Row(
        Modifier.fillMaxWidth().height(40.dp).clip(RoundedCornerShape(12.dp)).background(colors.bgAccentSoft).padding(horizontal = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        if (working) CircularProgressIndicator(Modifier.size(16.dp), color = colors.accent, strokeWidth = 2.dp)
        Text(text, fontSize = 13.5.sp, color = colors.accentInk, maxLines = 1)
    }
}
