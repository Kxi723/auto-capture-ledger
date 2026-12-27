package com.itskxi.money.ui.ai

import android.content.Context
import android.graphics.Bitmap
import android.graphics.ImageDecoder
import android.net.Uri
import androidx.core.content.FileProvider
import com.itskxi.money.MoneyApplication
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.IOException
import kotlin.math.max

/** Photos of receipts: a place for the camera to write to, and a smaller copy to send. */
object ReceiptPhoto {
    const val MIME_TYPE = "image/jpeg"
    private const val MAX_SIDE = 1_600

    private fun file(context: Context) = File(context.cacheDir, "receipts/receipt.jpg")

    /** Where the camera app puts the photo. */
    fun target(context: Context): Uri {
        val file = file(context)
        file.parentFile?.mkdirs()
        return FileProvider.getUriForFile(context, "${context.packageName}.files", file)
    }

    /** Removes the camera's photo; only the copy in memory is needed. */
    fun deleteTarget(context: Context) {
        file(context).delete()
    }

    /**
     * Removes photos and recordings that were left behind when Android ended the app halfway. Not the newest ones: the
     * camera may be open right now, and gives its photo to the app that is just starting again.
     */
    fun deleteOld(context: Context) {
        val before = System.currentTimeMillis() - 3_600_000
        val recordings = context.cacheDir.listFiles { file -> file.name.startsWith("voice") && file.name.endsWith(".aac") }.orEmpty()
        (recordings.toList() + file(context)).filter { it.isFile && it.lastModified() < before }.forEach { it.delete() }
    }

    /** The words on the picture as this phone reads them, without a network; empty when it cannot. */
    suspend fun lines(context: Context, picture: Uri): List<String> = try {
        (context.applicationContext as MoneyApplication).container.textFinder.find(picture).map { it.text }
    } catch (e: CancellationException) {
        throw e
    } catch (_: Exception) {
        // Whatever stops the text recognition, the owner fills in the time instead.
        emptyList()
    }

    /** The picture upright, at most [MAX_SIDE] pixels long and without its hidden data such as the place; null when unreadable. */
    suspend fun shrink(context: Context, picture: Uri): ByteArray? = withContext(Dispatchers.IO) {
        try {
            val bitmap = ImageDecoder.decodeBitmap(ImageDecoder.createSource(context.contentResolver, picture)) { decoder, info, _ ->
                decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
                val scale = MAX_SIDE.toFloat() / max(info.size.width, info.size.height)
                if (scale < 1) decoder.setTargetSize((info.size.width * scale).toInt().coerceAtLeast(1), (info.size.height * scale).toInt().coerceAtLeast(1))
            }
            ByteArrayOutputStream().also { bitmap.compress(Bitmap.CompressFormat.JPEG, 85, it) }.toByteArray()
        } catch (_: IOException) {
            null
        } catch (_: SecurityException) {
            null
        } catch (_: IllegalArgumentException) {
            null
        } catch (_: IllegalStateException) {
            null
        }
    }
}
