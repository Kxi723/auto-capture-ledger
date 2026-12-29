package com.itskxi.money.ui.capture

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Velocity
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.graphics.drawable.toBitmap
import com.itskxi.money.R
import com.itskxi.money.data.capture.CaptureApp
import com.itskxi.money.ui.icons.MoneyIcons
import com.itskxi.money.ui.theme.MoneyTheme
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** Sheet with the apps of this phone; tapping one adds it. */
@Composable
internal fun AppPickerSheet(taken: Set<String>, onPick: (CaptureApp) -> Unit, onDismiss: () -> Unit) {
    val context = LocalContext.current.applicationContext
    val apps by produceState<List<CaptureApp>?>(null) { value = withContext(Dispatchers.IO) { installedApps(context) } }
    AppSheet(apps?.filter { it.packageName !in taken }, onPick, onDismiss)
}

/** @param apps null while they are looked up. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun AppSheet(apps: List<CaptureApp>?, onPick: (CaptureApp) -> Unit, onDismiss: () -> Unit) {
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = MoneyTheme.colors.bgSurface,
    ) { AppPickerContent(apps, onPick) }
}

/** @param apps null while they are looked up. */
@Composable
fun AppPickerContent(apps: List<CaptureApp>?, onPick: (CaptureApp) -> Unit, modifier: Modifier = Modifier) {
    val colors = MoneyTheme.colors
    var search by rememberSaveable { mutableStateOf("") }
    val shown = remember(apps, search) { apps.orEmpty().filter { it.label.contains(search.trim(), ignoreCase = true) } }
    Column(modifier.fillMaxWidth().fillMaxHeight(0.9f).imePadding().padding(horizontal = 20.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text(stringResource(R.string.apps_add), fontSize = 17.sp, fontWeight = FontWeight.Bold, color = colors.inkPrimary)
        Text(stringResource(R.string.apps_add_hint), fontSize = 12.5.sp, lineHeight = 17.sp, color = colors.inkMuted)
        OutlinedTextField(
            value = search,
            onValueChange = { search = it },
            singleLine = true,
            placeholder = { Text(stringResource(R.string.apps_search), color = colors.inkMuted) },
            modifier = Modifier.fillMaxWidth(),
        )
        LazyColumn(Modifier.weight(1f).nestedScroll(StopsAtTheEnd).navigationBarsPadding()) {
            if (apps != null && shown.isEmpty()) {
                item { Text(stringResource(R.string.apps_none), fontSize = 14.sp, color = colors.inkMuted, modifier = Modifier.padding(vertical = 16.dp)) }
            }
            items(shown, key = { it.packageName }) { app ->
                Row(
                    Modifier.fillMaxWidth().clickable(role = Role.Button) { onPick(app) }.defaultMinSize(minHeight = 56.dp).padding(vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(14.dp),
                ) {
                    AppIcon(app.packageName)
                    Text(app.label, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, color = colors.inkPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
        }
    }
}

/** The app's own icon, or a bell while it loads and when the app is gone. */
@Composable
internal fun AppIcon(packageName: String, size: Int = 32) {
    val context = LocalContext.current.applicationContext
    val icon by produceState<ImageBitmap?>(null, packageName) {
        value = withContext(Dispatchers.IO) {
            try {
                context.packageManager.getApplicationIcon(packageName).toBitmap(ICON_PIXELS, ICON_PIXELS).asImageBitmap()
            } catch (_: PackageManager.NameNotFoundException) {
                null
            }
        }
    }
    val shown = icon
    if (shown != null) {
        Image(shown, contentDescription = null, modifier = Modifier.size(size.dp))
    } else {
        Icon(MoneyIcons.Bell, contentDescription = null, tint = MoneyTheme.colors.accentInk, modifier = Modifier.size(size.dp).padding((size / 6).dp))
    }
}

/** Every app that can be opened, by name, without this one. */
private fun installedApps(context: Context): List<CaptureApp> {
    val packages = context.packageManager
    return packages.queryIntentActivities(Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER), 0)
        .map { it.activityInfo.applicationInfo }
        .distinctBy { it.packageName }
        .filter { it.packageName != context.packageName }
        .map { CaptureApp(it.packageName, it.loadLabel(packages).toString().trim().ifEmpty { it.packageName }) }
        .sortedBy { it.label.lowercase() }
}

private const val ICON_PIXELS = 96

/**
 * Keeps what is left of an upward swipe when the list is at its end. Otherwise the sheet takes it, jumps up and
 * falls back. Pulling down at the top still goes to the sheet and closes it.
 */
private object StopsAtTheEnd : NestedScrollConnection {
    override fun onPostScroll(consumed: Offset, available: Offset, source: NestedScrollSource): Offset =
        if (available.y < 0f) available.copy(x = 0f) else Offset.Zero

    override suspend fun onPostFling(consumed: Velocity, available: Velocity): Velocity =
        if (available.y < 0f) available.copy(x = 0f) else Velocity.Zero
}
