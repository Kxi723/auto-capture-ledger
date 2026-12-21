package com.itskxi.money.data

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.media.ExifInterface
import android.net.Uri
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.IOException
import kotlin.math.max
import kotlin.math.roundToInt

/**
 * Card photos the owner picks for an account. Each photo is copied into app-private storage
 * (files/covers), turned upright and scaled down, so the card wheel never depends on the
 * gallery item still existing and never decodes a full-size camera photo.
 */
class CoverStore(
    context: Context,
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO,
) {
    private val appContext = context.applicationContext
    /** Folder holding the card photos (files/covers); backups copy it. */
    val directory: File get() = File(appContext.filesDir, DIRECTORY).apply { mkdirs() }

    /**
     * Copies the photo at [source] (from the system photo picker) for [accountId].
     *
     * @return the absolute path of the stored JPEG, or null when the photo cannot be read.
     */
    suspend fun import(source: Uri, accountId: String): String? = withContext(ioDispatcher) {
        try {
            val resolver = appContext.contentResolver
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            resolver.openInputStream(source)?.use { BitmapFactory.decodeStream(it, null, bounds) }
            if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return@withContext null

            val options = BitmapFactory.Options().apply {
                inSampleSize = sampleSizeFor(bounds.outWidth, bounds.outHeight, MAX_SIDE_PX)
            }
            val decoded = resolver.openInputStream(source)?.use { BitmapFactory.decodeStream(it, null, options) }
                ?: return@withContext null
            val rotation = resolver.openInputStream(source)?.use { exifRotationDegrees(ExifInterface(it)) } ?: 0
            val bitmap = upright(scaledToFit(decoded, MAX_SIDE_PX), rotation)

            val file = File(directory, "$accountId-${System.currentTimeMillis()}.jpg")
            file.outputStream().use { bitmap.compress(Bitmap.CompressFormat.JPEG, JPEG_QUALITY, it) }
            file.absolutePath
        } catch (_: IOException) {
            null
        } catch (_: SecurityException) {
            null
        }
    }

    /** Deletes a photo this store created; paths outside files/covers are ignored. */
    suspend fun delete(path: String?) = withContext(ioDispatcher) {
        val file = path?.let(::File) ?: return@withContext
        if (file.parentFile?.canonicalPath == directory.canonicalPath) file.delete()
    }

    private fun scaledToFit(bitmap: Bitmap, maxSide: Int): Bitmap {
        val longest = max(bitmap.width, bitmap.height)
        if (longest <= maxSide) return bitmap
        val factor = maxSide.toFloat() / longest
        return Bitmap.createScaledBitmap(
            bitmap,
            (bitmap.width * factor).roundToInt().coerceAtLeast(1),
            (bitmap.height * factor).roundToInt().coerceAtLeast(1),
            true,
        )
    }

    private fun upright(bitmap: Bitmap, degrees: Int): Bitmap {
        if (degrees == 0) return bitmap
        val matrix = Matrix().apply { postRotate(degrees.toFloat()) }
        return Bitmap.createBitmap(bitmap, 0, 0, bitmap.width, bitmap.height, matrix, true)
    }

    private fun exifRotationDegrees(exif: ExifInterface): Int =
        when (exif.getAttributeInt(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL)) {
            ExifInterface.ORIENTATION_ROTATE_90 -> 90
            ExifInterface.ORIENTATION_ROTATE_180 -> 180
            ExifInterface.ORIENTATION_ROTATE_270 -> 270
            else -> 0
        }

    private companion object {
        const val DIRECTORY = "covers"

        /** A card is at most the screen width (1080 px on the S24), so 1280 px is plenty. */
        const val MAX_SIDE_PX = 1280
        const val JPEG_QUALITY = 88
    }
}

/**
 * Largest power-of-two decode step that still leaves the longer side at least [maxSide] pixels,
 * so the decoded bitmap is never smaller than needed and never more than twice too big.
 */
internal fun sampleSizeFor(width: Int, height: Int, maxSide: Int): Int {
    val longest = max(width, height)
    var sample = 1
    while (longest / (sample * 2) >= maxSide) sample *= 2
    return sample
}
