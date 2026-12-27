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

/** A logo alone on a card of one plain colour. */
data class LoneLogo(
    /** Where it is, as parts of the photo's width and height. */
    val left: Float,
    val top: Float,
    val right: Float,
    val bottom: Float,
    /** Colour of the card around it, as an Android colour. */
    val around: Int,
)

/** What [findLoneLogo] found, per photo that was shown. */
private val loneLogos = ConcurrentHashMap<String, LoneLogo>()

/** The logo of a photo that is nothing but a logo on one colour, else null. Null until the photo is loaded. */
fun loneLogoOf(path: String?): LoneLogo? = path?.let(loneLogos::get)

/** Looks for a [LoneLogo] on a small copy of [photo]. */
internal fun findLoneLogo(photo: Bitmap): LoneLogo? {
    val small = Bitmap.createScaledBitmap(photo, SMALL_WIDTH, SMALL_HEIGHT, true)
    fun channel(color: Int, shift: Int) = color shr shift and 0xFF
    fun differs(a: Int, b: Int, by: Int) = (0..16 step 8).sumOf { abs(channel(a, it) - channel(b, it)) } > by

    // The outermost pixels may hold the edge of a photographed card, so the frame lies a little further in.
    val columns = FRAME until SMALL_WIDTH - FRAME
    val rows = FRAME until SMALL_HEIGHT - FRAME
    val frame = columns.flatMap { listOf(small.getPixel(it, rows.first), small.getPixel(it, rows.last)) } +
        rows.flatMap { listOf(small.getPixel(columns.first, it), small.getPixel(columns.last, it)) }
    val around = (0..16 step 8).fold(0xFF shl 24) { color, shift -> color or (frame.sumOf { channel(it, shift) } / frame.size shl shift) }
    if (frame.any { differs(it, around, 40) }) return null

    var left = SMALL_WIDTH
    var right = -1
    var top = SMALL_HEIGHT
    var bottom = -1
    for (y in rows) for (x in columns) if (differs(small.getPixel(x, y), around, 60)) {
        left = minOf(left, x)
        right = maxOf(right, x)
        top = minOf(top, y)
        bottom = maxOf(bottom, y)
    }
    if (right < 0) return null
    // One pixel more on each side for soft edges.
    val logo = LoneLogo((left - 1f) / SMALL_WIDTH, (top - 1f) / SMALL_HEIGHT, (right + 2f) / SMALL_WIDTH, (bottom + 2f) / SMALL_HEIGHT, around)
    // A mark near the top is in sight as it is.
    return logo.takeIf { it.top > 0.2f }
}

private const val SMALL_WIDTH = 96
private const val SMALL_HEIGHT = 60
private const val FRAME = 3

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
            else -> withContext(Dispatchers.IO) { BitmapFactory.decodeFile(path)?.also { photo -> findLoneLogo(photo)?.let { loneLogos[path] = it } }?.asImageBitmap() }
                ?.also { coverCache.put(path, it) }
        }
    }
    return bitmap
}
