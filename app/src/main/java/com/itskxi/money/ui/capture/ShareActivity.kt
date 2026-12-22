package com.itskxi.money.ui.capture

import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.core.content.IntentCompat
import androidx.lifecycle.lifecycleScope
import com.itskxi.money.MoneyApplication
import com.itskxi.money.R
import com.itskxi.money.data.capture.ScreenshotResult
import com.itskxi.money.ui.formatMoney
import kotlinx.coroutines.launch

/**
 * Receives screenshots from the phone's Share menu. It has no screen of its own: it reads the picture,
 * says what happened in a short message, and the owner stays where they were. It only ever adds entries
 * that wait for confirmation and shows nothing of the ledger, so it works while the app is locked.
 */
class ShareActivity : ComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val pictures = pictures(intent)
        if (savedInstanceState != null || pictures.isEmpty()) {
            finish()
            return
        }
        val container = (application as MoneyApplication).container
        // The permission to read the pictures ends with this activity, so it stays until they are read.
        lifecycleScope.launch {
            val results = pictures.map { container.screenshotImporter.import(it) }
            val hide = container.preferences.hideAmounts.value || container.appLock.enabled.value
            Toast.makeText(applicationContext, message(results, hide), Toast.LENGTH_LONG).show()
            finish()
        }
    }

    private fun pictures(intent: Intent): List<Uri> = when (intent.action) {
        Intent.ACTION_SEND -> listOfNotNull(IntentCompat.getParcelableExtra(intent, Intent.EXTRA_STREAM, Uri::class.java))
        Intent.ACTION_SEND_MULTIPLE ->
            IntentCompat.getParcelableArrayListExtra(intent, Intent.EXTRA_STREAM, Uri::class.java).orEmpty()
        else -> emptyList()
    }.filter { it.scheme == "content" }.take(MAX_PICTURES)

    private fun message(results: List<ScreenshotResult>, hide: Boolean): String {
        val single = results.singleOrNull()
        if (single == null) {
            return getString(R.string.share_several, results.count { it is ScreenshotResult.Added }, results.size)
        }
        return when (single) {
            is ScreenshotResult.Added -> getString(
                if (single.maybeTwice) R.string.share_added_similar else R.string.share_added,
                formatMoney(single.amountSen, hide = hide),
            )
            ScreenshotResult.AlreadyThere -> getString(R.string.share_already_there)
            ScreenshotResult.NoAccount -> getString(R.string.share_no_account)
            ScreenshotResult.OtherKind -> getString(R.string.share_other_kind)
            ScreenshotResult.NotSuccessful -> getString(R.string.share_not_successful)
            ScreenshotResult.Unreadable -> getString(R.string.share_unreadable)
        }
    }

    private companion object {
        const val MAX_PICTURES = 30
    }
}
