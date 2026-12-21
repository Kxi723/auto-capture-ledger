package com.itskxi.money.ui.accounts

import android.graphics.BitmapFactory
import android.util.LruCache
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** Recently shown card photos, so swiping the wheel back and forth does not decode them again. */
private val coverCache = LruCache<String, ImageBitmap>(8)

/**
 * The account's card photo, decoded off the main thread.
 *
 * @param path [com.itskxi.money.data.db.AccountEntity.coverImagePath]; null means no photo.
 * @return the photo, or null while it loads, when there is none, or when the file is unreadable.
 *   Draw the preset [com.itskxi.money.ui.theme.CardSkin] gradient whenever this is null.
 */
@Composable
fun rememberCoverBitmap(path: String?): ImageBitmap? {
    val cached = path?.let { coverCache.get(it) }
    val bitmap by produceState(initialValue = cached, path) {
        value = when {
            path == null -> null
            cached != null -> cached
            else -> withContext(Dispatchers.IO) { BitmapFactory.decodeFile(path)?.asImageBitmap() }
                ?.also { coverCache.put(path, it) }
        }
    }
    return bitmap
}
