package com.itskxi.money.data.capture

import android.net.Uri
import com.itskxi.money.domain.EntrySource
import com.itskxi.money.domain.TngReceipt
import com.itskxi.money.domain.TngResult
import com.itskxi.money.domain.readTngDetails
import kotlinx.coroutines.CancellationException

/** What became of one shared screenshot. */
sealed interface ScreenshotResult {
    /** @property maybeTwice a similar entry was already there, so the owner should look before confirming. */
    data class Added(val amountSen: Long, val maybeTwice: Boolean) : ScreenshotResult

    /** This very payment was shared before, or its notification recorded it. */
    data object AlreadyThere : ScreenshotResult

    /** The owner has to choose the TnG account first. */
    data object NoAccount : ScreenshotResult
    data object OtherKind : ScreenshotResult
    data object NotSuccessful : ScreenshotResult
    data object Unreadable : ScreenshotResult
}

/** Turns screenshots of the eWallet's Details page into entries waiting for confirmation. */
class ScreenshotImporter(private val recorder: PaymentRecorder, private val text: TextFinder) {

    suspend fun import(picture: Uri): ScreenshotResult {
        val lines = try {
            text.find(picture)
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            return ScreenshotResult.Unreadable
        }
        return when (val result = readTngDetails(lines)) {
            is TngResult.Payment -> save(result.receipt)
            TngResult.OtherKind -> ScreenshotResult.OtherKind
            TngResult.NotSuccessful -> ScreenshotResult.NotSuccessful
            TngResult.Unreadable -> ScreenshotResult.Unreadable
        }
    }

    private suspend fun save(receipt: TngReceipt): ScreenshotResult {
        val payment = CapturedPayment(
            id = "tng-${receipt.transactionNo}",
            kind = receipt.kind,
            amountSen = receipt.amountSen,
            person = receipt.person,
            source = PaymentSource.Tng,
            at = receipt.paidAt,
            entrySource = EntrySource.SCREENSHOT,
        )
        return when (val result = recorder.record(payment)) {
            is RecordResult.Added -> ScreenshotResult.Added(receipt.amountSen, result.maybeTwice)
            is RecordResult.AlreadyThere -> ScreenshotResult.AlreadyThere
            RecordResult.NoAccount -> ScreenshotResult.NoAccount
        }
    }
}
