package com.itskxi.money.ui

import android.content.ContentResolver
import android.net.Uri
import java.io.FileNotFoundException
import java.io.OutputStream

/**
 * Opens a file the owner picked, emptied first, or a longer file that is replaced would keep its end. Some cloud
 * storage does not know that way of opening a file; there the plain one is used.
 *
 * @return null when the storage gives nothing; throws when the file cannot be opened at all.
 */
internal fun ContentResolver.openToReplace(uri: Uri): OutputStream? = openToReplace { mode -> openOutputStream(uri, mode) }

internal fun openToReplace(open: (mode: String) -> OutputStream?): OutputStream? = try {
    open("wt")
} catch (_: FileNotFoundException) {
    open("w")
} catch (_: IllegalArgumentException) {
    open("w")
} catch (_: UnsupportedOperationException) {
    open("w")
}
