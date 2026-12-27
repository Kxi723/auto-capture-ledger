package com.itskxi.money.ui.ledger

import android.graphics.BitmapFactory
import android.media.MediaPlayer
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.itskxi.money.R
import com.itskxi.money.ui.icons.MoneyIcons
import com.itskxi.money.ui.theme.MoneyTheme
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.IOException

/** What an AI entry was made from: the receipt photo or the recording with its words, and the reason for the category. */
@Composable
internal fun EvidenceBlock(evidence: LedgerEvidenceUi, modifier: Modifier = Modifier) {
    val colors = MoneyTheme.colors
    Column(
        modifier.fillMaxWidth().pendingRing(14.dp).clip(RoundedCornerShape(14.dp)).padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
            evidence.photoPath?.let { ReceiptThumbnail(it) }
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                evidence.heard?.let { Words(R.string.ai_evidence_heard, "\u201C$it\u201D") }
                evidence.why?.let { Words(R.string.ai_evidence_why, it) }
                evidence.recordingPath?.let { PlayButton(it) }
            }
        }
        if (evidence.photoPath != null || evidence.recordingPath != null) {
            Text(stringResource(R.string.ai_evidence_deleted_later), fontSize = 11.sp, color = colors.inkMuted)
        }
    }
}

@Composable
private fun Words(label: Int, text: String) {
    val colors = MoneyTheme.colors
    Column {
        Text(stringResource(label), fontSize = 11.sp, color = colors.inkMuted)
        Text(text, fontSize = 14.sp, lineHeight = 19.sp, color = colors.inkPrimary)
    }
}

@Composable
private fun ReceiptThumbnail(path: String) {
    val photo by produceState<ImageBitmap?>(null, path) {
        value = withContext(Dispatchers.IO) { BitmapFactory.decodeFile(path)?.asImageBitmap() }
    }
    var large by remember { mutableStateOf(false) }
    val shape = RoundedCornerShape(10.dp)
    Box(Modifier.width(84.dp).height(112.dp).clip(shape).background(MoneyTheme.colors.bgSubtle).clickable(role = Role.Button) { large = true }) {
        photo?.let { Image(it, stringResource(R.string.ai_evidence_photo_cd), contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize()) }
    }
    val shown = photo
    if (large && shown != null) {
        Dialog(onDismissRequest = { large = false }, properties = DialogProperties(usePlatformDefaultWidth = false)) {
            Box(Modifier.fillMaxSize().background(MoneyTheme.colors.shade.copy(alpha = 0.85f)).clickable { large = false }.padding(12.dp), contentAlignment = Alignment.Center) {
                Image(shown, stringResource(R.string.ai_evidence_photo_cd), contentScale = ContentScale.Fit, modifier = Modifier.fillMaxSize())
            }
        }
    }
}

@Composable
private fun PlayButton(path: String) {
    val colors = MoneyTheme.colors
    var player by remember(path) { mutableStateOf<MediaPlayer?>(null) }
    fun stop() {
        player?.release()
        player = null
    }
    DisposableEffect(path) { onDispose { stop() } }
    Row(
        Modifier
            .clip(CircleShape)
            .background(colors.bgAccentSoft)
            .clickable(role = Role.Button) {
                if (player != null) {
                    stop()
                } else {
                    val next = MediaPlayer()
                    try {
                        next.setDataSource(path)
                        next.setOnCompletionListener { stop() }
                        next.prepare()
                        next.start()
                        player = next
                    } catch (_: IOException) {
                        next.release()
                    } catch (_: IllegalStateException) {
                        next.release()
                    }
                }
            }
            .padding(horizontal = 14.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(7.dp),
    ) {
        Icon(if (player == null) MoneyIcons.Play else MoneyIcons.Pause, contentDescription = null, tint = colors.accentInk, modifier = Modifier.size(16.dp))
        Text(stringResource(if (player == null) R.string.ai_evidence_play else R.string.ai_evidence_stop), fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = colors.accentInk)
    }
}
