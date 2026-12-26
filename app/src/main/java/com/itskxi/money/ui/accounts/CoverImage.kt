package com.itskxi.money.ui.accounts

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.util.LruCache
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.util.concurrent.ConcurrentHashMap
import kotlin.math.abs

/** Recently shown card photos, so coming back to the page does not decode them again. */
private val coverCache = LruCache<String, ImageBitmap>(16)

/** What [showsLogoInMiddle] found, per photo that was shown. */
private val middleLogos = ConcurrentHashMap<String, Boolean>()

/** True when the photo at [path] has its logo in the middle under a plain top. False until the photo is loaded. */
fun hasLogoInMiddle(path: String?): Boolean = path != null && middleLogos[path] == true

/** Compares how much there is to see in the top and in the middle of [photo], on a small copy of it. */
internal fun showsLogoInMiddle(photo: Bitmap): Boolean {
    val small = Bitmap.createScaledBitmap(photo, 64, 40, true)
    fun detail(rows: IntRange): Int = rows.sumOf { y ->
        (4 until 60).sumOf { x ->
            val a = small.getPixel(x, y)
            val b = small.getPixel(x + 1, y)
            (0..16 step 8).sumOf { abs((a shr it and 0xFF) - (b shr it and 0xFF)) }
        }
    }
    // Both bands are ten rows high. The outermost rows may hold the edge of a photographed card.
    return detail(2..11) * 5 < detail(15..24)
}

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
            else -> withContext(Dispatchers.IO) { BitmapFactory.decodeFile(path)?.also { middleLogos[path] = showsLogoInMiddle(it) }?.asImageBitmap() }
                ?.also { coverCache.put(path, it) }
        }
    }
    return bitmap
}
