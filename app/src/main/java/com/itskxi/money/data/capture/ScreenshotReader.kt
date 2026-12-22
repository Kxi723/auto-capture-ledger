package com.itskxi.money.data.capture

import android.content.Context
import android.net.Uri
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.latin.TextRecognizerOptions
import com.itskxi.money.domain.OcrLine
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import java.io.IOException
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

/** Finds the text in a picture. */
fun interface TextFinder {
    /** @throws IOException when the picture cannot be opened. */
    suspend fun find(picture: Uri): List<OcrLine>
}

/** [TextFinder] using the model inside the app: the picture never leaves the phone and is not kept. */
class OnDeviceTextFinder(private val context: Context) : TextFinder {
    override suspend fun find(picture: Uri): List<OcrLine> {
        val image = withContext(Dispatchers.IO) { InputImage.fromFilePath(context, picture) }
        val recognizer = TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS)
        try {
            val text = suspendCancellableCoroutine { continuation ->
                recognizer.process(image)
                    .addOnSuccessListener { continuation.resume(it) }
                    .addOnFailureListener { continuation.resumeWithException(it) }
            }
            return text.textBlocks.flatMap { it.lines }.mapNotNull { line ->
                line.boundingBox?.let { OcrLine(line.text, it.left, it.top, it.right, it.bottom) }
            }
        } finally {
            recognizer.close()
        }
    }
}
